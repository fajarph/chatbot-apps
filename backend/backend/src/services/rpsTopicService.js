'use strict';

const topicRepository = require('../repositories/topicRepository');

// ============================================================
// STEP 1: Ekstrak semua blok "N. Materi [judul]"
// Pola dari RPS Universitas Paramadina:
//   "1. Materi Teknologi saat ini"
//   "2. Materi Komunikasi Daring"
// ============================================================
const extractMateri = (text) => {
  const pattern = /^(\d{1,2})\.\s+Materi\s+(.+)$/gm;
  const results = [];
  let m;
  while ((m = pattern.exec(text)) !== null) {
    results.push({
      index: m.index,
      nomor: parseInt(m[1], 10),
      judul: m[2].trim(),
    });
  }
  return results;
};

// ============================================================
// STEP 2: Ekstrak semua "Kemampuan Akhir yang Diharapkan"
// Pola: "Kemampuan Akhir yang Diharapkan \t [teks sub_cpmk]"
// Diakhiri saat menemukan baris berikutnya (Nama Kajian, dll)
// ============================================================
const extractKemampuan = (text) => {
  const pattern = /Kemampuan Akhir yang Diharapkan\s*\t\s*(.+?)(?=\n(?:Nama Kajian|Nama Strategi|Pertemuan|$))/gs;
  const results = [];
  let m;
  while ((m = pattern.exec(text)) !== null) {
    // Bersihkan noise nomor halaman PDF: "221000001/... Page 15"
    const cleaned = m[1]
      .replace(/\s*\d+\/[^\n]+?Page\s+\d+/gi, '')
      .replace(/\s+/g, ' ')
      .trim();
    results.push({ index: m.index, teks: cleaned });
  }
  return results;
};

// ============================================================
// STEP 3: Ekstrak semua nomor pertemuan
// Pola: "Pertemuan Penggunaan Strategi (Metode) \t 1"
// Jika ada "6 dan 7", ambil angka pertama saja
// ============================================================
const extractPertemuan = (text) => {
  const pattern = /Pertemuan Penggunaan Strategi \(Metode\)\s*\t\s*(\d{1,2})/g;
  const results = [];
  let m;
  while ((m = pattern.exec(text)) !== null) {
    results.push({ index: m.index, nomor: parseInt(m[1], 10) });
  }
  return results;
};

// ============================================================
// STEP 4: Gabungkan hasil 3 ekstraksi menjadi array topik mentah.
// Untuk setiap blok Materi, cari Kemampuan & Pertemuan
// yang posisinya berada di antara blok tersebut dan blok berikutnya.
// ============================================================
const buildRawTopics = (text) => {
  const materiList    = extractMateri(text);
  const kemampuanList = extractKemampuan(text);
  const pertemuanList = extractPertemuan(text);

  console.log(`[Parser] Blok materi    ditemukan : ${materiList.length}`);
  console.log(`[Parser] Kemampuan akhir ditemukan : ${kemampuanList.length}`);
  console.log(`[Parser] Nomor pertemuan ditemukan : ${pertemuanList.length}`);

  const rawTopics = [];

  for (let i = 0; i < materiList.length; i++) {
    const materi         = materiList[i];
    const nextMateriIdx  = materiList[i + 1] ? materiList[i + 1].index : text.length;

    const kemampuan = kemampuanList.find(
      k => k.index > materi.index && k.index < nextMateriIdx
    );

    const pertemuan = pertemuanList.find(
      p => p.index > materi.index && p.index < nextMateriIdx
    );

    rawTopics.push({
      meeting_number : pertemuan ? pertemuan.nomor : materi.nomor,
      topic_title    : materi.judul,
      sub_cpmk       : kemampuan ? kemampuan.teks : null,
      cpmk           : null,
      references     : null,
    });
  }

  return rawTopics;
};

// ============================================================
// STEP 5: Validasi satu topik.
// Kembalikan { valid: true } atau { valid: false, reason: '...' }
// ============================================================
const validateTopic = (topic) => {
  if (!topic.meeting_number) {
    return { valid: false, reason: 'meeting_number kosong' };
  }
  if (!topic.topic_title || topic.topic_title.trim() === '') {
    return { valid: false, reason: 'topic_title kosong' };
  }
  if (!topic.sub_cpmk || topic.sub_cpmk.trim() === '') {
    return { valid: false, reason: 'sub_cpmk kosong' };
  }
  return { valid: true };
};

