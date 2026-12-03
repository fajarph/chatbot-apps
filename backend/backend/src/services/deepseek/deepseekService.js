const { deepseekConfig } = require('../../config/deepseek');
const { SAFE_AI_MESSAGE } = require('../../config/ai');
const { AIError } = require('../ai/errors');
const { buildRpsContextBlock } = require('../rpsContextService');
const {
  FALLBACK_SYSTEM_PROMPT,
  UPLOADED_MATERIAL_CHAT_PROMPT,
  RAG_SYSTEM_PROMPT,
  buildRagUserPrompt,
} = require('../../constants/prompts');

const MAX_CONTINUATION = 3;
const UNAVAILABLE_MESSAGE =
  'Layanan AI sedang tidak tersedia. Silakan coba lagi beberapa saat.';
const RPS_ACK_MESSAGE =
  'Baik, saya telah membaca RPS mata kuliah tersebut dan akan menggunakannya sebagai acuan utama.';

const formatHistoryForDeepSeek = (conversationHistory) => {
  return conversationHistory.map((msg) => ({
    role: msg.role === 'assistant' ? 'assistant' : 'user',
    content: msg.content,
  }));
};

/**
 * Menyisipkan konteks RPS tepat setelah system prompt dan sebelum history,
 * mengikuti pola provider Gemini. History asli tetap berada di akhir sehingga
 * pesan terakhir tidak pernah berupa role `assistant`.
 */
const injectRpsContext = (rpsText, messages) => {
  const contextBlock = buildRpsContextBlock(rpsText);
  if (!contextBlock) return messages;

  const [systemMessage, ...rest] = messages;

  return [
    systemMessage,
    {
      role: 'user',
      content: contextBlock,
    },
    {
      role: 'assistant',
      content: RPS_ACK_MESSAGE,
    },
    ...rest,
  ];
};

const buildMessages = (systemPrompt, conversationHistory, rpsText) => {
  const messages = [
    { role: 'system', content: systemPrompt },
    ...formatHistoryForDeepSeek(conversationHistory),
  ];

  const withRps = injectRpsContext(rpsText, messages);

  // Chat completion harus diakhiri giliran user. Ini hanya jaring pengaman;
  // alur normal selalu berakhir dengan pesan user.
  const lastMessage = withRps[withRps.length - 1];
  if (!lastMessage || lastMessage.role === 'assistant') {
    return [...withRps, { role: 'user', content: 'Lanjutkan.' }];
  }

  return withRps;
};

const unavailableError = (internalMessage, retryable = true) =>
  new AIError(internalMessage, 503, UNAVAILABLE_MESSAGE, retryable);

const badGatewayError = (internalMessage) =>
  new AIError(internalMessage, 502, SAFE_AI_MESSAGE, false);

const readErrorBody = async (response) => {
  try {
    const body = await response.json();
    const message = body?.error?.message || body?.message || '';
    return typeof message === 'string' ? message : '';
  } catch (_err) {
    return '';
  }
};

const handleHttpError = async (response) => {
  const status = response.status;
  const upstreamMessage = await readErrorBody(response);
  const lowerMessage = upstreamMessage.toLowerCase();

  console.error(
    `[DeepSeek] HTTP ${status}${upstreamMessage ? ` — ${upstreamMessage}` : ''}`
  );

  // Key tidak valid / tidak punya akses
  if (status === 401 || status === 403) {
    throw unavailableError(
      `DeepSeek menolak autentikasi (status ${status}). Periksa DEEPSEEK_API_KEY.`
    );
  }

  // Saldo / kuota habis
  if (status === 402) {
    throw unavailableError(
      `Saldo/kuota DeepSeek habis (status ${status}).`
    );
  }

  // Rate limit
  if (status === 429) {
    throw unavailableError(
      `Rate limit DeepSeek tercapai (status ${status}).`
    );
  }

  // Model tidak valid / tidak ditemukan
  if (status === 400 || status === 404 || lowerMessage.includes('model')) {
    throw badGatewayError(
      `Model DeepSeek "${deepseekConfig.model}" tidak valid atau tidak ditemukan: ${upstreamMessage || `status ${status}`}`
    );
  }

  // Server DeepSeek bermasalah
  if (status >= 500) {
    throw badGatewayError(
      `DeepSeek server error (status ${status}): ${upstreamMessage || 'tanpa detail'}`
    );
  }

  throw badGatewayError(
    `DeepSeek mengembalikan status ${status}: ${upstreamMessage || 'tanpa detail'}`
  );
};

