const pool = require('../config/database');
const { generateAnswer, streamAnswer } = require('../services/ragService');
const { AIError } = require('../services/ai');
const topicRepository = require('../repositories/topicRepository');
const { escapeLikePattern, buildSnippet } = require('../utils/searchUtils');

const DEFAULT_TITLES = new Set(['Chat Baru', 'New Chat']);

const isDefaultTitle = (title) => DEFAULT_TITLES.has(String(title || '').trim());

const generateTitle = (message) => {
  const cleaned = message.replace(/[?!.,]/g, '').trim();
  if (!cleaned) return 'Chat Baru';
  return cleaned.length > 50 ? `${cleaned.substring(0, 50)}...` : cleaned;
};

// File tidak disimpan di disk (memoryStorage) — tidak ada cleanup fisik yang diperlukan
const removeConversationUploadFiles = async (_sessionId, _userId) => {
  // no-op: file tidak pernah ditulis ke filesystem
};

// POST /api/chats/new — Buat session baru
const createSession = async (req, res) => {
  try {
    const result = await pool.query(
      'INSERT INTO chat_sessions (user_id, title) VALUES ($1, $2) RETURNING *',
      [req.user.id, 'Chat Baru']
    );
    res.status(201).json({ session: result.rows[0] });
  } catch (err) {
    console.error('Create session error:', err.message);
    res.status(500).json({ message: 'Gagal membuat chat baru' });
  }
};

// GET /api/chats — Ambil semua history chat user
const getSessions = async (req, res) => {
  try {
    const result = await pool.query(
      `SELECT s.id, s.title, s.created_at, s.updated_at,
              LEFT(lm.message, 160) AS last_message,
              lm.sender AS last_sender
       FROM chat_sessions s
       LEFT JOIN LATERAL (
         SELECT m.message, m.sender
         FROM chat_messages m
         WHERE m.session_id = s.id
         ORDER BY m.created_at DESC, m.id DESC
         LIMIT 1
       ) lm ON true
       WHERE s.user_id = $1
       ORDER BY s.updated_at DESC`,
      [req.user.id]
    );
    res.json({ sessions: result.rows });
  } catch (err) {
    console.error('Get sessions error:', err.message);
    res.status(500).json({ message: 'Gagal mengambil history chat' });
  }
};

// GET /api/chats/:id — Ambil isi percakapan satu session
const getSessionMessages = async (req, res) => {
  const { id } = req.params;

  if (!/^\d+$/.test(id)) {
    return res.status(400).json({ message: 'ID chat tidak valid' });
  }

  try {
    const sessionCheck = await pool.query(
      'SELECT id FROM chat_sessions WHERE id = $1 AND user_id = $2',
      [id, req.user.id]
    );
    if (sessionCheck.rows.length === 0) {
      return res.status(404).json({ message: 'Chat tidak ditemukan' });
    }

    const messages = await pool.query(
      `SELECT id, sender, message, source, "references", created_at
       FROM chat_messages WHERE session_id = $1 ORDER BY created_at ASC`,
      [id]
    );

    // JSONB sudah diparse `pg`; normalisasi NULL/tipe lain menjadi array agar
    // kontrak respons stabil untuk klien.
    res.json({
      messages: messages.rows.map((row) => ({
        ...row,
        references: Array.isArray(row.references) ? row.references : [],
      })),
    });
  } catch (err) {
    console.error('Get messages error:', err.message);
    res.status(500).json({ message: 'Gagal mengambil pesan' });
  }
};

