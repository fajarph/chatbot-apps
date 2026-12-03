/**
 * Registry provider AI.
 *
 * Provider aktif dipilih lewat env `AI_PROVIDER` (case-insensitive, default
 * `gemini`). Setiap entry mengekspos antarmuka yang sama agar facade di
 * `services/ai/index.js` bisa mendelegasikan tanpa tahu provider konkret.
 */
const geminiService = require('../gemini/geminiService');
const geminiKeyManager = require('../gemini/keyManager');
const {
  geminiConfig,
  validateGeminiConfig,
  logGeminiStartup,
} = require('../../config/gemini');
const deepseekService = require('../deepseek/deepseekService');
const {
  deepseekConfig,
  validateDeepSeekConfig,
  logDeepSeekStartup,
} = require('../../config/deepseek');

const { AIError } = require('./errors');

const VALID_PROVIDER_IDS = ['gemini', 'deepseek'];

const normalizeProviderId = (value) => String(value ?? '').trim().toLowerCase();

const requestedProviderId = normalizeProviderId(process.env.AI_PROVIDER) || 'gemini';
const isKnownProvider = VALID_PROVIDER_IDS.includes(requestedProviderId);

const geminiProvider = {
  id: 'gemini',
  name: 'Google Gemini',
  active: isKnownProvider && requestedProviderId === 'gemini',
  generateFallbackResponse: (...args) => geminiService.generateFallbackResponse(...args),
  generateRagResponse: (...args) => geminiService.generateRagResponse(...args),
  generateUploadedMaterialChatResponse: (...args) =>
    geminiService.generateUploadedMaterialChatResponse(...args),
  generateFallbackResponseStream: (...args) =>
    geminiService.generateFallbackResponseStream(...args),
  generateRagResponseStream: (...args) => geminiService.generateRagResponseStream(...args),
  generateUploadedMaterialChatResponseStream: (...args) =>
    geminiService.generateUploadedMaterialChatResponseStream(...args),
  describeImage: (...args) => geminiService.describeImage(...args),
  getStatus: () => ({
    provider: 'gemini',
    model: geminiConfig.model,
    ...geminiKeyManager.getStatus(),
  }),
  validateConfig: validateGeminiConfig,
  logStartup: logGeminiStartup,
};

const deepseekProvider = {
  id: 'deepseek',
  name: 'DeepSeek',
  active: isKnownProvider && requestedProviderId === 'deepseek',
  generateFallbackResponse: (...args) => deepseekService.generateFallbackResponse(...args),
  generateRagResponse: (...args) => deepseekService.generateRagResponse(...args),
  generateUploadedMaterialChatResponse: (...args) =>
    deepseekService.generateUploadedMaterialChatResponse(...args),
  generateFallbackResponseStream: (...args) =>
    deepseekService.generateFallbackResponseStream(...args),
  generateRagResponseStream: (...args) => deepseekService.generateRagResponseStream(...args),
  generateUploadedMaterialChatResponseStream: (...args) =>
    deepseekService.generateUploadedMaterialChatResponseStream(...args),
  describeImage: (...args) => deepseekService.describeImage(...args),
  getStatus: () => {
    const hasKey = Boolean(deepseekConfig.apiKey.trim());

    return {
      provider: 'deepseek',
      model: deepseekConfig.model,
      totalKeys: hasKey ? 1 : 0,
      available: hasKey ? 1 : 0,
      unavailable: hasKey ? 0 : 1,
      currentKey: hasKey ? 1 : null,
    };
  },
  validateConfig: validateDeepSeekConfig,
  logStartup: logDeepSeekStartup,
};

const providers = [geminiProvider, deepseekProvider];

const getActiveProvider = () => {
  if (!isKnownProvider) {
    throw new AIError(
      `AI_PROVIDER "${process.env.AI_PROVIDER}" tidak dikenal. Nilai valid: gemini|deepseek`,
      500
    );
  }

  const provider = providers.find((entry) => entry.active);

  if (!provider) {
    throw new AIError(
      `Tidak ada provider AI aktif. Set AI_PROVIDER ke salah satu nilai valid: gemini|deepseek`,
      500
    );
  }

  return provider;
};

const getProviderStatus = () => getActiveProvider().getStatus();

module.exports = {
  providers,
  getActiveProvider,
  getProviderStatus,
  VALID_PROVIDER_IDS,
};
