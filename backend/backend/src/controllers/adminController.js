const { extractTextFromPdf } = require('../services/pdfService');
const adminRepository = require('../repositories/adminRepository');
const rpsTopicService = require('../services/rpsTopicService');
const notificationService = require('../services/notificationService');

const uploadRps = async (req, res) => {
  try {
    if (!req.file) {
      return res.status(400).json({ message: 'File RPS wajib diupload.' });
    }

    const { originalname, size, mimetype, buffer } = req.file;
    const userId = req.user.id;

    // Extract text dari buffer (memoryStorage — tidak ada file di disk)
    const extractedText = await extractTextFromPdf(buffer);

    // Save to database
    const documentData = {
      original_name: originalname,
      file_name: originalname,
      file_path: null,
      file_size: size,
      mime_type: mimetype,
      extracted_text: extractedText,
      uploaded_by: userId
    };

    const savedDoc = await adminRepository.saveRpsDocument(documentData);

    await notificationService.notifyNewRps(originalname);

    // Fire-and-forget: parse topik dari RPS — tidak memblok response upload
    rpsTopicService.parseAndSaveTopics(savedDoc.id, extractedText).catch(err =>
      console.error('[adminController] Gagal parse topics:', err.message)
    );

    res.status(201).json({
      message: 'RPS berhasil diupload.',
      document: {
        id: savedDoc.id,
        original_name: savedDoc.original_name,
        file_size: savedDoc.file_size,
        created_at: savedDoc.created_at
      }
    });

  } catch (error) {
    console.error('Error in uploadRps:', error);
    res.status(500).json({ message: 'Terjadi kesalahan saat memproses RPS.' });
  }
};

const getLatestRps = async (req, res) => {
  try {
    const doc = await adminRepository.getLatestRpsDocument();
    if (!doc) {
      return res.json({ document: null });
    }
    const responsePayload = {
      document: {
        id: doc.id,
        original_name: doc.original_name,
        created_at: doc.created_at
      }
    };
    return res.json(responsePayload);
  } catch (error) {
    console.error('[adminController] Error in getLatestRps:', error.message);
    res.status(500).json({ message: 'Terjadi kesalahan saat mengambil RPS.' });
  }
};

module.exports = {
  uploadRps,
  getLatestRps
};
