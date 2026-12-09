const retrievalService = require('./retrieval');
const materialRepository = require('../repositories/materialRepository');
const {
  generateFallbackResponse,
  generateRagResponse,
  generateUploadedMaterialChatResponse,
  generateFallbackResponseStream,
  generateRagResponseStream,
  generateUploadedMaterialChatResponseStream,
} = require('./geminiService');
const { ragConfig } = require('../config/rag');
const { buildReferences } = require('../utils/referenceFormatter');
const { detectQuestionIntent } = require('../utils/questionIntent');
const { selectAnswerImages } = require('../utils/answerImageSelector');
const { isMaterialNotFoundReply, MATERIAL_NOT_FOUND_REPLY } = require('../constants/prompts');

const { getLatestRps } = require('./rpsParserService');

/**
 * Memastikan pesan terakhir di riwayat berisi pertanyaan efektif (termasuk
 * `[CONTEXT INTERNAL RPS]`). Tanpa ini, jalur fallback hanya melihat pesan
 * mentah dari DB dan kehilangan konteks topik yang dipilih.
 */
const withCurrentQuestion = (conversationHistory, question) => {
  const text = String(question || '').trim();
  const history = Array.isArray(conversationHistory) ? conversationHistory : [];

  if (!text) return history;
  if (history.length === 0) return [{ role: 'user', content: text }];

  const last = history[history.length - 1];
  if (last.role === 'user') {
    return [...history.slice(0, -1), { role: 'user', content: text }];
  }
  return [...history, { role: 'user', content: text }];
};

/**
 * Pilih gambar dari materi yang dikutip untuk ditampilkan bersama jawaban.
 * Best effort: kegagalan query tidak boleh menggagalkan jawaban AI.
 *
 * @param {string} question
 * @param {Array<object>} chunks chunk retrieval (berisi materialId + slideNumber)
 * @returns {Promise<Array<object>>}
 */
const resolveAnswerImages = async (question, chunks) => {
  try {
    const materialIds = [
      ...new Set(
        chunks
          .map((chunk) => Number(chunk?.materialId))
          .filter((id) => Number.isInteger(id) && id > 0)
      ),
    ];

    if (materialIds.length === 0) return [];

    const images = await materialRepository.findImagesByMaterialIds(materialIds);
    return selectAnswerImages({ question, chunks, images });
  } catch (err) {
    console.warn('[RAG] Gagal memilih gambar jawaban:', err.message);
    return [];
  }
};

/**
 * @param {string} question
 * @param {Array<{role: string, content: string}>} conversationHistory
 * @param {number} conversationId
 * @returns {Promise<import('./ragService').RagAnswer>}
 */
const generateAnswer = async (question, conversationHistory, conversationId) => {
  const trimmedQuestion = question?.trim();

  if (!trimmedQuestion) {
    throw new Error('Pertanyaan tidak boleh kosong');
  }

  // 1. Ambil RPS terbaru
  const rpsText = await getLatestRps();

  const intent = detectQuestionIntent(trimmedQuestion);
  const materialCount = await materialRepository.countMaterialsInConversation(conversationId);
  const hasUploadedMaterials = materialCount > 0;

  console.log(`[RAG] intent=${intent} | conversationId=${conversationId} | uploadedMaterials=${materialCount} | hasRps=${!!rpsText}`);

  if (intent !== 'material_question') {
    const currentHistory = withCurrentQuestion(conversationHistory, question);
    const reply = hasUploadedMaterials
      ? await generateUploadedMaterialChatResponse(currentHistory, rpsText)
      : await generateFallbackResponse(currentHistory, rpsText);

    return {
      reply,
      source: 'fallback',
      references: [],
      images: [],
    };
  }

  if (hasUploadedMaterials) {
    const relevantChunks = await retrievalService.searchRelevantChunks(trimmedQuestion, {
      conversationId,
      intent,
      limit: ragConfig.maxReferences,
    });

    if (relevantChunks.length > 0) {
      const topChunks = relevantChunks.slice(0, ragConfig.maxReferences);

      const reply = await generateRagResponse({
        question: trimmedQuestion,
        chunks: topChunks,
        conversationHistory,
        rpsText
      });

      const usedMaterial = !isMaterialNotFoundReply(reply);
      const images = usedMaterial ? await resolveAnswerImages(trimmedQuestion, topChunks) : [];

      return {
        reply,
        source: usedMaterial ? 'material' : 'fallback',
        ...(usedMaterial && {
          materialsUsed: [...new Set(topChunks.map((chunk) => chunk.materialTitle))],
          references: buildReferences(topChunks),
        }),
        ...(!usedMaterial && { references: [] }),
        images,
      };
    }

    return {
      reply: MATERIAL_NOT_FOUND_REPLY,
      source: 'fallback',
      references: [],
      images: [],
    };
  }

  const relevantChunks = await retrievalService.searchRelevantChunks(trimmedQuestion, {
    conversationId,
    intent,
    limit: ragConfig.maxReferences,
  });

  if (relevantChunks.length > 0) {
    const topChunks = relevantChunks.slice(0, ragConfig.maxReferences);
    const reply = await generateRagResponse({
      question: trimmedQuestion,
      chunks: topChunks,
      conversationHistory,
      rpsText
    });

    const usedMaterial = !isMaterialNotFoundReply(reply);
    const images = usedMaterial ? await resolveAnswerImages(trimmedQuestion, topChunks) : [];

    return {
      reply,
      source: usedMaterial ? 'material' : 'fallback',
      ...(usedMaterial && {
        materialsUsed: [...new Set(topChunks.map((chunk) => chunk.materialTitle))],
        references: buildReferences(topChunks),
      }),
      ...(!usedMaterial && { references: [] }),
      images,
    };
  }

  const reply = await generateFallbackResponse(
    withCurrentQuestion(conversationHistory, question),
    rpsText
  );

  return {
    reply,
    source: 'fallback',
    references: [],
    images: [],
  };
};

