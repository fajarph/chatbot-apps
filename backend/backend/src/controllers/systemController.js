const { getProviderStatus } = require('../services/ai');

// GET /api/system/ai-status
const getAiStatus = (_req, res) => {
  try {
    const status = getProviderStatus();

    res.json({
      provider: status.provider,
      model: status.model,
      totalKeys: status.totalKeys,
      available: status.available,
      unavailable: status.unavailable,
      currentKey: status.currentKey,
    });
  } catch (err) {
    console.error('[System] Gagal membaca status AI:', err.message);
    res.status(500).json({ message: 'Gagal membaca status layanan AI' });
  }
};

module.exports = {
  getAiStatus,
};
