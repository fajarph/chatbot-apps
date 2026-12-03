require('dotenv').config();

const keyManager = require('../services/gemini/keyManager');
// Sumber tunggal pesan aman AI; re-export agar import lama tetap valid.
const { SAFE_AI_MESSAGE } = require('./ai');

const geminiConfig = {
  model: process.env.GEMINI_MODEL || 'gemini-3.8-flash',
  maxOutputTokens: Number(process.env.GEMINI_MAX_OUTPUT_TOKENS) || 1024,
};

const validateGeminiConfig = () => {
  keyManager.loadKeys();

  if (!keyManager.hasKeys()) {
    throw new Error(
      'Tidak ada Gemini API key ditemukan. Set GEMINI_API_KEY_1, GEMINI_API_KEY_2, ... di file .env'
    );
  }
};

const logGeminiStartup = () => {
  keyManager.loadKeys();
  const status = keyManager.getStatus();

  console.log(`[Gemini] Total API Keys: ${status.totalKeys}`);
  console.log(`[Gemini] Available: ${status.available} | Unavailable: ${status.unavailable}`);
  console.log(`[Gemini] Model aktif: ${geminiConfig.model}`);
  console.log(`[Gemini] Max output tokens: ${geminiConfig.maxOutputTokens}`);
};

module.exports = {
  geminiConfig,
  validateGeminiConfig,
  logGeminiStartup,
  SAFE_AI_MESSAGE,
};
