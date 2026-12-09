const express = require('express');
const multer = require('multer');
const { materialUpload, imageUpload, MAX_FILE_SIZE } = require('../config/upload');
const authMiddleware = require('../middleware/auth');
const requireAdmin = require('../middleware/requireAdmin');
const {
  uploadMaterial,
  uploadImageMaterial,
  getMaterials,
  getMaterialById,
  getMaterialImage,
  deleteMaterial,
  rechunkMaterials,
} = require('../controllers/materialController');

const router = express.Router();

const handleUploadError = (err, req, res, next) => {
  if (err instanceof multer.MulterError) {
    if (err.code === 'LIMIT_FILE_SIZE') {
      return res.status(400).json({
        message: `Ukuran file maksimal ${MAX_FILE_SIZE / (1024 * 1024)}MB`,
      });
    }
    return res.status(400).json({ message: err.message });
  }

  if (err) {
    return res.status(400).json({ message: err.message });
  }

  next();
};

router.use(authMiddleware);

// Rechunk memproses ulang SELURUH materi di database — batasi ke admin.
router.post('/rechunk', requireAdmin, rechunkMaterials);
router.post('/upload', materialUpload.single('file'), handleUploadError, uploadMaterial);
router.post('/upload-image', imageUpload.single('file'), handleUploadError, uploadImageMaterial);
router.get('/', getMaterials);
// Route gambar harus sebelum '/:id' agar tidak tertukar dengan parameter ID.
router.get('/:materialId/images/:imageId', getMaterialImage);
router.get('/:id', getMaterialById);
router.delete('/:id', deleteMaterial);

module.exports = router;