// POST /api/chat — Kirim pesan dan dapatkan jawaban AI
const sendMessage = async (req, res) => {
  const { session_id, message, topicId } = req.body;

  if (!session_id || !message || !message.trim()) {
    return res.status(400).json({ message: 'session_id dan message wajib diisi' });
  }

  const clientMessageIdRaw = req.body.client_message_id;
  let clientMessageId = null;
  if (clientMessageIdRaw !== null && clientMessageIdRaw !== undefined) {
    clientMessageId = String(clientMessageIdRaw).trim();
    if (clientMessageId.length < 1 || clientMessageId.length > 64) {
      return res.status(400).json({ message: 'client_message_id tidak valid' });
    }
  }

  try {
    const sessionCheck = await pool.query(
      'SELECT * FROM chat_sessions WHERE id = $1 AND user_id = $2',
      [session_id, req.user.id]
    );
    if (sessionCheck.rows.length === 0) {
      return res.status(404).json({ message: 'Chat session tidak ditemukan' });
    }

    const session = sessionCheck.rows[0];
    const trimmedMessage = message.trim();

    const insertedUserResult = await pool.query(
      `INSERT INTO chat_messages (session_id, sender, message, client_message_id)
       VALUES ($1, 'user', $2, $3)
       ON CONFLICT DO NOTHING
       RETURNING id`,
      [session_id, trimmedMessage, clientMessageId]
    );
    const insertedUser = insertedUserResult.rows[0] ?? null;

    // Cabang replay: pesan user sudah ada (retry). Kembalikan balasan bot tersimpan
    // bila ada, tanpa memanggil generateAnswer; bila belum ada (percobaan sebelumnya
    // gagal), lanjut pipeline dengan session yang sudah dibaca.
    if (clientMessageId && !insertedUser) {
      const botRow = await pool.query(
        `SELECT message, source, "references" FROM chat_messages
         WHERE session_id = $1 AND client_message_id = $2 AND sender = 'bot'
         ORDER BY id LIMIT 1`,
        [session_id, clientMessageId]
      );
      if (botRow.rows.length > 0) {
        const storedBot = botRow.rows[0];
        return res.json({
          reply: storedBot.message,
          source: storedBot.source ?? 'fallback',
          sessionTitle: session.title,
          references: Array.isArray(storedBot.references) ? storedBot.references : [],
        });
      }
    }

    let sessionTitle = session.title;

    // Auto-rename sekali saat pesan pertama (sebelum AI, agar title tetap meski AI gagal)
    if (isDefaultTitle(session.title)) {
      sessionTitle = generateTitle(trimmedMessage);
      await pool.query(
        'UPDATE chat_sessions SET title = $1, updated_at = NOW() WHERE id = $2',
        [sessionTitle, session_id]
      );
    } else {
      await pool.query(
        'UPDATE chat_sessions SET updated_at = NOW() WHERE id = $1',
        [session_id]
      );
    }

    const historyResult = await pool.query(
      `SELECT sender, message FROM chat_messages
       WHERE session_id = $1
       ORDER BY created_at DESC LIMIT 10`,
      [session_id]
    );
    const history = historyResult.rows.reverse();

    const conversationHistory = history.map((msg) => ({
      role: msg.sender === 'user' ? 'user' : 'assistant',
      content: msg.message,
    }));

    let aiQuestion = trimmedMessage;
    
    if (topicId) {
      try {
        const topic = await topicRepository.getTopicById(topicId);
        if (topic) {
          const promptParts = [];
          if (topic.title) promptParts.push(`Topik: ${topic.title}`);
          if (topic.meeting_number) promptParts.push(`Pertemuan ${topic.meeting_number}`);
          
          const targetText = [];
          if (topic.cpmk) targetText.push(topic.cpmk);
          if (topic.sub_cpmk) targetText.push(topic.sub_cpmk);
          
          if (targetText.length > 0) {
            promptParts.push('Target Pembelajaran\n' + targetText.join('\n'));
          }
          
          const internalContext = promptParts.join('\n\n');
          
          if (internalContext) {
            aiQuestion = `${trimmedMessage}\n\n[CONTEXT INTERNAL RPS]\n${internalContext}`;
          }
        }
      } catch (err) {
        console.error('[Chat] Gagal mengambil detail topik untuk internal context:', err.message);
      }
    }

    const { reply: botReply, source, materialsUsed, references } = await generateAnswer(
      aiQuestion,
      conversationHistory,
      session_id
    );

    let finalSource = source || 'fallback';
    let finalReferences = Array.isArray(references) ? references : [];

    const insertedBotResult = await pool.query(
      `INSERT INTO chat_messages (session_id, sender, message, client_message_id, source, "references")
       VALUES ($1, 'bot', $2, $3, $4, $5::jsonb)
       ON CONFLICT DO NOTHING
       RETURNING id`,
      [session_id, botReply, clientMessageId, finalSource, JSON.stringify(finalReferences)]
    );

    let finalReply = botReply;
    if (insertedBotResult.rows.length === 0 && clientMessageId) {
      // Request kembar menang; baca balasan bot yang sudah tersimpan sebagai reply.
      const storedBot = await pool.query(
        `SELECT message, source, "references" FROM chat_messages
         WHERE session_id = $1 AND client_message_id = $2 AND sender = 'bot'
         ORDER BY id LIMIT 1`,
        [session_id, clientMessageId]
      );
      if (storedBot.rows.length > 0) {
        const stored = storedBot.rows[0];
        finalReply = stored.message;
        finalSource = stored.source ?? 'fallback';
        finalReferences = Array.isArray(stored.references) ? stored.references : [];
      }
    }

    res.json({
      reply: finalReply,
      source: finalSource,
      sessionTitle,
      ...(materialsUsed && { materialsUsed }),
      references: finalReferences,
    });
  } catch (err) {
    if (err instanceof AIError) {
      console.error('[Chat] AIError internal:', err.message);
      return res.status(err.statusCode).json({ message: err.publicMessage });
    }
    console.error('Send message error:', err.message);
    res.status(500).json({ message: 'Gagal mendapatkan respons dari AI' });
  }
};

