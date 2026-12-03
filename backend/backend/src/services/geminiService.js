/**
 * Backward-compatible export — facade AI provider-agnostik.
 *
 * Kode lama yang meng-import dari `services/geminiService` tetap berjalan;
 * provider aktif ditentukan oleh env AI_PROVIDER.
 */
module.exports = require('./ai');
