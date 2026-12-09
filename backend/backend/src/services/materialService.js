const path = require('path');
const pool = require('../config/database');
const materialRepository = require('../repositories/materialRepository');
const { extractTextFromDocument, FILE_TYPE_LABELS } = require('./documentExtractorService');
const { extractImagesFromDocument } = require('./imageExtractionService');
const { splitTextIntoChunks, splitSegmentsIntoChunks } = require('./chunkService');
const { describeImage } = require('./ai');

const MAX_DOCUMENT_UPLOADS = 2;
const MAX_IMAGE_UPLOADS = 2;

const DOCUMENT_LIMIT_MESSAGE =
  `Batas upload file tercapai. Maksimal ${MAX_DOCUMENT_UPLOADS} file per akun.`;
const IMAGE_LIMIT_MESSAGE =
  `Batas upload gambar tercapai. Maksimal ${MAX_IMAGE_UPLOADS} gambar per akun.`;

const buildDailyLimitMessage = () => DOCUMENT_LIMIT_MESSAGE;

const DAILY_LIMIT_MESSAGE = DOCUMENT_LIMIT_MESSAGE;

class UploadLimitError extends Error {
  constructor(message = buildDailyLimitMessage()) {
    super(message);
    this.name = 'UploadLimitError';
    this.statusCode = 429;
  }
}

class ConversationNotFoundError extends Error {
  constructor(message = 'Conversation tidak ditemukan') {
    super(message);
    this.name = 'ConversationNotFoundError';
    this.statusCode = 404;
  }
}

const sanitizeTitle = (title, filename) => {
  const trimmed = title?.trim();
  if (trimmed) return trimmed;

  return path.basename(filename, path.extname(filename)).replace(/[_-]/g, ' ');
};

const saveChunksForMaterial = async (materialId, content, segments = null) => {
  await materialRepository.deleteChunksByMaterialId(materialId);

  let chunkEntries;

  if (segments?.length) {
    chunkEntries = splitSegmentsIntoChunks(segments);
  } else {
    chunkEntries = splitTextIntoChunks(content).map((part) => ({
      content: part,
      slideNumber: null,
      slideTitle: null,
    }));
  }

  if (chunkEntries.length === 0) {
    return 0;
  }

  await materialRepository.saveMaterialChunks(materialId, chunkEntries);
  return chunkEntries.length;
};

/**
 * Ekstraksi gambar dokumen bersifat best effort: kegagalan (PDF rusak, format
 * tidak didukung, dll.) hanya dicatat sebagai warning dan tidak menggagalkan
 * upload materi.
 */
const extractAndStoreImages = async (materialId, buffer, filename) => {
  try {
    const images = await extractImagesFromDocument(buffer, filename);
    if (!images.length) return 0;

    return await materialRepository.insertMaterialImages(materialId, images);
  } catch (err) {
    console.warn(
      `[Material] Ekstraksi gambar gagal (material ${materialId}): ${err.message}`
    );
    return 0;
  }
};

const resolveConversationId = async (userId, conversationId) => {
  if (conversationId) {
    const parsedId = Number(conversationId);
    const check = await pool.query(
      'SELECT id FROM chat_sessions WHERE id = $1 AND user_id = $2',
      [parsedId, userId]
    );

    if (check.rows.length === 0) {
      throw new ConversationNotFoundError();
    }

    return parsedId;
  }

  const created = await pool.query(
    `INSERT INTO chat_sessions (user_id, title) VALUES ($1, $2) RETURNING id`,
    [userId, 'Chat Baru']
  );

  return created.rows[0].id;
};

const assertDocumentUploadLimit = async (userId) => {
  const count = await materialRepository.countMaterialsByCategory(userId, 'document');

  if (count >= MAX_DOCUMENT_UPLOADS) {
    throw new UploadLimitError(DOCUMENT_LIMIT_MESSAGE);
  }
};

const assertImageUploadLimit = async (userId) => {
  const count = await materialRepository.countMaterialsByCategory(userId, 'image');

  if (count >= MAX_IMAGE_UPLOADS) {
    throw new UploadLimitError(IMAGE_LIMIT_MESSAGE);
  }
};

/**
 * Upload dan proses file materi mahasiswa.
 * Menggunakan req.file.buffer (memoryStorage) — file tidak disimpan di disk.
 */
