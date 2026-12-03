require('dotenv').config();

const deepseekConfig = {
  apiKey: (process.env.DEEPSEEK_API_KEY || '').trim(),
  baseUrl: (process.env.DEEPSEEK_BASE_URL || 'https://api.deepseek.com').replace(/\/+$/, ''),
  model: process.env.DEEPSEEK_MODEL || 'deepseek-flash',
  maxOutputTokens: Number(process.env.DEEPSEEK_MAX_OUTPUT_TOKENS) || 1024,
  timeoutMs: Number(process.env.DEEPSEEK_TIMEOUT_MS) || 60000,
  thinking: process.env.DEEPSEEK_THINKING === 'enabled' ? 'enabled' : 'disabled',
};

const validateDeepSeekConfig = () => {
  if (!deepseekConfig.apiKey.trim()) {
    throw new Error('DEEPSEEK_API_KEY belum diisi. Set DEEPSEEK_API_KEY di .env');
  }
};

const logDeepSeekStartup = () => {
  const configured = deepseekConfig.apiKey.trim() ? 'yes' : 'no';

  console.log('[DeepSeek] Provider: DeepSeek');
  console.log(`[DeepSeek] API key configured: ${configured}`);
  console.log(`[DeepSeek] Model aktif: ${deepseekConfig.model}`);
  console.log(`[DeepSeek] Max output tokens: ${deepseekConfig.maxOutputTokens}`);
  console.log(`[DeepSeek] Thinking: ${deepseekConfig.thinking}`);
};

module.exports = {
  deepseekConfig,
  validateDeepSeekConfig,
  logDeepSeekStartup,
};
