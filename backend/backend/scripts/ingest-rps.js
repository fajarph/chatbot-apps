/**
 * Memasukkan file RPS yang sudah ada di `uploads/rps/` ke database.
 *
 * Pemakaian:
 *   node scripts/ingest-rps.js                 # file terbaru di uploads/rps
 *   node scripts/ingest-rps.js <path-ke-pdf>   # file tertentu
 *
 * Skrip ini:
 * 1. mengekstrak teks dengan pipeline yang sama seperti upload admin,
 * 2. menyimpan baris baru di `rps_documents` (RPS terbaru = acuan chatbot),
 * 3. mem-parsing topik (CPMK/Sub-CPMK/pertemuan) ke `rps_topics`.
 */
require('dotenv').config();

const fs = require('fs');
const path = require('path');
const pool = require('../src/config/database');
const adminRepository = require('../src/repositories/adminRepository');
const { extractTextFromPdf } = require('../src/services/pdfService');
const rpsTopicService = require('../src/services/rpsTopicService');

const RPS_DIR = path.join(__dirname, '..', 'uploads', 'rps');

const latestFile = () => {
  const files = fs
    .readdirSync(RPS_DIR)
    .filter((name) => name.toLowerCase().endsWith('.pdf'))
    .map((name) => ({
      name,
      mtime: fs.statSync(path.join(RPS_DIR, name)).mtimeMs,
    }))
    .sort((a, b) => b.mtime - a.mtime);

  return files[0] ? path.join(RPS_DIR, files[0].name) : null;
};

const findAdminId = async () => {
  const result = await pool.query(
    "SELECT id FROM users WHERE role = 'admin' ORDER BY id LIMIT 1"
  );
  return result.rows[0]?.id ?? null;
};

(async () => {
  const filePath = process.argv[2] ? path.resolve(process.argv[2]) : latestFile();

  if (!filePath || !fs.existsSync(filePath)) {
    console.error('File RPS tidak ditemukan.');
    process.exitCode = 1;
    return;
  }

  try {
    const buffer = fs.readFileSync(filePath);
    console.log(`[Ingest] File: ${path.basename(filePath)} (${buffer.length} byte)`);

    const extractedText = (await extractTextFromPdf(buffer)).trim();
    console.log(`[Ingest] Teks terekstrak: ${extractedText.length} karakter`);

    const uploadedBy = await findAdminId();
    const saved = await adminRepository.saveRpsDocument({
      original_name: path.basename(filePath),
      file_name: path.basename(filePath),
      file_path: null,
      file_size: buffer.length,
      mime_type: 'application/pdf',
      extracted_text: extractedText,
      uploaded_by: uploadedBy,
    });

    console.log(`[Ingest] Tersimpan sebagai rps_documents.id=${saved.id}`);

    await rpsTopicService.parseAndSaveTopics(saved.id, extractedText);

    const topics = rpsTopicService.parseTopicsFromText(extractedText);
    console.log(`[Ingest] Topik terparse: ${topics.length}`);
    topics.forEach((topic) => {
      console.log(`  - Pertemuan ${topic.meeting_number}: ${topic.topic_title}`);
    });

    console.log('[Ingest] Selesai. RPS ini akan dipakai chatbot sebagai acuan.');
  } catch (err) {
    console.error('[Ingest] Gagal:', err.message);
    process.exitCode = 1;
  } finally {
    await pool.end();
  }
})();