// POST /api/chat/stream — versi SSE dari POST /api/chat
const startSse = (res) => {
  res.status(200).set({
    'Content-Type': 'text/event-stream; charset=utf-8',
    'Cache-Control': 'no-cache, no-transform',
    Connection: 'keep-alive',
    'X-Accel-Buffering': 'no',
  });
  if (typeof res.flushHeaders === 'function') res.flushHeaders();
};

const sendEvent = (res, payload) => {
  if (res.writableEnded) return;
  res.write(`data: ${JSON.stringify(payload)}\n\n`);
};

const streamMessage = async (req, res) => {
  const { session_id, message, topicId } = req.body;

  if (!session_id || !message || !message.trim()) {
    return res.status(400).json({ message: 'session_id dan message wajib diisi' });
  }

  const clientMessageIdRaw = req.body.client_message_id;
  let clientMessageId = null;
  if (clientMessageIdRaw !== null && clientMessageIdRaw !== undefined) {
    clientMessageId = String(clientMessageIdRaw).trim();
    if (clientMessageId.length < 1 || clientMessageId.length > 64) {
      return res.status(400).json({ message: 'client_message_id tidak valid' });
    }
  }

  try {
    const sessionCheck = await pool.query(
      'SELECT * FROM chat_sessions WHERE id = $1 AND user_id = $2',
      [session_id, req.user.id]
    );
    if (sessionCheck.rows.length === 0) {
      return res.status(404).json({ message: 'Chat session tidak ditemukan' });
    }

    const session = sessionCheck.rows[0];
    const trimmedMessage = message.trim();

    const insertedUserResult = await pool.query(
      `INSERT INTO chat_messages (session_id, sender, message, client_message_id)
       VALUES ($1, 'user', $2, $3)
       ON CONFLICT DO NOTHING
       RETURNING id`,
      [session_id, trimmedMessage, clientMessageId]
    );
    const insertedUser = insertedUserResult.rows[0] ?? null;

    // Replay: balasan bot sudah tersimpan → kirim sebagai satu event `done`.
    if (clientMessageId && !insertedUser) {
      const botRow = await pool.query(
        `SELECT message, source, "references" FROM chat_messages
         WHERE session_id = $1 AND client_message_id = $2 AND sender = 'bot'
         ORDER BY id LIMIT 1`,
        [session_id, clientMessageId]
      );
      if (botRow.rows.length > 0) {
        const storedBot = botRow.rows[0];
        startSse(res);
        sendEvent(res, {
          type: 'done',
          reply: storedBot.message,
          source: storedBot.source ?? 'fallback',
          sessionTitle: session.title,
          references: Array.isArray(storedBot.references) ? storedBot.references : [],
        });
        res.end();
        return;
      }
    }

    let sessionTitle = session.title;

    if (isDefaultTitle(session.title)) {
      sessionTitle = generateTitle(trimmedMessage);
      await pool.query(
        'UPDATE chat_sessions SET title = $1, updated_at = NOW() WHERE id = $2',
        [sessionTitle, session_id]
      );
    } else {
      await pool.query(
        'UPDATE chat_sessions SET updated_at = NOW() WHERE id = $1',
        [session_id]
      );
    }

    const historyResult = await pool.query(
      `SELECT sender, message FROM chat_messages
       WHERE session_id = $1
       ORDER BY created_at DESC LIMIT 10`,
      [session_id]
    );
    const history = historyResult.rows.reverse();

    const conversationHistory = history.map((msg) => ({
      role: msg.sender === 'user' ? 'user' : 'assistant',
      content: msg.message,
    }));

    let aiQuestion = trimmedMessage;

    if (topicId) {
      try {
        const topic = await topicRepository.getTopicById(topicId);
        if (topic) {
          const promptParts = [];
          if (topic.title) promptParts.push(`Topik: ${topic.title}`);
          if (topic.meeting_number) promptParts.push(`Pertemuan ${topic.meeting_number}`);

          const targetText = [];
          if (topic.cpmk) targetText.push(topic.cpmk);
          if (topic.sub_cpmk) targetText.push(topic.sub_cpmk);

          if (targetText.length > 0) {
            promptParts.push('Target Pembelajaran\n' + targetText.join('\n'));
          }

          const internalContext = promptParts.join('\n\n');
          if (internalContext) {
            aiQuestion = `${trimmedMessage}\n\n[CONTEXT INTERNAL RPS]\n${internalContext}`;
          }
        }
      } catch (err) {
        console.error('[Chat:stream] Gagal mengambil detail topik:', err.message);
      }
    }

    startSse(res);

    let finalReply = '';
    let finalSource = 'fallback';
    let finalReferences = [];
    let finalMaterialsUsed;

    try {
      for await (const event of streamAnswer(aiQuestion, conversationHistory, session_id)) {
        if (event.type === 'delta') {
          finalReply += event.text;
          sendEvent(res, { type: 'delta', text: event.text });
        } else if (event.type === 'done') {
          finalReply = event.reply || finalReply;
          finalSource = event.source || 'fallback';
          finalReferences = Array.isArray(event.references) ? event.references : [];
          finalMaterialsUsed = event.materialsUsed;
        }
      }
    } catch (err) {
      if (err instanceof AIError) {
        console.error('[Chat:stream] AIError:', err.message);
        sendEvent(res, {
          type: 'error',
          statusCode: err.statusCode,
          message: err.publicMessage,
        });
      } else {
        console.error('[Chat:stream] Error:', err.message);
        sendEvent(res, {
          type: 'error',
          statusCode: 500,
          message: 'Gagal mendapatkan respons dari AI',
        });
      }
      res.end();
      return;
    }

    const insertedBotResult = await pool.query(
      `INSERT INTO chat_messages (session_id, sender, message, client_message_id, source, "references")
       VALUES ($1, 'bot', $2, $3, $4, $5::jsonb)
       ON CONFLICT DO NOTHING
       RETURNING id`,
      [session_id, finalReply, clientMessageId, finalSource, JSON.stringify(finalReferences)]
    );

    if (insertedBotResult.rows.length === 0 && clientMessageId) {
      const storedBot = await pool.query(
        `SELECT message, source, "references" FROM chat_messages
         WHERE session_id = $1 AND client_message_id = $2 AND sender = 'bot'
         ORDER BY id LIMIT 1`,
        [session_id, clientMessageId]
      );
      if (storedBot.rows.length > 0) {
        const stored = storedBot.rows[0];
        finalReply = stored.message;
        finalSource = stored.source ?? 'fallback';
        finalReferences = Array.isArray(stored.references) ? stored.references : [];
      }
    }

    sendEvent(res, {
      type: 'done',
      reply: finalReply,
      source: finalSource,
      sessionTitle,
      ...(finalMaterialsUsed && { materialsUsed: finalMaterialsUsed }),
      references: finalReferences,
    });
    res.end();
  } catch (err) {
    console.error('[Chat:stream] Fatal:', err.message);
    if (!res.headersSent) {
      return res.status(500).json({ message: 'Gagal mendapatkan respons dari AI' });
    }
    sendEvent(res, {
      type: 'error',
      statusCode: 500,
      message: 'Gagal mendapatkan respons dari AI',
    });
    res.end();
  }
};