const requestChatCompletion = async (messages) => {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), deepseekConfig.timeoutMs);

  let response;

  try {
    response = await fetch(`${deepseekConfig.baseUrl}/chat/completions`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${deepseekConfig.apiKey}`,
      },
      body: JSON.stringify({
        model: deepseekConfig.model,
        messages,
        max_tokens: deepseekConfig.maxOutputTokens,
        stream: false,
        thinking: { type: deepseekConfig.thinking },
      }),
      signal: controller.signal,
    });
  } catch (err) {
    if (err.name === 'AbortError') {
      console.error(
        `[DeepSeek] Request timeout setelah ${deepseekConfig.timeoutMs} ms`
      );
      throw unavailableError(
        `DeepSeek request timeout setelah ${deepseekConfig.timeoutMs} ms`
      );
    }

    console.error(`[DeepSeek] Gagal menghubungi API: ${err.message}`);
    throw badGatewayError(`DeepSeek network error: ${err.message}`);
  } finally {
    clearTimeout(timer);
  }

  if (!response.ok) {
    await handleHttpError(response);
  }

  try {
    return await response.json();
  } catch (err) {
    console.error(`[DeepSeek] Respons bukan JSON yang valid: ${err.message}`);
    throw badGatewayError('DeepSeek mengembalikan respons yang tidak valid');
  }
};

const executeChat = async (messages) => {
  let fullText = '';
  let currentMessages = messages;

  for (let iteration = 0; iteration <= MAX_CONTINUATION; iteration += 1) {
    const payload = await requestChatCompletion(currentMessages);
    const choice = payload?.choices?.[0];
    // reasoning_content sengaja diabaikan sepenuhnya.
    const partText = choice?.message?.content ?? '';
    const finishReason = choice?.finish_reason ?? null;

    if (!partText && !fullText) {
      throw badGatewayError('DeepSeek mengembalikan respons kosong');
    }

    fullText += partText;

    console.log(
      `[DeepSeek] Iterasi ${iteration + 1}: finish_reason=${finishReason}, panjang teks=${partText.length} karakter`
    );

    if (finishReason === 'stop' || finishReason === null || finishReason === undefined) {
      break;
    }

    if (finishReason === 'length') {
      if (iteration < MAX_CONTINUATION) {
        console.warn(
          `[DeepSeek] Respons terpotong (length) pada iterasi ${iteration + 1}. Meminta lanjutan...`
        );

        currentMessages = [
          ...currentMessages,
          { role: 'assistant', content: partText },
          { role: 'user', content: 'Lanjutkan.' },
        ];
        continue;
      }

      console.warn(
        `[DeepSeek] Batas iterasi continuation tercapai (${MAX_CONTINUATION}). Menggunakan teks yang sudah ada.`
      );
      break;
    }

    console.warn(`[DeepSeek] Berhenti dengan finish_reason=${finishReason}.`);
    break;
  }

  if (!fullText.trim()) {
    throw badGatewayError('DeepSeek mengembalikan respons kosong setelah continuation');
  }

  return fullText.trim();
};

const requestChatCompletionStream = async (messages) => {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), deepseekConfig.timeoutMs);

  try {
    const response = await fetch(`${deepseekConfig.baseUrl}/chat/completions`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${deepseekConfig.apiKey}`,
      },
      body: JSON.stringify({
        model: deepseekConfig.model,
        messages,
        max_tokens: deepseekConfig.maxOutputTokens,
        stream: true,
        thinking: { type: deepseekConfig.thinking },
      }),
      signal: controller.signal,
    });

    if (!response.ok) {
      await handleHttpError(response);
    }

    return { response, timer };
  } catch (err) {
    clearTimeout(timer);
    if (err instanceof AIError) throw err;
    if (err.name === 'AbortError') {
      throw unavailableError(`DeepSeek stream timeout setelah ${deepseekConfig.timeoutMs} ms`);
    }
    throw badGatewayError(`DeepSeek stream network error: ${err.message}`);
  }
};

/** Async generator: mengalirkan potongan teks jawaban DeepSeek. */
async function* streamChatCompletion(messages) {
  const { response, timer } = await requestChatCompletionStream(messages);
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  let fullText = '';
  let finished = false;

  try {
    while (!finished) {
      const { done, value } = await reader.read();
      if (done) break;

      buffer += decoder.decode(value, { stream: true });
      const lines = buffer.split('\n');
      buffer = lines.pop() ?? '';

      for (const rawLine of lines) {
        const line = rawLine.trim();
        if (!line.startsWith('data:')) continue;

        const data = line.slice(5).trim();
        if (data === '[DONE]') {
          finished = true;
          break;
        }

        let payload;
        try {
          payload = JSON.parse(data);
        } catch (_err) {
          continue;
        }

        // reasoning_content sengaja diabaikan.
        const delta = payload?.choices?.[0]?.delta?.content;
        if (delta) {
          fullText += delta;
          yield delta;
        }
      }
    }
  } catch (err) {
    if (err instanceof AIError) throw err;
    if (err.name === 'AbortError') {
      throw unavailableError(`DeepSeek stream timeout setelah ${deepseekConfig.timeoutMs} ms`);
    }
    throw badGatewayError(`DeepSeek stream error: ${err.message}`);
  } finally {
    clearTimeout(timer);
    try {
      reader.releaseLock();
    } catch (_err) {
      // ignore
    }
  }

  if (!fullText.trim()) {
    throw badGatewayError('DeepSeek mengembalikan respons kosong (stream)');
  }
}

