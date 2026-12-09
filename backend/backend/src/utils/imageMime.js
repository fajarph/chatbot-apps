'use strict';

// Deteksi tipe & dimensi gambar dari byte awal (magic bytes / header).
// Dipakai ekstraksi gambar materi. Tidak bergantung pada mimetype klien.

/**
 * @param {Buffer} buffer
 * @returns {'image/jpeg'|'image/png'|null}
 */
const detectImageMime = (buffer) => {
  if (!Buffer.isBuffer(buffer) || buffer.length < 8) return null;

  if (buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    return 'image/jpeg';
  }
  if (
    buffer[0] === 0x89 &&
    buffer[1] === 0x50 &&
    buffer[2] === 0x4e &&
    buffer[3] === 0x47 &&
    buffer[4] === 0x0d &&
    buffer[5] === 0x0a &&
    buffer[6] === 0x1a &&
    buffer[7] === 0x0a
  ) {
    return 'image/png';
  }

  return null;
};

/**
 * @param {Buffer} buffer
 * @returns {{ width: number, height: number }|null}
 */
const readPngSize = (buffer) => {
  if (!Buffer.isBuffer(buffer) || buffer.length < 24) return null;
  if (buffer.slice(1, 4).toString('ascii') !== 'PNG') return null;

  return {
    width: buffer.readUInt32BE(16),
    height: buffer.readUInt32BE(20),
  };
};

const SOF_MARKERS = new Set([
  0xc0, 0xc1, 0xc2, 0xc3,
  0xc5, 0xc6, 0xc7,
  0xc9, 0xca, 0xcb,
  0xcd, 0xce, 0xcf,
]);

/**
 * Baca dimensi JPEG dari marker SOFn.
 * @param {Buffer} buffer
 * @returns {{ width: number, height: number }|null}
 */
const readJpegSize = (buffer) => {
  if (!Buffer.isBuffer(buffer) || buffer.length < 4) return null;
  if (buffer[0] !== 0xff || buffer[1] !== 0xd8) return null;

  let offset = 2;

  while (offset + 9 < buffer.length) {
    if (buffer[offset] !== 0xff) {
      offset += 1;
      continue;
    }

    const marker = buffer[offset + 1];

    // Marker tanpa panjang (SOI, EOI, RSTn, TEM).
    if (marker === 0xd8 || marker === 0xd9 || (marker >= 0xd0 && marker <= 0xd7) || marker === 0x01) {
      offset += 2;
      continue;
    }

    const segmentLength = buffer.readUInt16BE(offset + 2);
    if (segmentLength < 2) return null;

    if (SOF_MARKERS.has(marker)) {
      return {
        height: buffer.readUInt16BE(offset + 5),
        width: buffer.readUInt16BE(offset + 7),
      };
    }

    offset += 2 + segmentLength;
  }

  return null;
};

/**
 * @param {Buffer} buffer
 * @param {'image/jpeg'|'image/png'} mimeType
 * @returns {{ width: number, height: number }|null}
 */
const readImageSize = (buffer, mimeType) => {
  if (mimeType === 'image/png') return readPngSize(buffer);
  if (mimeType === 'image/jpeg') return readJpegSize(buffer);
  return null;
};

module.exports = {
  detectImageMime,
  readPngSize,
  readJpegSize,
  readImageSize,
};
