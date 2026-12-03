const test = require('node:test');
const assert = require('node:assert/strict');

const {
  DEEPSEEK_TEST_ENV,
  setEnv,
  resetModules,
  load,
  installFetch,
  getFetchCalls,
  jsonResponse,
  successBody,
  parseRequestBody,
  getRequestOptions,
  getRequestUrl,
  cleanup,
} = require('./helpers/aiTestKit');

test.afterEach(cleanup);

const loadDeepSeekAi = (extraEnv = {}) => {
  setEnv({ ...DEEPSEEK_TEST_ENV, ...extraEnv });
  resetModules();
  return load('services/ai');
};

test('DeepSeek sukses (finish_reason stop) mengembalikan string content', async () => {
  const ai = loadDeepSeekAi();

  installFetch(() => jsonResponse(200, successBody('Halo, ini jawaban DeepSeek.')));

  const reply = await ai.generateFallbackResponse([
    { role: 'user', content: 'Halo' },
  ]);

  assert.equal(typeof reply, 'string');
  assert.equal(reply, 'Halo, ini jawaban DeepSeek.');
  assert.equal(getFetchCalls().length, 1);

  assert.equal(getRequestUrl(0), 'https://deepseek.test/chat/completions');

  const options = getRequestOptions(0);
  assert.equal(options.method, 'POST');
  assert.equal(options.headers['Content-Type'], 'application/json');
  assert.equal(
    options.headers.Authorization,
    `Bearer ${DEEPSEEK_TEST_ENV.DEEPSEEK_API_KEY}`
  );

  const body = parseRequestBody(0);
  assert.equal(body.model, DEEPSEEK_TEST_ENV.DEEPSEEK_MODEL);
  assert.equal(body.max_tokens, 256);
  assert.equal(body.stream, false);
  assert.deepEqual(body.thinking, { type: 'disabled' });

  assert.equal(body.messages[0].role, 'system');
  assert.equal(body.messages[1].role, 'user');
  assert.equal(body.messages[1].content, 'Halo');
});

test('finish_reason length memicu continuation, teks digabung, lalu stop', async () => {
  const ai = loadDeepSeekAi({ DEEPSEEK_THINKING: 'enabled' });

  const responses = [
    jsonResponse(200, successBody('Bagian pertama. ', 'length')),
    jsonResponse(200, successBody('Bagian kedua.', 'stop')),
  ];

  installFetch(() => responses.shift());

  const reply = await ai.generateFallbackResponse([
    { role: 'user', content: 'Jelaskan TCP' },
  ]);

  assert.equal(reply, 'Bagian pertama. Bagian kedua.');
  assert.equal(getFetchCalls().length, 2);

  const firstMessages = parseRequestBody(0).messages;
  assert.deepEqual(
    firstMessages.map((msg) => msg.role),
    ['system', 'user']
  );

  const secondMessages = parseRequestBody(1).messages;
  assert.deepEqual(
    secondMessages.map((msg) => msg.role),
    ['system', 'user', 'assistant', 'user']
  );
  assert.equal(secondMessages[2].content, 'Bagian pertama. ');
  assert.equal(secondMessages[3].content, 'Lanjutkan.');
});

test('continuation berhenti maksimal 3 kali (total 4 panggilan)', async () => {
  const ai = loadDeepSeekAi();

  let call = 0;
  installFetch(() => {
    call += 1;
    return jsonResponse(200, successBody(`bagian${call} `, 'length'));
  });

  const reply = await ai.generateFallbackResponse([
    { role: 'user', content: 'Tulis panjang' },
  ]);

  assert.equal(getFetchCalls().length, 4);
  assert.equal(reply, 'bagian1 bagian2 bagian3 bagian4');
});

test('history assistant dipertahankan sebagai role assistant (bukan model)', async () => {
  const ai = loadDeepSeekAi();
  installFetch(() => jsonResponse(200, successBody('ok')));

  await ai.generateFallbackResponse([
    { role: 'user', content: 'q1' },
    { role: 'assistant', content: 'a1' },
    { role: 'user', content: 'q2' },
  ]);

  const messages = parseRequestBody(0).messages;
  assert.deepEqual(
    messages.map((msg) => msg.role),
    ['system', 'user', 'assistant', 'user']
  );
  assert.equal(messages[2].content, 'a1');
  assert.equal(
    messages.some((msg) => msg.role === 'model'),
    false
  );
  assert.equal(messages[messages.length - 1].role, 'user');
});

test('riwayat kosong ditolak sebelum memanggil fetch', async () => {
  const ai = loadDeepSeekAi();
  let called = false;
  installFetch(() => {
    called = true;
    return jsonResponse(200, successBody('x'));
  });

  await assert.rejects(
    () => ai.generateFallbackResponse([]),
    (err) => {
      assert.equal(err.statusCode, 400);
      return true;
    }
  );

  assert.equal(called, false);
});
