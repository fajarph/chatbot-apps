const pdfParse = require('pdf-parse');
const { sanitizeExtractedText, validateExtractedText } = require('../utils/textSanitizer');

/**
 * Fallback untuk PDF modern/kompleks yang gagal dibaca pdf-parse 1.x.
 * `unpdf` memakai pdf.js versi baru yang mendukung xref/object stream modern.
 */
const extractPagesWithUnpdf = async (buffer) => {
  const { extractText, getDocumentProxy } = await import('unpdf');
  const pdf = await getDocumentProxy(new Uint8Array(buffer));
  const result = await extractText(pdf, { mergePages: false });
  const pageTexts = Array.isArray(result.text) ? result.text : [result.text];

  const pages = pageTexts
    .map((content, index) => ({
      slideNumber: index + 1,
      slideTitle: null,
      content: sanitizeExtractedText(content),
    }))
    .filter((page) => page.content.trim());

  const text = pages.map((page) => page.content).join('\n\n');
  validateExtractedText(text, 'PDF');

  return { text, pages };
};

/**
 * Ekstrak teks per halaman PDF. Satu halaman = satu slide (asumsi PDF dari PowerPoint).
 * @param {Buffer} buffer - Buffer isi file PDF (dari req.file.buffer via memoryStorage)
 * @returns {Promise<{ text: string, pages: Array<{ slideNumber: number, slideTitle: null, content: string }> }>}
 */
const extractPagesFromPdf = async (buffer) => {
  if (!buffer || !Buffer.isBuffer(buffer)) {
    throw new Error('Buffer PDF tidak valid');
  }

  // Kumpulkan teks per halaman via pagerender callback (API pdf-parse 1.1.1)
  const collectedPages = [];

  const renderPage = async (pageData) => {
    const textContent = await pageData.getTextContent();
    const rawText = textContent.items.map((item) => item.str).join(' ');
    const content = sanitizeExtractedText(rawText);

    if (content.trim()) {
      collectedPages.push({
        slideNumber: pageData.pageNumber,
        slideTitle: null,
        content,
      });
    }

    return content;
  };

  try {
    await pdfParse(buffer, { pagerender: renderPage });

    const pages = collectedPages;
    const text = pages.map((page) => page.content).join('\n\n');

    console.log(`[Extract:pdf] Halaman dengan teks: ${pages.length}`);
    console.log(`[Extract:pdf] Karakter setelah sanitasi: ${text.length}`);

    validateExtractedText(text, 'PDF');

    return { text, pages };
  } catch (err) {
    console.warn(`[Extract:pdf] pdf-parse gagal (${err.message}). Mencoba unpdf...`);

    try {
      const fallback = await extractPagesWithUnpdf(buffer);
      console.log(
        `[Extract:pdf] Fallback unpdf berhasil: ${fallback.pages.length} halaman, ${fallback.text.length} karakter`
      );
      return fallback;
    } catch (fallbackErr) {
      if (err.message.includes('tidak memiliki teks') || fallbackErr.message.includes('tidak memiliki teks')) {
        throw new Error('PDF tidak memiliki teks yang dapat dibaca. Gunakan PDF berbasis teks, bukan hasil scan.');
      }
      console.error('[PDF] Gagal membaca PDF dengan kedua parser:', fallbackErr.message);
      throw new Error(
        'PDF tidak dapat dibaca. Pastikan file tidak rusak, tidak terkunci password, dan bukan hasil scan.'
      );
    }
  }
};

/**
 * Ekstrak teks dari buffer PDF (gabungan semua halaman).
 * @param {Buffer} buffer - Buffer isi file PDF (dari req.file.buffer via memoryStorage)
 * @returns {Promise<string>}
 */
const extractTextFromPdf = async (buffer) => {
  const { text } = await extractPagesFromPdf(buffer);
  return text;
};

module.exports = {
  extractTextFromPdf,
  extractPagesFromPdf,
};
