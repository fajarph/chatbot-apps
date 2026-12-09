'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const zlib = require('zlib');
const JSZip = require('jszip');
const { PDFDocument, PDFName, PDFRawStream } = require('pdf-lib');
const { PNG } = require('pngjs');

const { extractImagesFromDocument } = require('../src/services/imageExtractionService');
const { detectImageMime, readJpegSize } = require('../src/utils/imageMime');

// --- fixture helpers (in-memory, tanpa file biner di repo) -----------------

const fillPng = (width, height) => {
  const png = new PNG({ width, height });
  for (let i = 0; i < png.data.length; i += 1) png.data[i] = (i * 7) % 255;
  return png.data;
};

const padTo = (buffer, minBytes) => {
  if (buffer.length >= minBytes) return buffer;
  return Buffer.concat([buffer, Buffer.alloc(Math.ceil(minBytes - buffer.length), 0)]);
};

const makePng = (width, height, minBytes = 9000) => {
  const png = new PNG({ width, height });
  png.data = fillPng(width, height);
  return padTo(PNG.sync.write(png), minBytes);
};

// JPEG sintetis: SOI + SOF0 (dimensi) + EOI. Cukup untuk membaca header tanpa
// mendekode piksel (ekstraksi hanya menyalin byte DCTDecode).
const makeJpeg = (width, height, minBytes = 0) => {
  const sof = Buffer.from([
    0xff, 0xd8, // SOI
    0xff, 0xc0, 0x00, 0x11, 0x08, // SOF0, length 17, precision 8
    0x00, 0x00, // height (diisi di bawah)
    0x00, 0x00, // width (diisi di bawah)
    0x03, // 3 komponen
    0x01, 0x11, 0x00,
    0x02, 0x11, 0x01,
    0x03, 0x11, 0x01,
    0xff, 0xd9, // EOI
  ]);
  sof.writeUInt16BE(height, 7);
  sof.writeUInt16BE(width, 9);
  return padTo(sof, minBytes);
};

const buildZip = async (entries) => {
  const zip = new JSZip();
  for (const [name, content] of Object.entries(entries)) {
    zip.file(name, content);
  }
  return zip.generateAsync({ type: 'nodebuffer' });
};

const buildPptx = async (entries) => buildZip(entries);

const buildPdf = async (specs) => {
  const doc = await PDFDocument.create();

  for (const spec of specs) {
    const page = doc.addPage([400, 400]);
    const stream = PDFRawStream.of(
      doc.context.obj({
        Type: 'XObject',
        Subtype: 'Image',
        Width: spec.width,
        Height: spec.height,
        ColorSpace: spec.colorSpace,
        BitsPerComponent: spec.bitsPerComponent ?? 8,
        Filter: spec.filter,
      }),
      spec.data
    );
    const ref = doc.context.register(stream);
    page.node.set(PDFName.of('Resources'), doc.context.obj({ XObject: { Im0: ref } }));
  }

  return Buffer.from(await doc.save());
};

const rgbRaw = (width, height, channels = 3) => {
  const raw = Buffer.alloc(width * height * channels);
  for (let i = 0; i < raw.length; i += 1) raw[i] = i % 251;
  return raw;
};

// --- util -----------------------------------------------------------------

test('detectImageMime hanya menerima PNG/JPEG dari magic bytes', () => {
  assert.equal(detectImageMime(makePng(100, 100)), 'image/png');
  assert.equal(detectImageMime(makeJpeg(120, 100)), 'image/jpeg');
  assert.equal(detectImageMime(Buffer.from('RIFF0000WEBPxxxx')), null);
  assert.equal(detectImageMime(Buffer.from('GIF89a')), null);
  assert.equal(detectImageMime(null), null);
});

test('readJpegSize membaca dimensi dari marker SOF0', () => {
  assert.deepEqual(readJpegSize(makeJpeg(320, 240)), { width: 320, height: 240 });
  assert.equal(readJpegSize(Buffer.from([0x89, 0x50, 0x4e, 0x47])), null);
});

// --- PPTX / DOCX ----------------------------------------------------------

test('PPTX: hanya png/jpeg yang lolos, nomor slide dari rels, filter ukuran', async () => {
  const pptx = await buildPptx({
    'ppt/slides/_rels/slide3.xml.rels': `<?xml version="1.0"?>
      <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        <Relationship Id="rId1" Type="image" Target="../media/image1.png"/>
      </Relationships>`,
    'ppt/media/image1.png': makePng(200, 150),
    'ppt/media/image2.jpeg': makeJpeg(120, 100, 9000),
    'ppt/media/icon.png': makePng(64, 64, 9000), // < 96px
    'ppt/media/tiny.png': makePng(200, 150, 0), // < 8KB
    'ppt/media/huge.png': makePng(200, 150, 1.6 * 1024 * 1024), // > 1.5MB
    'ppt/media/logo.emf': Buffer.alloc(9000, 1),
    'ppt/media/vector.svg': Buffer.from('<svg></svg>'),
  });

  const images = await extractImagesFromDocument(pptx, 'materi.pptx');

  assert.equal(images.length, 2);
  assert.deepEqual(
    images.map((image) => [image.mimeType, image.width, image.height, image.pageNumber]),
    [
      ['image/png', 200, 150, 3],
      ['image/jpeg', 120, 100, null],
    ]
  );
  assert.deepEqual(images.map((image) => image.index), [0, 1]);
});

