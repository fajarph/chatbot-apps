const test = require('node:test');
const assert = require('node:assert/strict');

const {
  setEnv,
  resetModules,
  load,
  installFetch,
  getFetchCalls,
  cleanup,
} = require('./helpers/aiTestKit');

test.afterEach(cleanup);

test('getProviderStatus deepseek: 1 key terkonfigurasi', () => {
  setEnv({
    AI_PROVIDER: 'deepseek',
    DEEPSEEK_API_KEY: 'test-deepseek-key',
    DEEPSEEK_MODEL: 'deepseek-test-model',
  });
  resetModules();

  const { getProviderStatus } = load('services/ai');
  const status = getProviderStatus();

  assert.deepEqual(status, {
    provider: 'deepseek',
    model: 'deepseek-test-model',
    totalKeys: 1,
    available: 1,
    unavailable: 0,
    currentKey: 1,
  });
});

test('getProviderStatus deepseek tanpa key: totalKeys 0', () => {
  setEnv({
    AI_PROVIDER: 'deepseek',
    DEEPSEEK_API_KEY: '   ',
    DEEPSEEK_MODEL: 'deepseek-test-model',
  });
  resetModules();

  const { getProviderStatus } = load('services/ai');
  const status = getProviderStatus();

  assert.deepEqual(status, {
    provider: 'deepseek',
    model: 'deepseek-test-model',
    totalKeys: 0,
    available: 0,
    unavailable: 1,
    currentKey: null,
  });
});

test('getProviderStatus gemini berbentuk benar dan tidak memanggil API', () => {
  setEnv({
    AI_PROVIDER: 'gemini',
    GEMINI_API_KEY_1: 'test-gemini-key',
    GEMINI_MODEL: 'gemini-test-model',
  });
  resetModules();

  let fetchCalled = false;
  installFetch(() => {
    fetchCalled = true;
    throw new Error('fetch tidak boleh dipanggil untuk status');
  });

  const { getProviderStatus } = load('services/ai');
  const status = getProviderStatus();

  assert.equal(status.provider, 'gemini');
  assert.equal(status.model, 'gemini-test-model');
  assert.equal(status.totalKeys, 1);
  assert.equal(status.available, 1);
  assert.equal(status.unavailable, 0);
  assert.equal(status.currentKey, 1);
  assert.equal(fetchCalled, false);
  assert.equal(getFetchCalls().length, 0);
});

test('systemController.getAiStatus meneruskan bentuk status yang sama', () => {
  setEnv({
    AI_PROVIDER: 'deepseek',
    DEEPSEEK_API_KEY: 'test-deepseek-key',
    DEEPSEEK_MODEL: 'deepseek-test-model',
  });
  resetModules();

  const { getAiStatus } = load('controllers/systemController');

  let payload = null;
  let statusCode = 200;

  getAiStatus({}, {
    json: (body) => {
      payload = body;
    },
    status: (code) => {
      statusCode = code;
      return { json: (body) => { payload = body; } };
    },
  });

  assert.equal(statusCode, 200);
  assert.deepEqual(payload, {
    provider: 'deepseek',
    model: 'deepseek-test-model',
    totalKeys: 1,
    available: 1,
    unavailable: 0,
    currentKey: 1,
  });
});
