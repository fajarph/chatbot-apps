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
  errorBody,
  captureConsole,
  cleanup,
} = require('./helpers/aiTestKit');

test.beforeEach(() => {
  captureConsole();
});

test.afterEach(cleanup);

const setup = (extraEnv = {}) => {
  setEnv({ ...DEEPSEEK_TEST_ENV, ...extraEnv });
  resetModules();

  const ai = load('services/ai');
  const service = load('services/deepseek/deepseekService');

  return { ai, service, AIError: ai.AIError };
};

const expectStatus = async ({ AIError }, call, expectedStatusCode) => {
  await assert.rejects(call, (err) => {
    assert.ok(err instanceof AIError, `expected AIError, got ${err?.name}: ${err?.message}`);
    assert.equal(err.statusCode, expectedStatusCode);
    assert.equal(typeof err.publicMessage, 'string');
    assert.ok(err.publicMessage.length > 0);
    return true;
  });
};

test('status 401, 403, 402, 429 dipetakan ke 503', async () => {
  for (const status of [401, 403, 402, 429]) {
    const ctx = setup();
    installFetch(() => jsonResponse(status, errorBody(`upstream ${status}`)));

    await expectStatus(
      ctx,
      () => ctx.ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
      503
    );

    assert.equal(getFetchCalls().length, 1, `status ${status} harus satu panggilan`);
  }
});

test('status 500 dan 503 dipetakan ke 502', async () => {
  for (const status of [500, 503]) {
    const ctx = setup();
    installFetch(() => jsonResponse(status, errorBody(`server ${status}`)));

    await expectStatus(
      ctx,
      () => ctx.ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
      502
    );
  }
});

test('status 400 dan 404 dipetakan ke 502', async () => {
  for (const status of [400, 404]) {
    const ctx = setup();
    installFetch(() => jsonResponse(status, errorBody(`client ${status}`)));

    await expectStatus(
      ctx,
      () => ctx.ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
      502
    );
  }
});

test('status lain dengan pesan "model" dipetakan ke 502', async () => {
  const ctx = setup();
  installFetch(() => jsonResponse(422, errorBody('The model is not available')));

  await expectStatus(
    ctx,
    () => ctx.ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
    502
  );
});

test('AbortError dari fetch dipetakan ke 503 tanpa sleep lama', async () => {
  const ctx = setup({ DEEPSEEK_TIMEOUT_MS: '10' });

  installFetch(() => {
    const err = new Error('The operation was aborted');
    err.name = 'AbortError';
    return Promise.reject(err);
  });

  await expectStatus(
    ctx,
    () => ctx.ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
    503
  );
});

test('timeout nyata via AbortController memicu 503', async () => {
  const ctx = setup({ DEEPSEEK_TIMEOUT_MS: '20' });

  installFetch((_url, options) => new Promise((_resolve, reject) => {
    options.signal.addEventListener('abort', () => {
      const err = new Error('aborted by timeout');
      err.name = 'AbortError';
      reject(err);
    });
  }));

  await expectStatus(
    ctx,
    () => ctx.ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
    503
  );
});

test('content kosong menghasilkan 502', async () => {
  const ctx = setup();
  installFetch(() => jsonResponse(200, successBody('', 'stop')));

  await expectStatus(
    ctx,
    () => ctx.ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
    502
  );
});

test('respons tanpa choices menghasilkan 502', async () => {
  const ctx = setup();
  installFetch(() => jsonResponse(200, { choices: [] }));

  await expectStatus(
    ctx,
    () => ctx.ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
    502
  );
});

test('respons bukan JSON menghasilkan 502', async () => {
  const ctx = setup();
  installFetch(() => ({
    ok: true,
    status: 200,
    json: async () => {
      throw new SyntaxError('Unexpected token < in JSON');
    },
  }));

  await expectStatus(
    ctx,
    () => ctx.ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
    502
  );
});

test('network error (bukan Abort) menghasilkan 502', async () => {
  const ctx = setup();
  installFetch(() => Promise.reject(new Error('ECONNRESET')));

  await expectStatus(
    ctx,
    () => ctx.ai.generateFallbackResponse([{ role: 'user', content: 'Halo' }]),
    502
  );
});
