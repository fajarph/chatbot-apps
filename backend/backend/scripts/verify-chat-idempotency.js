/**
 * Skrip verifikasi idempotency endpoint `POST /api/chat` (BE-07).
 *
 * Menjalankan 8 pemeriksaan berurutan, mencetak `PASS`/`SKIP`/`FAIL` per baris,
 * lalu ringkasan `PASS n/m`. Setiap pemeriksaan tetap dijalankan walau ada yang
 * gagal; exit code 1 bila minimal satu gagal (SKIP tidak menggagalkan, tetapi
 * juga TIDAK dihitung sebagai PASS). Cleanup dijalankan di `finally`.
 *
 * Karena seluruh GEMINI_API_KEY di environment ini mengembalikan 401/503
 * (sehingga POST /api/chat tak pernah menghasilkan reply sukses), invariant
 * idempotency yang TIDAK bergantung pada Gemini (dedup baris user) tetap
 * diperiksa penuh, sedangkan bagian yang butuh reply Gemini (response 200 +
 * reply identik + baris bot) dilaporkan `SKIP (Gemini)` — bukan PASS diam-diam.
 * Bila Gemini sehat dan ada response 200, asersi penuh ditegakkan: reply harus
 * identik dan baris bot harus tepat 1; response 200 dengan reply berbeda tetap
 * FAIL (SKIP tidak boleh menyembunyikan kegagalan nyata).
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

// Kontrak endpoint memakai 502/503 untuk kegagalan model Gemini (lihat
// geminiService: GeminiError 502/503). Ini satu-satunya sumber SKIP di skrip ini.
const isGeminiFailure = (status) => status === 502 || status === 503;

function record(status, name, detail) {
  results.push({ status, name, detail });
  console.log(`${status} ${name}${detail ? ` — ${detail}` : ''}`);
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
    record(outcome.status, name, outcome.detail);
  } catch (err) {
    record('FAIL', name, `error: ${err.message}`);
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
      return { status: status === 200 && !!token ? 'PASS' : 'FAIL', detail: `status=${status}` };
    });

    // 2. Buat session baru
    await runCheck('2. buat session baru', async () => {
      const { status, json } = await api('/api/chats/new', { method: 'POST', token });
      sessionId = json && json.session ? json.session.id : null;
      sessionCreated = status === 201 && Number.isInteger(sessionId);
      return {
        status: sessionCreated ? 'PASS' : 'FAIL',
        detail: `status=${status}, sessionId=${sessionId}`,
      };
    });

    // 3. Retry tidak menggandakan baris user; bila Gemini sehat, kedua response
    //    harus 200 dengan reply identik dan {user:1, bot:1}.
    await runCheck('3. retry verify-1: 2×200 + reply sama + user:1 bot:1', async () => {
      if (!sessionCreated) return { status: 'FAIL', detail: 'session tidak tersedia' };
      const body = { session_id: sessionId, message: MSG_1, client_message_id: 'verify-1' };
      const res1 = await api('/api/chat', { method: 'POST', token, body });
      const res2 = await api('/api/chat', { method: 'POST', token, body });
      const user = await countBySender(sessionId, 'verify-1', 'user');
      const bot = await countBySender(sessionId, 'verify-1', 'bot');
      const statuses = [res1.status, res2.status];

      // Invariant inti (tanpa butuh Gemini): baris user tidak boleh dobel.
      if (user !== 1) {
        return { status: 'FAIL', detail: `user=${user} (harus 1)` };
      }

      // Ada response 200 → verifikasi penuh ditegakkan (strict).
      if (statuses.some((s) => s === 200)) {
        const all200 = statuses.every((s) => s === 200);
        const replyEqual =
          res1.json?.reply != null && res1.json.reply === res2.json?.reply;
        if (!all200 || !replyEqual || bot !== 1) {
          return {
            status: 'FAIL',
            detail: `status=${statuses.join('/')}; replySama=${replyEqual}; user=${user}; bot=${bot} (harus bot=1)`,
          };
        }
        return { status: 'PASS', detail: `user=${user}; bot=${bot}; replySama=true` };
      }

      // Tidak ada 200 dan ada kegagalan Gemini → bagian reply/bot tak bisa diverifikasi.
      if (statuses.some(isGeminiFailure)) {
        return {
          status: 'SKIP',
          detail: `Gemini (status=${statuses.join('/')}); user=${user} terverifikasi`,
        };
      }

      return { status: 'FAIL', detail: `status tak terduga=${statuses.join('/')}` };
    });

    // 4. Tiga request bersamaan tidak menggandakan; bila Gemini sehat, {user:1, bot:1}.
    await runCheck('4. tiga POST bersamaan verify-2 → user:1 bot:1', async () => {
      if (!sessionCreated) return { status: 'FAIL', detail: 'session tidak tersedia' };
      const body = { session_id: sessionId, message: MSG_2, client_message_id: 'verify-2' };
      const responses = await Promise.all([
        api('/api/chat', { method: 'POST', token, body }),
        api('/api/chat', { method: 'POST', token, body }),
        api('/api/chat', { method: 'POST', token, body }),
      ]);
      const user = await countBySender(sessionId, 'verify-2', 'user');
      const bot = await countBySender(sessionId, 'verify-2', 'bot');
      const statuses = responses.map((r) => r.status);

      // Bersihkan baris verify-2 sekarang (seperti diminta ruling).
      await pool.query(
        `DELETE FROM chat_messages WHERE session_id = $1 AND client_message_id = 'verify-2'`,
        [sessionId]
      );

      // Invariant inti (tanpa butuh Gemini): baris user tidak boleh dobel.
      if (user !== 1) {
        return { status: 'FAIL', detail: `user=${user} (harus 1)` };
      }

      // Ada response 200 → baris bot harus tepat 1 (bukan <= 1 yang bisa lolos kosong).
      if (statuses.some((s) => s === 200)) {
        const all200 = statuses.every((s) => s === 200);
        if (!all200 || bot !== 1) {
          return {
            status: 'FAIL',
            detail: `status=${statuses.join('/')}; user=${user}; bot=${bot} (harus bot=1)`,
          };
        }
        return { status: 'PASS', detail: `user=${user}; bot=${bot}` };
      }

      // Tanpa 200, baris bot memang tidak terbentuk → bagian ini di-SKIP (Gemini).
      if (statuses.some(isGeminiFailure)) {
        return {
          status: 'SKIP',
          detail: `Gemini (status=${statuses.join('/')}); user=${user} terverifikasi`,
        };
      }

      return { status: 'FAIL', detail: `status tak terduga=${statuses.join('/')}` };
    });

    // 5. Replay mengembalikan reply bot tersimpan tanpa memanggil Gemini (verify-1)
    await runCheck('5. replay verify-1 mengembalikan bot tersimpan tanpa Gemini', async () => {
      if (!sessionCreated) return { status: 'FAIL', detail: 'session tidak tersedia' };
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
      const pass = res.status === 200 && replyMatches && bot === 1;
      return {
        status: pass ? 'PASS' : 'FAIL',
        detail: `status=${res.status}; replyMatch=${replyMatches}; bot=${bot}`,
      };
    });

    // 6. client_message_id 65 karakter → harus 400
    await runCheck('6. client_message_id 65 karakter → 400', async () => {
      if (!sessionCreated) return { status: 'FAIL', detail: 'session tidak tersedia' };
      const { status } = await api('/api/chat', {
        method: 'POST',
        token,
        body: {
          session_id: sessionId,
          message: 'cek panjang id',
          client_message_id: 'x'.repeat(65),
        },
      });
      return { status: status === 400 ? 'PASS' : 'FAIL', detail: `status=${status}` };
    });

    // 7. User lain tidak boleh memakai session user pertama → 404
    await runCheck('7. session milik user lain → 404', async () => {
      const login = await api('/api/auth/login', { method: 'POST', body: USER_B });
      otherToken = login.json && login.json.token ? login.json.token : null;
      if (!otherToken) return { status: 'FAIL', detail: 'login qa.ui gagal' };
      if (!sessionCreated) return { status: 'FAIL', detail: 'session tidak tersedia' };
      const { status } = await api('/api/chat', {
        method: 'POST',
        token: otherToken,
        body: { session_id: sessionId, message: 'tes', client_message_id: 'verify-x' },
      });
      return { status: status === 404 ? 'PASS' : 'FAIL', detail: `status=${status}` };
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
        record(del.status === 200 ? 'PASS' : 'FAIL', '8. reset: hapus pesan + session', `status=${del.status}`);
      } else {
        record('PASS', '8. reset: hapus pesan + session', 'tidak ada session yang dibuat');
      }
    } catch (err) {
      record('FAIL', '8. reset: hapus pesan + session', `error: ${err.message}`);
    }
  }

  const passed = results.filter((r) => r.status === 'PASS').length;
  const skipped = results.filter((r) => r.status === 'SKIP').length;
  const failed = results.filter((r) => r.status === 'FAIL').length;
  const total = results.length;

  let summary = `PASS ${passed}/${total}`;
  const notes = [];
  if (skipped > 0) notes.push(`${skipped} skipped: Gemini`);
  if (failed > 0) notes.push(`${failed} failed`);
  if (notes.length > 0) summary += ` (${notes.join(', ')})`;
  console.log(`\n${summary}`);

  process.exitCode = failed === 0 ? 0 : 1;
}

main()
  .catch((err) => {
    console.error('FATAL:', err.message);
    process.exitCode = 1;
  })
  .finally(() => pool.end());
