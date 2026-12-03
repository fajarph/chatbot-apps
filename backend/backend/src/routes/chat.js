const express = require('express');
const router = express.Router();
const {
  createSession,
  getSessions,
  getSessionMessages,
  sendMessage,
  deleteSession,
  searchMessages,
} = require('../controllers/chatController');
const authMiddleware = require('../middleware/auth');

// Semua route chat butuh autentikasi
router.use(authMiddleware);

router.post('/new', createSession);           // Buat session baru
router.get('/', getSessions);                 // Ambil semua history
// Penting: route statis harus didaftarkan SEBELUM '/:id', kalau tidak
// "search" akan dianggap sebagai ID dan berakhir 400.
router.get('/search', searchMessages);        // Cari pesan milik user
router.get('/:id', getSessionMessages);       // Ambil pesan satu session
router.delete('/:id', deleteSession);         // Hapus session

module.exports = router;