const generateFallbackResponse = async (conversationHistory, rpsText) => {
  if (!conversationHistory || conversationHistory.length === 0) {
    throw new AIError('Riwayat percakapan tidak boleh kosong', 400);
  }

  const messages = buildMessages(FALLBACK_SYSTEM_PROMPT, conversationHistory, rpsText);
  return executeChat(messages);
};

async function* generateFallbackResponseStream(conversationHistory, rpsText) {
  if (!conversationHistory || conversationHistory.length === 0) {
    throw new AIError('Riwayat percakapan tidak boleh kosong', 400);
  }

  const messages = buildMessages(FALLBACK_SYSTEM_PROMPT, conversationHistory, rpsText);
  yield* streamChatCompletion(messages);
}

const generateUploadedMaterialChatResponse = async (conversationHistory, rpsText) => {
  if (!conversationHistory || conversationHistory.length === 0) {
    throw new AIError('Riwayat percakapan tidak boleh kosong', 400);
  }

  const messages = buildMessages(
    UPLOADED_MATERIAL_CHAT_PROMPT,
    conversationHistory,
    rpsText
  );
  return executeChat(messages);
};

const generateRagResponse = async ({ question, chunks, conversationHistory = [], rpsText }) => {
  if (!question?.trim()) {
    throw new AIError('Pertanyaan tidak boleh kosong', 400);
  }

  if (!chunks || chunks.length === 0) {
    throw new AIError('Chunk materi tidak boleh kosong untuk mode RAG', 400);
  }

  const priorHistory = conversationHistory.slice(0, -1);
  const ragPrompt = buildRagUserPrompt(question, chunks);

  const messages = buildMessages(
    RAG_SYSTEM_PROMPT,
    [...priorHistory, { role: 'user', content: ragPrompt }],
    rpsText
  );

  return executeChat(messages);
};

async function* generateUploadedMaterialChatResponseStream(conversationHistory, rpsText) {
  if (!conversationHistory || conversationHistory.length === 0) {
    throw new AIError('Riwayat percakapan tidak boleh kosong', 400);
  }

  const messages = buildMessages(
    UPLOADED_MATERIAL_CHAT_PROMPT,
    conversationHistory,
    rpsText
  );
  yield* streamChatCompletion(messages);
}

async function* generateRagResponseStream({ question, chunks, conversationHistory = [], rpsText }) {
  if (!question?.trim()) {
    throw new AIError('Pertanyaan tidak boleh kosong', 400);
  }

  if (!chunks || chunks.length === 0) {
    throw new AIError('Chunk materi tidak boleh kosong untuk mode RAG', 400);
  }

  const priorHistory = conversationHistory.slice(0, -1);
  const ragPrompt = buildRagUserPrompt(question, chunks);

  const messages = buildMessages(
    RAG_SYSTEM_PROMPT,
    [...priorHistory, { role: 'user', content: ragPrompt }],
    rpsText
  );

  yield* streamChatCompletion(messages);
}

const IMAGE_DESCRIPTION_PROMPT =
  'Kamu asisten belajar. Ekstrak semua teks yang terlihat pada gambar dan jelaskan isi gambar secara ringkas dan faktual dalam bahasa Indonesia. Jika gambar berisi diagram/tabel, jelaskan komponen dan hubungannya. Jangan menambahkan informasi yang tidak terlihat.';

const describeImage = async (buffer, mimeType = 'image/jpeg') => {
  if (!Buffer.isBuffer(buffer) || buffer.length === 0) {
    throw badGatewayError('Buffer gambar kosong');
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), deepseekConfig.timeoutMs);
  const dataUrl = `data:${mimeType};base64,${buffer.toString('base64')}`;

  let response;
  try {
    response = await fetch(`${deepseekConfig.baseUrl}/chat/completions`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${deepseekConfig.apiKey}`,
      },
      body: JSON.stringify({
        model: deepseekConfig.model,
        messages: [
          {
            role: 'user',
            content: [
              { type: 'text', text: IMAGE_DESCRIPTION_PROMPT },
              { type: 'image_url', image_url: { url: dataUrl } },
            ],
          },
        ],
        max_tokens: 1024,
        stream: false,
        thinking: { type: 'disabled' },
      }),
      signal: controller.signal,
    });
  } catch (err) {
    if (err.name === 'AbortError') {
      throw unavailableError('DeepSeek vision timeout');
    }
    throw badGatewayError(`DeepSeek vision network error: ${err.message}`);
  } finally {
    clearTimeout(timer);
  }

  if (!response.ok) {
    await handleHttpError(response);
  }

  const payload = await response.json();
  const text = payload?.choices?.[0]?.message?.content;
  if (!text || !String(text).trim()) {
    throw badGatewayError('DeepSeek tidak mengembalikan deskripsi gambar');
  }
  return String(text).trim();
};

module.exports = {
  generateFallbackResponse,
  generateUploadedMaterialChatResponse,
  generateRagResponse,
  generateFallbackResponseStream,
  generateUploadedMaterialChatResponseStream,
  generateRagResponseStream,
  formatHistoryForDeepSeek,
  injectRpsContext,
  describeImage,
};
