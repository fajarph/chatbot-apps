'use strict';

// Aturan pemilihan gambar untuk jawaban AI. Modul murni (tanpa DB) agar mudah
// diuji: semua data chunk/gambar diberikan sebagai argumen.

const MAX_ANSWER_IMAGES = 4;
const MAX_ANSWER_IMAGES_WITHOUT_INTENT = 2;

// Kata kunci niat "tampilkan gambar" (bahasa Indonesia).
const IMAGE_INTENT_PATTERNS = [
  /\bgambar\b/i,
  /\bfoto\b/i,
  /\bdiagram\b/i,
  /\bskema\b/i,
  /\bilustrasi\b/i,
  /\bvisual\b/i,
  /\bpeta\s+konsep\b/i,
  /\btampilkan\b/i,
  /\btunjukkan\b/i,
  /\bcontoh\s+gambar\b/i,
];

/**
 * @param {string} question
 * @returns {boolean}
 */
const hasImageIntent = (question) => {
  const text = String(question || '');
  if (!text.trim()) return false;
  return IMAGE_INTENT_PATTERNS.some((pattern) => pattern.test(text));
};

/**
 * Caption gambar, mis. "Materi Pertemuan 6 · Halaman 3".
 * @param {string|null|undefined} materialTitle
 * @param {number|null|undefined} pageNumber
 * @returns {string}
 */
const buildImageCaption = (materialTitle, pageNumber) => {
  const title = String(materialTitle || '').trim();
  const page = Number(pageNumber);

  if (Number.isInteger(page) && page > 0) {
    return title ? `${title} · Halaman ${page}` : `Halaman ${page}`;
  }

  return title || 'Gambar materi';
};

/**
 * Bentuk payload gambar sesuai kontrak klien.
 * @param {{ id: number, materialId: number, materialTitle?: string|null, pageNumber?: number|null }} image
 * @returns {{ id: number, materialId: number, url: string, caption: string, pageNumber: number|null }}
 */
const toImagePayload = (image) => {
  const materialId = Number(image.materialId);
  const pageNumber = image.pageNumber == null ? null : Number(image.pageNumber);

  return {
    id: Number(image.id),
    materialId,
    url: `/api/materials/${materialId}/images/${Number(image.id)}`,
    caption: buildImageCaption(image.materialTitle, pageNumber),
    pageNumber,
  };
};

const normalizeCitedMaterials = (chunks) => {
  const cited = new Map();

  for (const chunk of chunks || []) {
    const materialId = Number(chunk?.materialId);
    if (!Number.isInteger(materialId) || materialId <= 0) continue;

    if (!cited.has(materialId)) cited.set(materialId, new Set());

    const page = Number(chunk?.slideNumber);
    if (Number.isInteger(page) && page > 0) cited.get(materialId).add(page);
  }

  return cited;
};

/**
 * Pilih gambar jawaban.
 *
 * - Hanya gambar dari materi yang dikutip (ada di chunk retrieval).
 * - Dengan niat gambar: maksimal 4, halaman yang dikutip lebih dulu, lalu
 *   halaman paling awal.
 * - Tanpa niat gambar: maksimal 2 dan hanya gambar di halaman yang dikutip.
 *
 * @param {{ question?: string, chunks?: Array<object>, images?: Array<object> }} input
 * @returns {Array<{ id: number, materialId: number, url: string, caption: string, pageNumber: number|null }>}
 */
const selectAnswerImages = ({ question, chunks = [], images = [] } = {}) => {
  const citedMaterials = normalizeCitedMaterials(chunks);
  if (citedMaterials.size === 0) return [];

  const intent = hasImageIntent(question);
  const limit = intent ? MAX_ANSWER_IMAGES : MAX_ANSWER_IMAGES_WITHOUT_INTENT;

  const candidates = [];

  for (const image of images || []) {
    const materialId = Number(image?.materialId);
    if (!citedMaterials.has(materialId)) continue;

    const pageNumber = image.pageNumber == null ? null : Number(image.pageNumber);
    const citedPage = pageNumber != null && citedMaterials.get(materialId).has(pageNumber);

    candidates.push({
      id: Number(image.id),
      materialId,
      materialTitle: image.materialTitle,
      pageNumber,
      imageIndex: Number.isInteger(Number(image.imageIndex)) ? Number(image.imageIndex) : 0,
      citedPage,
    });
  }

  const ordered = candidates.sort((a, b) => {
    if (a.citedPage !== b.citedPage) return a.citedPage ? -1 : 1;

    const pageA = a.pageNumber ?? Number.MAX_SAFE_INTEGER;
    const pageB = b.pageNumber ?? Number.MAX_SAFE_INTEGER;
    if (pageA !== pageB) return pageA - pageB;

    if (a.imageIndex !== b.imageIndex) return a.imageIndex - b.imageIndex;

    return a.id - b.id;
  });

  const filtered = intent ? ordered : ordered.filter((candidate) => candidate.citedPage);

  const seen = new Set();
  const selected = [];

  for (const candidate of filtered) {
    if (seen.has(candidate.id)) continue;
    seen.add(candidate.id);

    selected.push(toImagePayload(candidate));
    if (selected.length >= limit) break;
  }

  return selected;
};

module.exports = {
  MAX_ANSWER_IMAGES,
  MAX_ANSWER_IMAGES_WITHOUT_INTENT,
  hasImageIntent,
  buildImageCaption,
  toImagePayload,
  selectAnswerImages,
};
