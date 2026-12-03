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
  errorBody,
  captureConsole,
  cleanup,
} = require('./helpers/aiTestKit');

test.afterEach(cleanup);

const SECRET = 'sk-super-secret-deepseek-1234567890';

const setup = () => {
  setEnv({
    ...DEEPSEEK_TEST_ENV,
    DEEPSEEK_API_KEY: SECRET,
  });
  resetModules();
  return load('services/ai');
};

const assertNoSecret = (text, label) => {
  assert.equal(
    text.includes(SECRET),
    false,
    `${label} membocorkan API key DeepSeek`
  );
  assert.equal(
    /authorization/i.test(text),
    false,
    `${label} mencetak header Authorization`
  );
  assert.equal(
    /bearer\s+sk-/i.test(text),
    false,
    `${label} mencetak nilai Bearer`
  );
};

test('publicMessage error tidak memuat API key', async () => {
  const ai = setup();
  const capture = captureConsole();

  installFetch(() => jsonResponse(401, errorBody('Invalid API key')));

  await assert.rejects(
    () => ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
    (err) => {
      assertNoSecret(err.publicMessage, 'publicMessage');
      assertNoSecret(err.message, 'err.message');
      return true;
    }
  );

  assert.ok(capture.logs.length > 0, 'seharusnya ada log error internal');
  assertNoSecret(capture.logs.join('\n'), 'log error');
});

test('log sukses tidak mencetak API key maupun header Authorization', async () => {
  const ai = setup();
  const capture = captureConsole();

  installFetch(() => jsonResponse(200, successBody('Jawaban aman')));

  const reply = await ai.generateFallbackResponse([
    { role: 'user', content: 'Halo' },
  ]);

  assert.equal(reply, 'Jawaban aman');
  assertNoSecret(capture.logs.join('\n'), 'log sukses');
});