/**
 * Versi streaming dari [generateAnswer]. Menghasilkan event:
 * - `{ type: 'delta', text }` untuk potongan jawaban,
 * - `{ type: 'done', reply, source, references, materialsUsed? }` di akhir.
 *
 * Keputusan RAG/fallback sama persis dengan versi non-streaming.
 */
async function* streamAnswer(question, conversationHistory, conversationId) {
  const trimmedQuestion = question?.trim();

  if (!trimmedQuestion) {
    throw new Error('Pertanyaan tidak boleh kosong');
  }

  const rpsText = await getLatestRps();
  const intent = detectQuestionIntent(trimmedQuestion);
  const materialCount = await materialRepository.countMaterialsInConversation(conversationId);
  const hasUploadedMaterials = materialCount > 0;

  console.log(`[RAG:stream] intent=${intent} | conversationId=${conversationId} | uploadedMaterials=${materialCount} | hasRps=${!!rpsText}`);

  if (intent !== 'material_question') {
    const currentHistory = withCurrentQuestion(conversationHistory, question);
    const generator = hasUploadedMaterials
      ? generateUploadedMaterialChatResponseStream(currentHistory, rpsText)
      : generateFallbackResponseStream(currentHistory, rpsText);

    let reply = '';
    for await (const delta of generator) {
      reply += delta;
      yield { type: 'delta', text: delta };
    }

    yield { type: 'done', reply, source: 'fallback', references: [], images: [] };
    return;
  }

  if (hasUploadedMaterials) {
    const relevantChunks = await retrievalService.searchRelevantChunks(trimmedQuestion, {
      conversationId,
      intent,
      limit: ragConfig.maxReferences,
    });

    if (relevantChunks.length > 0) {
      const topChunks = relevantChunks.slice(0, ragConfig.maxReferences);
      const generator = generateRagResponseStream({
        question: trimmedQuestion,
        chunks: topChunks,
        conversationHistory,
        rpsText,
      });

      let reply = '';
      for await (const delta of generator) {
        reply += delta;
        yield { type: 'delta', text: delta };
      }

      const usedMaterial = !isMaterialNotFoundReply(reply);
      const images = usedMaterial ? await resolveAnswerImages(trimmedQuestion, topChunks) : [];

      yield {
        type: 'done',
        reply,
        source: usedMaterial ? 'material' : 'fallback',
        references: usedMaterial ? buildReferences(topChunks) : [],
        ...(usedMaterial && {
          materialsUsed: [...new Set(topChunks.map((chunk) => chunk.materialTitle))],
        }),
        images,
      };
      return;
    }

    yield {
      type: 'done',
      reply: MATERIAL_NOT_FOUND_REPLY,
      source: 'fallback',
      references: [],
      images: [],
    };
    return;
  }

  const relevantChunks = await retrievalService.searchRelevantChunks(trimmedQuestion, {
    conversationId,
    intent,
    limit: ragConfig.maxReferences,
  });

  if (relevantChunks.length > 0) {
    const topChunks = relevantChunks.slice(0, ragConfig.maxReferences);
    const generator = generateRagResponseStream({
      question: trimmedQuestion,
      chunks: topChunks,
      conversationHistory,
      rpsText,
    });

    let reply = '';
    for await (const delta of generator) {
      reply += delta;
      yield { type: 'delta', text: delta };
    }

    const usedMaterial = !isMaterialNotFoundReply(reply);
    const images = usedMaterial ? await resolveAnswerImages(trimmedQuestion, topChunks) : [];

    yield {
      type: 'done',
      reply,
      source: usedMaterial ? 'material' : 'fallback',
      references: usedMaterial ? buildReferences(topChunks) : [],
      ...(usedMaterial && {
        materialsUsed: [...new Set(topChunks.map((chunk) => chunk.materialTitle))],
      }),
      images,
    };
    return;
  }

  const generator = generateFallbackResponseStream(
    withCurrentQuestion(conversationHistory, question),
    rpsText
  );
  let reply = '';
  for await (const delta of generator) {
    reply += delta;
    yield { type: 'delta', text: delta };
  }

  yield { type: 'done', reply, source: 'fallback', references: [], images: [] };
}

module.exports = {
  generateAnswer,
  streamAnswer,
  detectQuestionIntent,
};