test('DOCX: media png/jpeg diambil dengan pageNumber null, svg/emf dilewati', async () => {
  const docx = await buildZip({
    'word/media/a.png': makePng(160, 120),
    'word/media/b.jpeg': makeJpeg(300, 200, 9000),
    'word/media/c.svg': Buffer.from('<svg></svg>'),
    'word/media/d.emf': Buffer.alloc(9000, 2),
  });

  const images = await extractImagesFromDocument(docx, 'materi.docx');

  assert.equal(images.length, 2);
  assert.deepEqual(images.map((image) => image.mimeType), ['image/png', 'image/jpeg']);
  assert.deepEqual(images.map((image) => image.pageNumber), [null, null]);
});

test('maksimal 12 gambar per dokumen', async () => {
  const entries = {};
  for (let i = 1; i <= 16; i += 1) {
    entries[`ppt/media/image${i}.png`] = makePng(200, 150);
  }

  const images = await extractImagesFromDocument(await buildPptx(entries), 'banyak.pptx');

  assert.equal(images.length, 12);
});

// --- PDF ------------------------------------------------------------------

test('PDF: DCTDecode diambil apa adanya sebagai image/jpeg + nomor halaman', async () => {
  const jpeg = makeJpeg(200, 150, 9000);
  const pdf = await buildPdf([
    { width: 200, height: 150, colorSpace: 'DeviceRGB', filter: 'DCTDecode', data: jpeg },
  ]);

  const images = await extractImagesFromDocument(pdf, 'materi.pdf');

  assert.equal(images.length, 1);
  assert.equal(images[0].mimeType, 'image/jpeg');
  assert.equal(images[0].width, 200);
  assert.equal(images[0].height, 150);
  assert.equal(images[0].pageNumber, 1);
  assert.deepEqual(images[0].data, jpeg);
});

test('PDF: FlateDecode DeviceRGB 8-bit diubah menjadi PNG', async () => {
  const width = 128;
  const height = 128;
  const pdf = await buildPdf([
    {
      width,
      height,
      colorSpace: 'DeviceRGB',
      filter: 'FlateDecode',
      data: zlib.deflateSync(rgbRaw(width, height, 3)),
    },
  ]);

  const images = await extractImagesFromDocument(pdf, 'materi.pdf');

  assert.equal(images.length, 1);
  assert.equal(images[0].mimeType, 'image/png');

  const decoded = PNG.sync.read(images[0].data);
  assert.equal(decoded.width, width);
  assert.equal(decoded.height, height);
});

test('PDF: DeviceGray FlateDecode juga didukung', async () => {
  const pdf = await buildPdf([
    {
      width: 120,
      height: 120,
      colorSpace: 'DeviceGray',
      filter: 'FlateDecode',
      data: zlib.deflateSync(rgbRaw(120, 120, 1)),
    },
  ]);

  const images = await extractImagesFromDocument(pdf, 'gray.pdf');

  assert.equal(images.length, 1);
  assert.equal(images[0].mimeType, 'image/png');
});

test('PDF: CMYK, JPXDecode, dan gambar di bawah 96px dilewati', async () => {
  const pdf = await buildPdf([
    {
      width: 128,
      height: 128,
      colorSpace: 'DeviceCMYK',
      filter: 'FlateDecode',
      data: zlib.deflateSync(rgbRaw(128, 128, 4)),
    },
    {
      width: 200,
      height: 200,
      colorSpace: 'DeviceRGB',
      filter: 'JPXDecode',
      data: Buffer.alloc(9000, 3),
    },
    {
      width: 40,
      height: 40,
      colorSpace: 'DeviceRGB',
      filter: 'DCTDecode',
      data: makeJpeg(40, 40, 9000),
    },
  ]);

  const images = await extractImagesFromDocument(pdf, 'skip.pdf');
  assert.deepEqual(images, []);
});

test('dokumen rusak / format tak didukung tidak melempar error', async () => {
  assert.deepEqual(await extractImagesFromDocument(Buffer.from('bukan pdf'), 'rusak.pdf'), []);
  assert.deepEqual(await extractImagesFromDocument(Buffer.from('x'), 'materi.doc'), []);
  assert.deepEqual(await extractImagesFromDocument(null, 'materi.pptx'), []);
});
