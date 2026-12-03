/**
 * Facade layer AI — provider-agnostik.
 *
 * Konsumen (ragService, controller) cukup memanggil fungsi di sini; provider
 * aktif ditentukan oleh env `AI_PROVIDER`.
 */
const { AIError } = require('./errors');
const {
  providers,
  getActiveProvider,
  getProviderStatus,
} = require('./providerRegistry');

// GeminiError dipertahankan sebagai alias class yang sama agar kode lama
// (`instanceof GeminiError`) tetap benar.
const GeminiError = AIError;

const generateFallbackResponse = (...args) =>
  getActiveProvider().generateFallbackResponse(...args);

const generateRagResponse = (...args) =>
  getActiveProvider().generateRagResponse(...args);

const generateUploadedMaterialChatResponse = (...args) =>
  getActiveProvider().generateUploadedMaterialChatResponse(...args);

const generateFallbackResponseStream = (...args) =>
  getActiveProvider().generateFallbackResponseStream(...args);

const generateRagResponseStream = (...args) =>
  getActiveProvider().generateRagResponseStream(...args);

const generateUploadedMaterialChatResponseStream = (...args) =>
  getActiveProvider().generateUploadedMaterialChatResponseStream(...args);

const describeImage = (...args) => getActiveProvider().describeImage(...args);

const validateAiConfig = () => {
  const provider = getActiveProvider();

  try {
    provider.validateConfig();
  } catch (err) {
    throw new Error(`Provider AI aktif "${provider.id}": ${err.message}`);
  }
};

const logAiStartup = () => {
  const provider = getActiveProvider();

  console.log(`[AI] Provider aktif: ${provider.name} (${provider.id})`);
  provider.logStartup();
};

module.exports = {
  AIError,
  GeminiError,
  generateFallbackResponse,
  generateRagResponse,
  generateUploadedMaterialChatResponse,
  generateFallbackResponseStream,
  generateRagResponseStream,
  generateUploadedMaterialChatResponseStream,
  describeImage,
  getProviderStatus,
  getActiveProvider,
  validateAiConfig,
  logAiStartup,
  providers,
};
