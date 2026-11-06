/**
 * Skrip verifikasi idempotency endpoint `POST /api/chat` (BE-07).
 *
 * Versi tahan Gemini-401: karena seluruh GEMINI_API_KEY di environment ini
 * mengembalikan 401 (sehingga POST /api/chat tak pernah menghasilkan reply
 * sukses), invariant idempotency diperiksa TANPA membutuhkan jawaban Gemini.
 *
 * Menjalankan 8 pemeriksaan berurutan, mencetak `PASS`/`FAIL` per baris, lalu
 * ringkasan `PASS n/m`. Setiap pemeriksaan tetap dijalankan walau ada yang gagal;
 * exit code 1 bila minimal satu gagal. Cleanup dijalankan di `finally`.
 *
 * Dipakai sebagai bukti "merah" di Task 3 lalu "hijau" di Task 4. Tidak menambah
 * dependency: hanya `fetch` bawaan Node 18+, `crypto` bawaan, dan `pool` project.
 */

require('dotenv').config({ path: require('path').join(__dirname, '..', '.env') });
const crypto = require('crypto');

const pool = require('../src/config/database');

const PORT = process.env.PORT || 5000;
const BASE_URL = process.env.API_BASE_URL || `http://127.0.0.1:${PORT}`;

const USER_A = { email: 'qaui@example.com', password: 'rahasia123' };
const USER_B = { email: 'qa.ui@example.com', password: 'rahasia123' };

const MSG_1 = 'Apa itu topologi bintang?';
const MSG_2 = 'Apa itu alamat IP?';

const results = [];

function record(name, pass, detail) {
  results.push({ name, pass, detail });
  console.log(`${pass ? 'PASS' : 'FAIL'} ${name}${detail ? ` — ${detail}` : ''}`);
}

