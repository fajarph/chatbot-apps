'use strict';

const path = require('path');
const zlib = require('zlib');
const JSZip = require('jszip');
const {
  PDFDocument,
  PDFName,
  PDFDict,
  PDFArray,
  PDFNumber,
  PDFBool,
  PDFRawStream,
} = require('pdf-lib');
const { PNG } = require('pngjs');
const { detectImageMime, readImageSize } = require('../utils/imageMime');

// Batas ekstraksi gambar materi (best effort: kegagalan tidak boleh
// menggagalkan upload dokumen).
const MAX_IMAGES_PER_DOCUMENT = 12;
const MAX_TOTAL_IMAGE_BYTES = 6 * 1024 * 1024; // 6 MB total per dokumen
const MAX_IMAGE_BYTES = 1.5 * 1024 * 1024; // 1.5 MB per gambar
const MIN_IMAGE_BYTES = 8 * 1024; // 8 KB — buang ikon/background kecil
const MIN_IMAGE_DIMENSION = 96; // px, sisi terpendek

const IMAGE_EXTENSION = /\.(png|jpe?g)$/i;

const pageFromFilename = (name) => {
  const match = name.match(/slide(\d+)\.xml\.rels$/i);
  return match ? Number.parseInt(match[1], 10) : null;
};

const resolveZipPath = (baseDir, target) => {
  const parts = baseDir.split('/').filter(Boolean);

  for (const segment of target.split('/')) {
    if (!segment || segment === '.') continue;
    if (segment === '..') parts.pop();
    else parts.push(segment);
  }

  return parts.join('/');
};

/**
 * Peta path media → nomor slide (PPTX). Satu media bisa dipakai beberapa slide;
 * nomor slide pertama yang dipakai dipertahankan.
 * @param {import('jszip')} zip
 * @returns {Promise<Map<string, number>>}
 */
const buildPptxPageMap = async (zip) => {
  const map = new Map();
  const relsPaths = Object.keys(zip.files)
    .filter((name) => /^ppt\/slides\/_rels\/slide\d+\.xml\.rels$/i.test(name))
    .sort();

  for (const relsPath of relsPaths) {
    const slideNumber = pageFromFilename(relsPath);
    if (!slideNumber) continue;

    let xml;
    try {
      xml = await zip.files[relsPath].async('text');
    } catch {
      continue;
    }

    const relationshipRegex = /<Relationship\b[^>]*?\bTarget="([^"]+)"[^>]*?\/?>/gi;
    let match;

    while ((match = relationshipRegex.exec(xml)) !== null) {
      const target = match[1];
      if (!IMAGE_EXTENSION.test(target)) continue;

      const mediaPath = resolveZipPath('ppt/slides', target);
      if (!map.has(mediaPath)) map.set(mediaPath, slideNumber);
    }
  }

  return map;
};

/** Total byte gambar yang sudah lolos filter (untuk batas ukuran per dokumen). */
const totalBytes = (images) => images.reduce((sum, image) => sum + image.data.length, 0);

/**
 * @param {Buffer} data
 * @returns {{ mimeType: string, width: number, height: number }|null}
 */
const describeImage = (data) => {
  if (data.length < MIN_IMAGE_BYTES || data.length > MAX_IMAGE_BYTES) return null;

  const mimeType = detectImageMime(data);
  if (!mimeType) return null; // emf/wmf/svg/tiff/gif tidak didukung

  const size = readImageSize(data, mimeType);
  if (!size) return null;
  if (size.width < MIN_IMAGE_DIMENSION || size.height < MIN_IMAGE_DIMENSION) return null;

  return { mimeType, width: size.width, height: size.height };
};

const extractZipImages = async (buffer, type) => {
  const zip = await JSZip.loadAsync(buffer);
  const isPptx = type === 'pptx';
  const prefix = isPptx ? 'ppt/media/' : 'word/media/';
  const pageMap = isPptx ? await buildPptxPageMap(zip) : new Map();

  const mediaPaths = Object.keys(zip.files)
    .filter((name) => name.startsWith(prefix) && !zip.files[name].dir)
    .sort();

  const images = [];

  for (const mediaPath of mediaPaths) {
    if (images.length >= MAX_IMAGES_PER_DOCUMENT) break;

    let data;
    try {
      data = Buffer.from(await zip.files[mediaPath].async('uint8array'));
    } catch {
      continue;
    }

    const info = describeImage(data);
    if (!info) continue;
    if (totalBytes(images) + data.length > MAX_TOTAL_IMAGE_BYTES) break;

    images.push({
      pageNumber: pageMap.get(mediaPath) ?? null,
      index: images.length,
      mimeType: info.mimeType,
      width: info.width,
      height: info.height,
      data,
    });
  }

  return images;
};

