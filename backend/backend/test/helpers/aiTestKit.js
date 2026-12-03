/**
 * Test kit untuk layer AI dual-provider.
 *
 * Aturan penting:
 * - Tidak pernah membaca `.env`. Sebelum module config di-load, cwd dipindah ke
 *   direktori temp kosong sehingga `dotenv.config()` tidak menemukan file apa pun.
 * - `global.fetch` selalu di-mock; tidak ada request jaringan nyata.
 * - Module di bawah `src/` di-reset agar registry/config membaca env terbaru.
 */
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const SRC_DIR = path.resolve(__dirname, '../../src');

const originalEnv = { ...process.env };
const originalFetch = global.fetch;

let isolatedDir = null;
let fetchCalls = [];
let activeConsole = null;

/** Pindah cwd ke direktori temp kosong sekali, supaya dotenv tidak melihat .env. */
const isolateCwd = () => {
  if (isolatedDir) return isolatedDir;

  isolatedDir = fs.mkdtempSync(path.join(os.tmpdir(), 'chatbot-ai-tests-'));
  process.chdir(isolatedDir);
  return isolatedDir;
};

const isManagedEnvKey = (key) =>
  key === 'AI_PROVIDER'
  || key.startsWith('DEEPSEEK_')
  || key.startsWith('GEMINI_');

const clearManagedEnv = () => {
  for (const key of Object.keys(process.env)) {
    if (isManagedEnvKey(key)) {
      delete process.env[key];
    }
  }
};

/**
 * Ganti seluruh env yang relevan dengan AI. Nilai `undefined` berarti unset.
 */
const setEnv = (env = {}) => {
  clearManagedEnv();

  for (const [key, value] of Object.entries(env)) {
    if (value === undefined || value === null) {
      delete process.env[key];
    } else {
      process.env[key] = String(value);
    }
  }
};

const restoreEnv = () => {
  for (const key of Object.keys(process.env)) {
    if (!(key in originalEnv)) {
      delete process.env[key];
    }
  }

  for (const [key, value] of Object.entries(originalEnv)) {
    process.env[key] = value;
  }
};

/** Hapus cache semua module `src/` agar config/registry membaca env terbaru. */
const resetModules = () => {
  isolateCwd();

  for (const key of Object.keys(require.cache)) {
    if (key.startsWith(SRC_DIR + path.sep)) {
      delete require.cache[key];
    }
  }
};

/** Load module dari `src/` berdasarkan path relatif, mis. "services/ai". */
const load = (relativePath) => require(path.join(SRC_DIR, relativePath));

/**
 * Install mock `global.fetch`.
 * @param {(url: string, options: object) => Promise<any>|any} impl
 */
const installFetch = (impl) => {
  fetchCalls = [];

  global.fetch = async (...args) => {
    fetchCalls.push(args);
    return impl(...args);
  };

  return fetchCalls;
};

const getFetchCalls = () => fetchCalls;

const restoreFetch = () => {
  fetchCalls = [];

  if (originalFetch === undefined) {
    delete global.fetch;
  } else {
    global.fetch = originalFetch;
  }
};

const stringifyArg = (arg) => {
  if (typeof arg === 'string') return arg;
  if (arg instanceof Error) return `${arg.name}: ${arg.message}`;
  try {
    return JSON.stringify(arg);
  } catch (_err) {
    return String(arg);
  }
};

/** Tangkap console.log/warn/error agar bisa diperiksa tanpa noise di output test. */
const captureConsole = () => {
  restoreConsole();

  const logs = [];
  const originals = {};

  for (const method of ['log', 'warn', 'error']) {
    originals[method] = console[method];
    console[method] = (...args) => {
      logs.push(args.map(stringifyArg).join(' '));
    };
  }

  activeConsole = { logs, originals };
  return activeConsole;
};

const restoreConsole = () => {
  if (!activeConsole) return;

  for (const [method, original] of Object.entries(activeConsole.originals)) {
    console[method] = original;
  }

  activeConsole = null;
};

/** Dipanggil di afterEach setiap file test. */
const cleanup = () => {
  restoreConsole();
  restoreFetch();
  restoreEnv();
};

/** Bentuk respons fetch tiruan. */
const jsonResponse = (status, body) => ({
  ok: status >= 200 && status < 300,
  status,
  json: async () => body,
});

const successBody = (content, finishReason = 'stop') => ({
  choices: [
    {
      message: { content },
      finish_reason: finishReason,
    },
  ],
});

const errorBody = (message) => ({
  error: { message },
});

const parseRequestBody = (callIndex = 0) => {
  const call = fetchCalls[callIndex];
  if (!call) throw new Error(`fetch call #${callIndex} tidak ada`);
  return JSON.parse(call[1].body);
};

const getRequestOptions = (callIndex = 0) => {
  const call = fetchCalls[callIndex];
  if (!call) throw new Error(`fetch call #${callIndex} tidak ada`);
  return call[1];
};

const getRequestUrl = (callIndex = 0) => {
  const call = fetchCalls[callIndex];
  if (!call) throw new Error(`fetch call #${callIndex} tidak ada`);
  return call[0];
};

const DEEPSEEK_TEST_ENV = {
  AI_PROVIDER: 'deepseek',
  DEEPSEEK_API_KEY: 'test-deepseek-key',
  DEEPSEEK_BASE_URL: 'https://deepseek.test',
  DEEPSEEK_MODEL: 'deepseek-test-model',
  DEEPSEEK_MAX_OUTPUT_TOKENS: '256',
  DEEPSEEK_TIMEOUT_MS: '1000',
};

module.exports = {
  SRC_DIR,
  isolateCwd,
  setEnv,
  restoreEnv,
  resetModules,
  load,
  installFetch,
  getFetchCalls,
  restoreFetch,
  captureConsole,
  restoreConsole,
  cleanup,
  jsonResponse,
  successBody,
  errorBody,
  parseRequestBody,
  getRequestOptions,
  getRequestUrl,
  DEEPSEEK_TEST_ENV,
};