// ============================================================
// STEP 6: Filter duplikat berdasarkan meeting_number.
// Meeting yang sama hanya diambil sekali (kemunculan pertama).
// ============================================================
const deduplicateTopics = (topics) => {
  const seen = new Set();
  return topics.filter(t => {
    const key = t.meeting_number;
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
};

// ============================================================
// STEP 7: Validasi & filter semua topik.
// Topik yang tidak valid dilewati + warning ke console.
// ============================================================
const filterValidTopics = (rawTopics) => {
  const valid   = [];
  const invalid = [];

  for (const topic of rawTopics) {
    const result = validateTopic(topic);
    if (result.valid) {
      valid.push(topic);
    } else {
      invalid.push({ topic, reason: result.reason });
      console.warn(
        `[Parser Warning] Meeting ${topic.meeting_number ?? '?'} ` +
        `("${topic.topic_title ?? ''}") dilewati — ${result.reason}`
      );
    }
  }

  return { valid, invalid };
};

// ============================================================
// STEP 8: Logging detail sebelum INSERT.
// Tampilkan setiap topik yang akan disimpan.
// ============================================================
const logTopicsBeforeInsert = (topics) => {
  console.log('\n[Parser] ─────────── PREVIEW DATA SEBELUM INSERT ───────────');
  topics.forEach(t => {
    console.log(`Meeting  : ${t.meeting_number}`);
    console.log(`Topic    :`);
    console.log(`  ${t.topic_title}`);
    console.log(`Sub CPMK :`);
    console.log(`  ${t.sub_cpmk}`);
    console.log('------------------------------------');
  });
  console.log('[Parser] ────────────────────────────────────────────────────\n');
};

// ============================================================
// STEP 9: Tampilkan summary parsing.
// ============================================================
const logSummary = (totalMeeting, totalBerhasil, totalGagal, totalDisimpan) => {
  console.log('\n====================================');
  console.log('       RPS Parsing Summary          ');
  console.log('====================================');
  console.log(`Meeting ditemukan  : ${totalMeeting}`);
  console.log(`Topic berhasil     : ${totalBerhasil}`);
  console.log(`Topic gagal        : ${totalGagal}`);
  console.log(`Topic disimpan     : ${totalDisimpan}`);
  console.log('====================================\n');
};

const cleanText = (value) =>
  String(value || '')
    .replace(/\s*\d+\/[^\n]*?Page\s+\d+/gi, ' ')
    .replace(/\s+/g, ' ')
    .trim();

/** Daftar CPMK dari bagian "Capaian Pembelajaran Mata Kuliah". */
const extractCpmkList = (text) => {
  if (!text) return [];
  const end = text.search(/Kemampuan akhir tiap tahapan/i);
  const section = end > 0 ? text.slice(0, end) : text;
  const pattern = /CPMK\s*(\d)\s+([\s\S]{5,500}?)(?=CPMK\s*\d\s|$)/g;
  const results = [];
  let match;
  while ((match = pattern.exec(section)) !== null) {
    const description = cleanText(match[2]);
    if (description) {
      results.push({ code: `CPMK ${match[1]}`, text: description });
    }
  }
  return results;
};

/** Daftar Sub-CPMK dari bagian "Kemampuan akhir tiap tahapan belajar". */
const extractSubCpmkList = (text) => {
  if (!text) return [];
  const start = text.search(/Kemampuan akhir tiap tahapan/i);
  const end = text.search(/Korelasi CPMK terhadap Sub-CPMK/i);
  const section = start >= 0 ? text.slice(start, end > start ? end : undefined) : text;
  const pattern = /Sub-CPMK\s*(\d)\s+([\s\S]{5,700}?)(?=Sub-CPMK\s*\d\s|$)/g;
  const results = [];
  let match;
  while ((match = pattern.exec(section)) !== null) {
    const description = cleanText(match[2]);
    if (description) {
      results.push({ code: `Sub-CPMK ${match[1]}`, text: description });
    }
  }
  return results;
};

/**
 * Peta pertemuan → Sub-CPMK dari tabel "Mg Ke-" (baris bisa berbentuk
 * "6,7 Sub-CPMK6", "12 Sub- CPMK7", atau "14 Sub CPMK 9").
 */
const buildMeetingSubCpmkMap = (text) => {
  const map = new Map();
  const pattern = /(?:^|[\s])(\d{1,2}(?:\s*[,dan]+\s*\d{1,2})*)\s+Sub[-\s]*CPMK\s*(\d{1,2})/gi;
  let match;
  while ((match = pattern.exec(text)) !== null) {
    const meetings = (match[1].match(/\d{1,2}/g) || []).map(Number);
    const subNumber = Number(match[2]);
    meetings.forEach((meeting) => {
      if (!map.has(meeting)) map.set(meeting, subNumber);
    });
  }
  return map;
};

/**
 * Parser untuk format RPS Universitas Paramadina bergaya TIK:
 * blok "III. Rancangan Interaksi" berisi "N. Materi <judul> Kemampuan Akhir
 * yang Diharapkan <teks> Nama Kajian ... Pertemuan ... <nomor>".
 */
const parseInteraksiTopics = (text) => {
  if (!text) return [];

  const start = text.search(/III\.\s*Rancangan Interaksi/i);
  const end = text.search(/IV\.\s*Rancangan Tugas/i);
  const section = start >= 0 ? text.slice(start, end > start ? end : undefined) : text;

  const meetingSubMap = buildMeetingSubCpmkMap(text);
  const subCpmkList = extractSubCpmkList(text);
  const subDescription = new Map(
    subCpmkList.map((item) => [Number(item.code.replace(/\D/g, '')), item.text])
  );

  const pattern = /(\d{1,2})\.\s*Materi\s+([\s\S]{3,140}?)\s*Kemampuan Akhir yang Diharapkan\s+([\s\S]{10,700}?)\s*(?:Nama Kajian|Nama Strategi)/g;
  const topics = [];
  let match;

  while ((match = pattern.exec(section)) !== null) {
    const blockNumber = Number(match[1]);
    const title = cleanText(match[2]);
    const ability = cleanText(match[3]);
    const tail = section.slice(match.index + match[0].length, match.index + match[0].length + 500);
    const meetingMatch = tail.match(
      /Pertemuan Penggunaan Strategi \(Metode\)\s*(\d{1,2})(?:\s+dan\s+(\d{1,2}))?/i
    );
    const firstMeeting = meetingMatch ? Number(meetingMatch[1]) : blockNumber;
    const meetings = [firstMeeting];
    if (meetingMatch && meetingMatch[2]) {
      meetings.push(Number(meetingMatch[2]));
    }

    if (!title) continue;

    meetings.forEach((meeting) => {
      if (!meeting) return;

      const subNumber = meetingSubMap.get(meeting);
      const subText = subNumber && subDescription.get(subNumber)
        ? `Sub-CPMK ${subNumber}: ${subDescription.get(subNumber)}`
        : ability;

      topics.push({
        meeting_number: meeting,
        topic_title: title.slice(0, 200),
        sub_cpmk: subText.slice(0, 900),
        cpmk: null,
        references: ability.slice(0, 900),
      });
    });
  }

  return topics;
};

/**
 * Parser tabel mingguan "Mg Ke-" — sumber paling akurat untuk pemetaan
 * pertemuan → Sub-CPMK. Judul topik diambil dari daftar materi pembelajaran.
 */
const parseWeeklyTopics = (text) => {
  if (!text) return [];

  const start = text.search(/Mg\s*Ke-/i);
  const end = text.search(/Catatan:/i);
  if (start < 0) return [];

  const section = text.slice(start, end > start ? end : undefined);
  const rowPattern = /(?:^|[\s●])(\d{1,2}(?:\s*,\s*\d{1,2})?)\s+Sub[-\s]*CPMK\s*(\d{1,2})\s*:?/gi;
  const rows = [];
  let match;

  while ((match = rowPattern.exec(section)) !== null) {
    rows.push({
      index: match.index,
      end: match.index + match[0].length,
      meetings: (match[1].match(/\d{1,2}/g) || []).map(Number),
      sub: Number(match[2]),
    });
  }

  const methodPrefix = /^(diskusi|presentasi|prsentasi|pbl|cbl|kognitif|elearning|forum|project|problem|penugasan|estimasi)/i;
  const cleanBullet = (value) =>
    cleanText(value)
      .replace(/\b\d{1,3}\s*%/g, ' ')
      .replace(/\b\d{1,2}\s+Ujian\s+(Tengah|Akhir)\s+Semester\b/gi, ' ')
      .replace(/\bCatatan:\b.*$/i, ' ')
      .replace(/\s+\d{1,3}\s*$/g, ' ')
      .replace(/\s+/g, ' ')
      .trim();

  const topics = [];
  const seenMeetings = new Set();

  rows.forEach((row, i) => {
    const nextIndex = rows[i + 1]?.index ?? section.length;
    const segment = cleanText(section.slice(row.end, nextIndex));
    const subDescription = cleanText(segment.split(/-\s*Mahasiswa|●/i)[0]).slice(0, 300);

    const bullets = segment
      .split('●')
      .map(cleanBullet)
      .filter(
        (item) =>
          item.length >= 3
          && item.length <= 140
          && !methodPrefix.test(item)
          && !/mahasiswa/i.test(item)
          && !/^\d+%?$/.test(item)
          && !(item.length > 40 && /^[a-z]/.test(item))
      );

    const uniqueBullets = [...new Set(bullets)];
    const title = (uniqueBullets.length > 0 ? uniqueBullets.slice(0, 4).join(' · ') : subDescription)
      .slice(0, 190);

    row.meetings.forEach((meeting) => {
      if (!meeting || seenMeetings.has(meeting) || !title) return;
      seenMeetings.add(meeting);
      topics.push({
        meeting_number: meeting,
        topic_title: title,
        sub_cpmk: subDescription
          ? `Sub-CPMK ${row.sub}: ${subDescription}`
          : `Sub-CPMK ${row.sub}`,
        cpmk: null,
        references: null,
      });
    });
  });

  return topics;
};

// ============================================================
// PUBLIC API
// ============================================================

/**
 * Parse extracted_text RPS menjadi array topik.
 * Urutan percobaan:
 * 1. format lama ("N. Materi" per baris),
 * 2. tabel mingguan "Mg Ke-" (paling akurat untuk pertemuan),
 * 3. format "Rancangan Interaksi".
 *
 * @param {string} text
 * @returns {Array<{meeting_number, topic_title, sub_cpmk, cpmk, references}>}
 */
const parseTopicsFromText = (text) => {
  if (!text || typeof text !== 'string') return [];

  const raw = buildRawTopics(text);
  const deduped = deduplicateTopics(raw);
  const { valid } = filterValidTopics(deduped);
  if (valid.length > 0) return valid;

  const weekly = deduplicateTopics(parseWeeklyTopics(text));
  const weeklyFiltered = filterValidTopics(weekly);
  if (weeklyFiltered.valid.length > 0) return weeklyFiltered.valid;

  console.log('[Parser] Format tabel mingguan tidak cocok — memakai parser Rancangan Interaksi.');
  const fallback = deduplicateTopics(parseInteraksiTopics(text));
  const filtered = filterValidTopics(fallback);
  return filtered.valid;
};

/**
 * Parse teks RPS lalu simpan ke database secara idempoten:
 * 1. Hapus SELURUH isi rps_topics (agar tidak ada sisa RPS lama).
 * 2. INSERT topik hasil parsing yang sudah tervalidasi.
 *
 * @param {number} rpsDocumentId
 * @param {string} extractedText
 */
const parseAndSaveTopics = async (rpsDocumentId, extractedText) => {
  console.log(`\n[Parser] ══════════ MULAI PARSING rps_document_id=${rpsDocumentId} ══════════`);

  const valid = parseTopicsFromText(extractedText);
  const totalBerhasil = valid.length;

  // --- Preview sebelum INSERT ---
  logTopicsBeforeInsert(valid);

  // --- Summary ---
  logSummary(totalBerhasil, totalBerhasil, 0, totalBerhasil);

  if (valid.length === 0) {
    console.warn('[Parser] Tidak ada topik valid yang dapat disimpan.');
    return;
  }

  // --- Hapus SELURUH isi tabel rps_topics dulu (idempoten) ---
  // Ini memastikan tidak ada data lama dari RPS manapun yang tertinggal.
  await topicRepository.deleteAllTopics();
  console.log('[Parser] Seluruh data rps_topics lama telah dihapus.');

  // --- INSERT topik baru ---
  await topicRepository.insertTopics(rpsDocumentId, valid);
  console.log(`[Parser] ${valid.length} topik berhasil disimpan ke database.`);
  console.log(`[Parser] ══════════ SELESAI ══════════\n`);
};

module.exports = {
  parseTopicsFromText,
  parseAndSaveTopics,
  extractCpmkList,
  extractSubCpmkList,
  cleanText,
};
