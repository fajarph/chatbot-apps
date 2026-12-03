const test = require('node:test');
const assert = require('node:assert/strict');

const {
  DEEPSEEK_TEST_ENV,
  setEnv,
  resetModules,
  load,
  installFetch,
  jsonResponse,
  successBody,
  parseRequestBody,
  captureConsole,
  cleanup,
} = require('./helpers/aiTestKit');

test.beforeEach(() => {
  captureConsole();
  setEnv(DEEPSEEK_TEST_ENV);
  resetModules();
});

test.afterEach(cleanup);

const loadAi = () => load('services/ai');

const RPS_TEXT = 'CPMK: Mahasiswa mampu menjelaskan protokol TCP/IP.';

test('RAG: system di indeks 0, blok RPS setelah system, dan message terakhir user', async () => {
  const ai = loadAi();
  installFetch(() => jsonResponse(200, successBody('Jawaban RAG')));

  const conversationHistory = [
    { role: 'user', content: 'q1' },
    { role: 'assistant', content: 'a1' },
    { role: 'user', content: 'q2 (pesan saat ini)' },
  ];

  const reply = await ai.generateRagResponse({
    question: 'Apa itu TCP?',
    chunks: [
      {
        materialTitle: 'Materi Jaringan',
        slideNumber: 3,
        slideTitle: 'Transport Layer',
        content: 'TCP adalah protokol transport yang andal.',
      },
    ],
    conversationHistory,
    rpsText: RPS_TEXT,
  });

  assert.equal(reply, 'Jawaban RAG');

  const { messages } = parseRequestBody(0);

  assert.equal(messages[0].role, 'system');
  assert.match(messages[0].content, /SiRPS/i);

  // Blok RPS: user berisi isi RPS, lalu assistant acknowledgement.
  assert.equal(messages[1].role, 'user');
  assert.match(messages[1].content, /\[RINGKASAN RPS/);
  assert.ok(messages[1].content.includes(RPS_TEXT));
  assert.match(messages[1].content, /\[SELESAI ISI RPS\]/);

  assert.equal(messages[2].role, 'assistant');
  assert.match(messages[2].content, /membaca RPS/i);

  // History setelah blok RPS, urutan tetap.
  assert.equal(messages[3].role, 'user');
  assert.equal(messages[3].content, 'q1');
  assert.equal(messages[4].role, 'assistant');
  assert.equal(messages[4].content, 'a1');

  // Pertanyaan RAG saat ini ada di akhir sebagai user.
  const last = messages[messages.length - 1];
  assert.equal(last.role, 'user');
  assert.match(last.content, /Apa itu TCP\?/);
  assert.match(last.content, /TCP adalah protokol transport yang andal\./);

  // History assistant tidak boleh berubah menjadi role `model`.
  assert.equal(messages.some((msg) => msg.role === 'model'), false);
  assert.equal(messages.filter((msg) => msg.role === 'assistant').length, 2);
});

test('RAG tanpa RPS: system lalu history, message terakhir tetap user', async () => {
  const ai = loadAi();
  installFetch(() => jsonResponse(200, successBody('ok')));

  await ai.generateRagResponse({
    question: 'Apa itu DNS?',
    chunks: [
      {
        materialTitle: 'Materi DNS',
        content: 'DNS menerjemahkan nama domain menjadi alamat IP.',
      },
    ],
    conversationHistory: [
      { role: 'user', content: 'q1' },
      { role: 'assistant', content: 'a1' },
      { role: 'user', content: 'q2' },
    ],
  });

  const { messages } = parseRequestBody(0);

  assert.equal(messages[0].role, 'system');
  assert.deepEqual(
    messages.slice(1).map((msg) => msg.role),
    ['user', 'assistant', 'user']
  );
  assert.equal(messages[messages.length - 1].role, 'user');
  assert.match(messages[messages.length - 1].content, /Apa itu DNS\?/);
});

test('fallback dengan history berakhir assistant menambah giliran user', async () => {
  const ai = loadAi();
  installFetch(() => jsonResponse(200, successBody('ok')));

  await ai.generateFallbackResponse([
    { role: 'user', content: 'q1' },
    { role: 'assistant', content: 'a1' },
  ]);

  const { messages } = parseRequestBody(0);

  assert.equal(messages[0].role, 'system');
  assert.deepEqual(
    messages.map((msg) => msg.role),
    ['system', 'user', 'assistant', 'user']
  );
  assert.equal(messages[messages.length - 1].content, 'Lanjutkan.');
  assert.equal(messages.some((msg) => msg.role === 'model'), false);
});