async function api(path, { method = 'GET', token, body } = {}) {
  const headers = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;

  const res = await fetch(`${BASE_URL}${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });

  let json = null;
  try {
    json = await res.json();
  } catch (_) {
    /* body bukan JSON — biarkan null */
  }
  return { status: res.status, json };
}

async function countBySender(sessionId, clientMessageId, sender) {
  const { rows } = await pool.query(
    `SELECT count(*)::int AS n
       FROM chat_messages
      WHERE session_id = $1 AND client_message_id = $2 AND sender = $3`,
    [sessionId, clientMessageId, sender]
  );
  return rows[0].n;
}

// Menjalankan satu pemeriksaan; error tak terduga dicatat sebagai FAIL, bukan crash.
async function runCheck(name, fn) {
  try {
    const outcome = await fn();
    record(name, outcome.pass, outcome.detail);
  } catch (err) {
    record(name, false, `error: ${err.message}`);
  }
}

async function main() {
  let token = null;
  let otherToken = null;
  let sessionId = null;
  let sessionCreated = false;

  // Marker unik per-run supaya run berulang tidak saling bertabrakan.
  const marker = `REPLAY-MARKER ${crypto.randomUUID()}`;

  console.log(`\n== Verifikasi idempotency chat (BE-07) ==`);
  console.log(`BASE_URL: ${BASE_URL}\n`);

  try {
    // 1. Login sebagai qaui@example.com
    await runCheck('1. login qaui@example.com', async () => {
      const { status, json } = await api('/api/auth/login', { method: 'POST', body: USER_A });
      token = json && json.token ? json.token : null;
      return { pass: status === 200 && !!token, detail: `status=${status}` };
    });

    // 2. Buat session baru
    await runCheck('2. buat session baru', async () => {
      const { status, json } = await api('/api/chats/new', { method: 'POST', token });
      sessionId = json && json.session ? json.session.id : null;
      sessionCreated = status === 201 && Number.isInteger(sessionId);
      return { pass: sessionCreated, detail: `status=${status}, sessionId=${sessionId}` };
    });

    // 3. Retry tidak menggandakan baris user (verify-1)
    await runCheck('3. retry verify-1 tidak menggandakan user row → user:1', async () => {
      if (!sessionCreated) return { pass: false, detail: 'session tidak tersedia' };
      const body = { session_id: sessionId, message: MSG_1, client_message_id: 'verify-1' };
      await api('/api/chat', { method: 'POST', token, body });
      await api('/api/chat', { method: 'POST', token, body });
      const user = await countBySender(sessionId, 'verify-1', 'user');
      return { pass: user === 1, detail: `user=${user}` };
    });

    // 4. Tiga request bersamaan tidak menggandakan (verify-2)
    await runCheck('4. tiga POST bersamaan verify-2 → user:1 bot<=1', async () => {
      if (!sessionCreated) return { pass: false, detail: 'session tidak tersedia' };
      const body = { session_id: sessionId, message: MSG_2, client_message_id: 'verify-2' };
      await Promise.all([
        api('/api/chat', { method: 'POST', token, body }),
        api('/api/chat', { method: 'POST', token, body }),
        api('/api/chat', { method: 'POST', token, body }),
      ]);
      const user = await countBySender(sessionId, 'verify-2', 'user');
      const bot = await countBySender(sessionId, 'verify-2', 'bot');
      const pass = user === 1 && bot <= 1;
      // Bersihkan baris verify-2 sekarang (seperti diminta ruling).
      await pool.query(
        `DELETE FROM chat_messages WHERE session_id = $1 AND client_message_id = 'verify-2'`,
        [sessionId]
      );
      return { pass, detail: `user=${user}, bot=${bot}` };
    });

    // 5. Replay mengembalikan reply bot tersimpan tanpa memanggil Gemini (verify-1)
    await runCheck('5. replay verify-1 mengembalikan bot tersimpan tanpa Gemini', async () => {
      if (!sessionCreated) return { pass: false, detail: 'session tidak tersedia' };
      // Bersihkan baris bot verify-1 yang mungkin ditinggalkan check 3 (Gemini sempat
      // sehat) supaya seed marker di bawah tidak berbenturan dengan unique index
      // uq_chat_messages_client_bot (session_id, client_message_id) WHERE sender='bot'.
      await pool.query(
        `DELETE FROM chat_messages
          WHERE session_id = $1 AND client_message_id = 'verify-1' AND sender = 'bot'`,
        [sessionId]
      );
      await pool.query(
        `INSERT INTO chat_messages (session_id, sender, message, client_message_id)
         VALUES ($1, 'bot', $2, 'verify-1')`,
        [sessionId, marker]
      );
      const res = await api('/api/chat', {
        method: 'POST',
        token,
        body: { session_id: sessionId, message: MSG_1, client_message_id: 'verify-1' },
      });
      const bot = await countBySender(sessionId, 'verify-1', 'bot');
      const replyMatches = res.json?.reply === marker;
      return {
        pass: res.status === 200 && replyMatches && bot === 1,
        detail: `status=${res.status}; replyMatch=${replyMatches}; bot=${bot}`,
      };
    });

    // 6. client_message_id 65 karakter → harus 400
    await runCheck('6. client_message_id 65 karakter → 400', async () => {
      if (!sessionCreated) return { pass: false, detail: 'session tidak tersedia' };
      const { status } = await api('/api/chat', {
        method: 'POST',
        token,
        body: {
          session_id: sessionId,
          message: 'cek panjang id',
          client_message_id: 'x'.repeat(65),
        },
      });
      return { pass: status === 400, detail: `status=${status}` };
    });

    // 7. User lain tidak boleh memakai session user pertama → 404
    await runCheck('7. session milik user lain → 404', async () => {
      const login = await api('/api/auth/login', { method: 'POST', body: USER_B });
      otherToken = login.json && login.json.token ? login.json.token : null;
      if (!otherToken) return { pass: false, detail: 'login qa.ui gagal' };
      if (!sessionCreated) return { pass: false, detail: 'session tidak tersedia' };
      const { status } = await api('/api/chat', {
        method: 'POST',
        token: otherToken,
        body: { session_id: sessionId, message: 'tes', client_message_id: 'verify-x' },
      });
      return { pass: status === 404, detail: `status=${status}` };
    });
  } finally {
    // 8. Reset / cleanup: hapus pesan verify-* lalu hapus session (cascade pesan).
    try {
      if (sessionCreated) {
        await pool.query(
          `DELETE FROM chat_messages
            WHERE session_id = $1 AND client_message_id IN ('verify-1','verify-2')`,
          [sessionId]
        );
        const del = await api(`/api/chats/${sessionId}`, { method: 'DELETE', token });
        record('8. reset: hapus pesan + session', del.status === 200, `status=${del.status}`);
      } else {
        record('8. reset: hapus pesan + session', true, 'tidak ada session yang dibuat');
      }
    } catch (err) {
      record('8. reset: hapus pesan + session', false, `error: ${err.message}`);
    }
  }

  const passed = results.filter((r) => r.pass).length;
  console.log(`\nPASS ${passed}/${results.length}`);
  process.exitCode = passed === results.length ? 0 : 1;
}

main()
  .catch((err) => {
    console.error('FATAL:', err.message);
    process.exitCode = 1;
  })
  .finally(() => pool.end());
