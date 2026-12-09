const express = require('express');
const multer = require('multer');
const router = express.Router();
const {
  register,
  login,
  getMe,
  updateMe,
  uploadAvatar,
  deleteAvatar,
  getAvatar,
} = require('../controllers/authController');
const authMiddleware = require('../middleware/auth');
const { imageUpload } = require('../config/upload');

const AVATAR_MAX_MB = 2;

const handleUploadError = (err, _req, res, next) => {
  if (err instanceof multer.MulterError) {
    if (err.code === 'LIMIT_FILE_SIZE') {
      return res.status(400).json({ message: `Ukuran foto maksimal ${AVATAR_MAX_MB}MB.` });
    }
    return res.status(400).json({ message: err.message });
  }

  if (err) {
    // Error dari fileFilter (bukan MulterError) — samakan pesannya dengan
    // aturan avatar agar klien tidak melihat daftar format yang salah.
    return res.status(400).json({ message: 'Format foto harus JPG, PNG, atau WEBP.' });
  }

  next();
};

router.post('/register', register);
router.post('/login', login);
router.get('/me', authMiddleware, getMe);
router.patch('/me', authMiddleware, updateMe);
router.post(
  '/me/avatar',
  authMiddleware,
  imageUpload.single('file'),
  handleUploadError,
  uploadAvatar
);
router.delete('/me/avatar', authMiddleware, deleteAvatar);
router.get('/avatar/:userId', authMiddleware, getAvatar);

module.exports = router;