const nameValue = (name) => name.asString().replace(/^\//, '');

const dictName = (dict, key) => {
  const value = dict.lookup(PDFName.of(key));
  return value instanceof PDFName ? nameValue(value) : null;
};

const dictNumber = (dict, key) => {
  const value = dict.lookupMaybe(PDFName.of(key), PDFNumber);
  return value ? value.asNumber() : null;
};

const filterNames = (dict) => {
  const filter = dict.lookup(PDFName.of('Filter'));

  if (filter instanceof PDFName) return [nameValue(filter)];

  if (filter instanceof PDFArray) {
    const names = [];
    for (let i = 0; i < filter.size(); i += 1) {
      const item = filter.lookupMaybe(i, PDFName);
      if (item) names.push(nameValue(item));
    }
    return names;
  }

  return [];
};

/** DecodeParms dengan Predictor bukan PNG row filter yang didukung. */
const hasUnsupportedPredictor = (dict) => {
  const parms = dict.lookup(PDFName.of('DecodeParms'));

  const readPredictor = (value) => {
    if (!(value instanceof PDFDict)) return 0;
    const predictor = value.lookupMaybe(PDFName.of('Predictor'), PDFNumber);
    return predictor ? predictor.asNumber() : 0;
  };

  if (parms instanceof PDFDict) return readPredictor(parms) > 1;

  if (parms instanceof PDFArray) {
    for (let i = 0; i < parms.size(); i += 1) {
      if (readPredictor(parms.lookupMaybe(i, PDFDict)) > 1) return true;
    }
  }

  return false;
};

const streamBytes = (stream) => {
  if (stream instanceof PDFRawStream) return Buffer.from(stream.contents);
  if (typeof stream.getContents === 'function') return Buffer.from(stream.getContents());
  return null;
};

/**
 * Encode RGB/grayscale bytes menjadi PNG (RGBA) via pngjs.
 * @param {number} width
 * @param {number} height
 * @param {number} channels 3 (RGB) atau 1 (grayscale)
 * @param {Buffer} raw
 * @returns {Buffer|null}
 */
const encodePng = (width, height, channels, raw) => {
  const pixelCount = width * height;
  if (!Number.isFinite(pixelCount) || pixelCount <= 0) return null;
  if (raw.length < pixelCount * channels) return null;

  const png = new PNG({ width, height });
  const out = png.data;

  for (let pixel = 0, src = 0, dst = 0; pixel < pixelCount; pixel += 1) {
    let r;
    let g;
    let b;

    if (channels === 1) {
      r = raw[src];
      g = r;
      b = r;
      src += 1;
    } else {
      r = raw[src];
      g = raw[src + 1];
      b = raw[src + 2];
      src += 3;
    }

    out[dst] = r;
    out[dst + 1] = g;
    out[dst + 2] = b;
    out[dst + 3] = 0xff;
    dst += 4;
  }

  try {
    return PNG.sync.write(png);
  } catch {
    return null;
  }
};

/**
 * Ambil satu gambar dari PDF image XObject.
 * Mendukung DCTDecode (JPEG apa adanya) dan FlateDecode 8-bit DeviceRGB/Gray.
 * CMYK, indexed, JPX, image mask, dan predictor dilewati.
 *
 * @param {import('pdf-lib').PDFStream} stream
 * @returns {{ mimeType: string, width: number, height: number, data: Buffer }|null}
 */
const decodePdfImage = (stream) => {
  const dict = stream.dict;

  const imageMask = dict.lookupMaybe(PDFName.of('ImageMask'), PDFBool);
  if (imageMask && imageMask.asBoolean()) return null;

  // Gambar dengan SMask (transparansi) dilewati agar tidak tampil rusak.
  if (dict.has(PDFName.of('SMask'))) return null;

  if (hasUnsupportedPredictor(dict)) return null;

  const width = dictNumber(dict, 'Width');
  const height = dictNumber(dict, 'Height');
  if (!width || !height || width < MIN_IMAGE_DIMENSION || height < MIN_IMAGE_DIMENSION) {
    return null;
  }

  const filters = filterNames(dict);
  if (filters.length === 0) return null;

  if (filters.includes('JPXDecode')) return null;

  // JPEG: byte stream sudah berupa file JPEG utuh.
  if (filters.length === 1 && filters[0] === 'DCTDecode') {
    const data = streamBytes(stream);
    if (!data || data.length < MIN_IMAGE_BYTES || data.length > MAX_IMAGE_BYTES) return null;
    if (detectImageMime(data) !== 'image/jpeg') return null;

    return { mimeType: 'image/jpeg', width, height, data };
  }

  // FlateDecode 8-bit RGB/grayscale → PNG.
  if (filters.length === 1 && filters[0] === 'FlateDecode') {
    const bitsPerComponent = dictNumber(dict, 'BitsPerComponent');
    if (bitsPerComponent !== 8) return null;

    const colorSpace = dictName(dict, 'ColorSpace');
    const channels = colorSpace === 'DeviceRGB' ? 3 : colorSpace === 'DeviceGray' ? 1 : 0;
    if (!channels) return null; // CMYK / Indexed / ICCBased tidak didukung

    const compressed = streamBytes(stream);
    if (!compressed) return null;

    let raw;
    try {
      raw = zlib.inflateSync(compressed);
    } catch {
      return null;
    }

    if (raw.length < width * height * channels) return null;

    const data = encodePng(width, height, channels, raw);
    if (!data || data.length < MIN_IMAGE_BYTES || data.length > MAX_IMAGE_BYTES) return null;

    return { mimeType: 'image/png', width, height, data };
  }

  return null;
};

const collectPdfImages = async (buffer) => {
  const pdfDoc = await PDFDocument.load(buffer, {
    ignoreEncryption: true,
    updateMetadata: false,
  });

  const images = [];

  const visitXObjects = (xObjects, pageNumber, depth) => {
    let entries;
    try {
      entries = xObjects.entries();
    } catch {
      return;
    }

    for (const [key] of entries) {
      if (images.length >= MAX_IMAGES_PER_DOCUMENT) return;

      let object;
      try {
        object = xObjects.lookup(key);
      } catch {
        continue;
      }

      if (!object || typeof object.dict === 'undefined') continue;

      const subtype = dictName(object.dict, 'Subtype');

      if (subtype === 'Image') {
        const decoded = decodePdfImage(object);
        if (!decoded) continue;
        if (totalBytes(images) + decoded.data.length > MAX_TOTAL_IMAGE_BYTES) break;

        images.push({
          pageNumber,
          index: images.length,
          mimeType: decoded.mimeType,
          width: decoded.width,
          height: decoded.height,
          data: decoded.data,
        });
        continue;
      }

      // Rekursi satu level ke Form XObject.
      if (subtype === 'Form' && depth < 1) {
        const formResources = object.dict.lookupMaybe(PDFName.of('Resources'), PDFDict);
        const formXObjects = formResources
          ? formResources.lookupMaybe(PDFName.of('XObject'), PDFDict)
          : null;
        if (formXObjects) visitXObjects(formXObjects, pageNumber, depth + 1);
      }
    }
  };

  const pages = pdfDoc.getPages();

  for (let pageIndex = 0; pageIndex < pages.length; pageIndex += 1) {
    if (images.length >= MAX_IMAGES_PER_DOCUMENT) break;
    if (totalBytes(images) >= MAX_TOTAL_IMAGE_BYTES) break;

    const resources = pages[pageIndex].node.Resources();
    if (!resources) continue;

    const xObjects = resources.lookupMaybe(PDFName.of('XObject'), PDFDict);
    if (!xObjects) continue;

    visitXObjects(xObjects, pageIndex + 1, 0);
  }

  return images;
};

/**
 * Ekstrak gambar dari dokumen (PDF/PPTX/DOCX) — best effort.
 * Tidak pernah melempar error; mengembalikan [] bila gagal.
 *
 * @param {Buffer} buffer
 * @param {string} originalFilename
 * @returns {Promise<Array<{ pageNumber: number|null, index: number, mimeType: string, width: number, height: number, data: Buffer }>>}
 */
const extractImagesFromDocument = async (buffer, originalFilename) => {
  try {
    if (!Buffer.isBuffer(buffer) || buffer.length === 0) return [];

    const extension = path.extname(String(originalFilename || '')).toLowerCase();

    if (extension === '.pptx') return await extractZipImages(buffer, 'pptx');
    if (extension === '.docx') return await extractZipImages(buffer, 'docx');
    if (extension === '.pdf') return await collectPdfImages(buffer);

    return [];
  } catch (err) {
    console.warn(
      `[Images] Ekstraksi gambar gagal untuk ${originalFilename || 'dokumen'}: ${err.message}`
    );
    return [];
  }
};

module.exports = {
  extractImagesFromDocument,
  MAX_IMAGES_PER_DOCUMENT,
  MAX_IMAGE_BYTES,
  MIN_IMAGE_BYTES,
  MIN_IMAGE_DIMENSION,
};
