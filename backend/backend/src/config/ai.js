require('dotenv').config();

// Pesan publik generik untuk semua kegagalan layanan AI. Jangan pernah
// menampilkan detail internal (status upstream, pesan API, dsb.) ke klien.
const SAFE_AI_MESSAGE = 'Terjadi masalah saat menghubungi layanan AI.';

module.exports = {
  SAFE_AI_MESSAGE,
};
