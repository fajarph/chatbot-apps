const {
  extractCpmkList,
  extractSubCpmkList,
  parseTopicsFromText,
  cleanText,
} = require('./rpsTopicService');

const MAX_RAW_CHARS = 30000;

// RPS jarang berubah; cache mencegah parsing 38k karakter di setiap pesan.
let contextCache = { source: null, block: '' };

/** Identitas singkat mata kuliah dari halaman pengesahan. */
const extractIdentity = (text) => {
  const name = text.match(
    /Nama\s*Mata\s*Kuliah\s*:\s*([^\n]{3,120}?)(?=\s+Nomor\s*Kode|\n|$)/i
  );
  const code = text.match(
    /Nomor\s*Kode[^\n]{0,40}?:\s*([^\s]{3,40})\s*\/\s*(\d+)\s*SKS/i
  );

  return [
    name?.[1] ? cleanText(name[1]) : null,
    code ? `${code[1]} — ${code[2]} SKS` : null,
  ]
    .filter(Boolean)
    .join(' — ');
};

/**
 * Membangun blok konteks RPS yang dikirim ke provider AI pada SETIAP panggilan.
 *
 * Terdiri dari ringkasan terstruktur (identitas, CPMK, Sub-CPMK, rencana
 * pertemuan) + isi RPS lengkap. `chatController` dan kedua provider hanya perlu
 * memanggil fungsi ini agar perilaku Gemini/DeepSeek identik.
 *
 * @param {string|null} rpsText
 * @returns {string}
 */
const buildRpsContextBlock = (rpsText) => {
  const text = String(rpsText || '').trim();
  if (!text) return '';

  if (contextCache.source === text) {
    return contextCache.block;
  }

  const cpmk = extractCpmkList(text);
  const subCpmk = extractSubCpmkList(text);
  const topics = parseTopicsFromText(text)
    .slice()
    .sort((a, b) => a.meeting_number - b.meeting_number);

  const lines = ['[RINGKASAN RPS — ACUAN WAJIB]'];

  const identity = extractIdentity(text);
  if (identity) {
    lines.push(`Mata kuliah: ${identity}`);
  }

  if (cpmk.length > 0) {
    lines.push('CPMK:');
    cpmk.forEach((item) => lines.push(`- ${item.code}: ${item.text.slice(0, 350)}`));
  }

  if (subCpmk.length > 0) {
    lines.push('Sub-CPMK:');
    subCpmk.forEach((item) => lines.push(`- ${item.code}: ${item.text.slice(0, 400)}`));
  }

  if (topics.length > 0) {
    lines.push('Rencana pertemuan:');
    topics.forEach((topic) => {
      const subLabel = topic.sub_cpmk?.split(':')[0]?.trim();
      const suffix = subLabel ? ` (${subLabel})` : '';
      lines.push(`- Pertemuan ${topic.meeting_number}: ${topic.topic_title}${suffix}`);
    });
  }

  lines.push('[SELESAI RINGKASAN]');
  lines.push('');
  lines.push('[ISI RPS LENGKAP]');
  lines.push(text.slice(0, MAX_RAW_CHARS));
  if (text.length > MAX_RAW_CHARS) {
    lines.push('[...isi RPS dipotong karena batas konteks...]');
  }
  lines.push('[SELESAI ISI RPS]');

  const block = lines.join('\n');
  contextCache = { source: text, block };
  return block;
};

module.exports = {
  buildRpsContextBlock,
  extractIdentity,
};