// DELETE /api/chats/:id — Hapus session chat (+ cascade messages & materials)
const deleteSession = async (req, res) => {
  const { id } = req.params;

  if (!/^\d+$/.test(id)) {
    return res.status(400).json({ message: 'ID chat tidak valid' });
  }

  try {
    const sessionCheck = await pool.query(
      'SELECT id FROM chat_sessions WHERE id = $1 AND user_id = $2',
      [id, req.user.id]
    );
    if (sessionCheck.rows.length === 0) {
      return res.status(404).json({ message: 'Chat tidak ditemukan' });
    }

    await removeConversationUploadFiles(id, req.user.id);

    const result = await pool.query(
      'DELETE FROM chat_sessions WHERE id = $1 AND user_id = $2 RETURNING id',
      [id, req.user.id]
    );

    if (result.rows.length === 0) {
      return res.status(404).json({ message: 'Chat tidak ditemukan' });
    }

    res.json({ message: 'Chat berhasil dihapus' });
  } catch (err) {
    console.error('Delete session error:', err.message);
    res.status(500).json({ message: 'Gagal menghapus chat' });
  }
};

// GET /api/chats/search — Cari pesan milik user (case-insensitive)
const searchMessages = async (req, res) => {
  const rawQuery = typeof req.query.q === 'string' ? req.query.q.trim() : '';

  if (rawQuery.length < 2) {
    return res.status(400).json({ message: 'Kata kunci pencarian minimal 2 karakter' });
  }
  if (rawQuery.length > 200) {
    return res.status(400).json({ message: 'Kata kunci pencarian maksimal 200 karakter' });
  }

  const parsePositiveInt = (value, fallback, max) => {
    const parsed = Number.parseInt(value, 10);
    if (!Number.isFinite(parsed) || parsed < 0) return fallback;
    return Math.min(parsed, max);
  };

  const limit = Math.max(1, parsePositiveInt(req.query.limit, 20, 50));
  const offset = parsePositiveInt(req.query.offset, 0, 100000);

  try {
    const pattern = `%${escapeLikePattern(rawQuery)}%`;

    const result = await pool.query(
      `SELECT m.id AS message_id, m.session_id, m.sender, m.message, m.created_at,
              s.title AS session_title,
              COUNT(*) OVER() AS total_count
       FROM chat_messages m
       JOIN chat_sessions s ON s.id = m.session_id
       WHERE s.user_id = $1 AND m.message ILIKE $2 ESCAPE '\\'
       ORDER BY m.created_at DESC, m.id DESC
       LIMIT $3 OFFSET $4`,
      [req.user.id, pattern, limit, offset]
    );

    const total = result.rows.length > 0 ? Number(result.rows[0].total_count) : 0;

    res.json({
      query: rawQuery,
      total,
      results: result.rows.map((row) => ({
        messageId: row.message_id,
        sessionId: row.session_id,
        sessionTitle: row.session_title,
        sender: row.sender,
        snippet: buildSnippet(row.message, rawQuery),
        createdAt: row.created_at,
      })),
    });
  } catch (err) {
    console.error('Search messages error:', err.message);
    res.status(500).json({ message: 'Gagal mencari pesan' });
  }
};

module.exports = {
  createSession,
  getSessions,
  getSessionMessages,
  sendMessage,
  streamMessage,
  deleteSession,
  searchMessages,
};
