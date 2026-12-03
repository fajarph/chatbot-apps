const test = require('node:test');
const assert = require('node:assert/strict');

const {
  setEnv,
  resetModules,
  load,
  cleanup,
} = require('./helpers/aiTestKit');

test.afterEach(cleanup);

test('provider default adalah gemini saat AI_PROVIDER tidak diset', () => {
  setEnv({
    AI_PROVIDER: undefined,
    GEMINI_API_KEY_1: 'test-gemini-key',
  });
  resetModules();

  const { getActiveProvider } = load('services/ai');
  const provider = getActiveProvider();

  assert.equal(provider.id, 'gemini');
  assert.equal(provider.name, 'Google Gemini');
  assert.equal(provider.active, true);
});

test('provider deepseek dipilih case-insensitive dan di-trim', () => {
  setEnv({
    AI_PROVIDER: '  DeEpSeEk  ',
    DEEPSEEK_API_KEY: 'test-deepseek-key',
  });
  resetModules();

  const { getActiveProvider } = load('services/ai');
  const provider = getActiveProvider();

  assert.equal(provider.id, 'deepseek');
  assert.equal(provider.name, 'DeepSeek');
  assert.equal(provider.active, true);
});

test('AI_PROVIDER tidak dikenal menghasilkan error yang jelas', () => {
  setEnv({ AI_PROVIDER: 'openai' });
  resetModules();

  const ai = load('services/ai');

  assert.throws(
    () => ai.getActiveProvider(),
    (err) => {
      assert.match(err.message, /tidak dikenal/i);
      assert.match(err.message, /openai/);
      assert.match(err.message, /gemini\|deepseek/);
      return true;
    }
  );

  assert.throws(() => ai.getProviderStatus(), /tidak dikenal/i);

  // Facade juga harus gagal sebelum menyentuh fetch/API.
  let fetchCalled = false;
  global.fetch = () => {
    fetchCalled = true;
    return Promise.reject(new Error('fetch tidak boleh dipanggil'));
  };

  return assert.rejects(
    async () => ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
    /tidak dikenal/i
  ).then(() => {
    assert.equal(fetchCalled, false);
  });
});

test('GeminiError adalah class yang sama dengan AIError (identitas lintas shim)', () => {
  setEnv({ AI_PROVIDER: 'gemini', GEMINI_API_KEY_1: 'test-gemini-key' });
  resetModules();

  const shim = load('services/geminiService');
  const ai = load('services/ai');

  assert.equal(shim.GeminiError, ai.AIError);

  const err = new shim.GeminiError('internal', 502);
  assert.ok(err instanceof ai.AIError);
  assert.ok(err instanceof shim.GeminiError);
  assert.equal(err.name, 'AIError');
  assert.equal(err.statusCode, 502);
});