const uploadMaterialFile = async (file, title, { userId, conversationId }) => {
  await assertDocumentUploadLimit(userId);

  const resolvedConversationId = await resolveConversationId(userId, conversationId);

  // Ekstrak teks langsung dari buffer (memoryStorage — tidak ada path fisik)
  const { text: extractedText, fileType, segments } = await extractTextFromDocument(
    file.buffer,
    file.originalname
  );

  const material = await materialRepository.createMaterial({
    title: sanitizeTitle(title, file.originalname),
    filename: file.originalname,
    filePath: null, // File tidak disimpan di disk
    fileType,
    content: extractedText,
    userId,
    conversationId: resolvedConversationId,
  });

  const chunksCreated = await saveChunksForMaterial(material.id, extractedText, segments);

  const imagesExtracted = await extractAndStoreImages(
    material.id,
    file.buffer,
    file.originalname
  );

  return {
    material,
    conversationId: resolvedConversationId,
    filename: file.originalname,
    fileType,
    fileTypeLabel: FILE_TYPE_LABELS[fileType] || fileType,
    charactersExtracted: extractedText.length,
    chunksCreated,
    imagesExtracted,
  };
};

/**
 * Upload gambar (JPG/PNG/WEBP/GIF): teks/deskripsi gambar diekstrak lewat AI
 * vision lalu disimpan sebagai materi agar bisa dipakai pipeline RAG yang sama.
 */
const uploadImageFile = async (file, title, { userId, conversationId }) => {
  await assertImageUploadLimit(userId);

  const resolvedConversationId = await resolveConversationId(userId, conversationId);
  const mimeType = file.mimetype || 'image/jpeg';
  const description = (await describeImage(file.buffer, mimeType))?.trim();

  if (!description) {
    throw new Error('Gambar tidak dapat dibaca. Coba gambar yang lebih jelas.');
  }

  const material = await materialRepository.createMaterial({
    title: sanitizeTitle(title, file.originalname),
    filename: file.originalname,
    filePath: null,
    fileType: 'image',
    content: description,
    userId,
    conversationId: resolvedConversationId,
  });

  const chunksCreated = await saveChunksForMaterial(material.id, description);

  return {
    material,
    conversationId: resolvedConversationId,
    filename: file.originalname,
    fileType: 'image',
    fileTypeLabel: 'Gambar',
    charactersExtracted: description.length,
    chunksCreated,
  };
};

const rechunkAllMaterials = async () => {
  const materials = await materialRepository.findMaterialsWithContent();
  let totalChunks = 0;

  for (const material of materials) {
    const chunksCreated = await saveChunksForMaterial(material.id, material.content);
    totalChunks += chunksCreated;
  }

  return {
    materialsProcessed: materials.length,
    totalChunks,
  };
};

const getMaterialsByConversation = async (conversationId, userId) => {
  return materialRepository.findMaterialsByConversation(conversationId, userId);
};

const getMaterialById = async (id, userId) => {
  return materialRepository.findMaterialById(id, userId);
};

/** Gambar materi (bytea) — hanya untuk materi milik user. */
const getMaterialImage = async (materialId, imageId, userId) => {
  const parsedMaterialId = Number(materialId);
  const parsedImageId = Number(imageId);

  if (!Number.isInteger(parsedMaterialId) || !Number.isInteger(parsedImageId)) {
    return null;
  }

  return materialRepository.findImageById(parsedImageId, parsedMaterialId, userId);
};

const deleteMaterial = async (id, userId) => {
  const deleted = await materialRepository.deleteMaterialById(id, userId);

  if (!deleted) {
    return null;
  }

  // File tidak disimpan di disk (memoryStorage) — tidak perlu hapus file fisik

  return deleted;
};

module.exports = {
  uploadMaterialFile,
  uploadImageFile,
  uploadMaterialPdf: uploadMaterialFile,
  rechunkAllMaterials,
  saveChunksForMaterial,
  getMaterialsByConversation,
  getMaterialById,
  getMaterialImage,
  deleteMaterial,
  resolveConversationId,
  UploadLimitError,
  ConversationNotFoundError,
  DAILY_LIMIT_MESSAGE,
  DOCUMENT_LIMIT_MESSAGE,
  IMAGE_LIMIT_MESSAGE,
};
