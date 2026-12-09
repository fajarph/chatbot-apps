'use strict';

const adminRepository = require('../repositories/adminRepository');
const topicRepository = require('../repositories/topicRepository');
const { cleanText } = require('./rpsTopicService');

// Identitas mata kuliah diambil dari halaman pengesahan RPS. Pola mengikuti
// rpsContextService.extractIdentity, tapi dipecah agar bisa diuji tanpa DB.
const NAME_PATTERN =
  /Nama\s*Mata\s*Kuliah\s*:\s*([^\n]{3,160}?)(?=\s+(?:Nomor|Kode|SKS|Semester)|\n|$)/i;
const CODE_PATTERN =
  /Nomor\s*Kode[^\n]{0,60}?:\s*([A-Za-z0-9._-]{3,40})\s*\/\s*(\d{1,3})\s*SKS/i;
const SEMESTER_PATTERN = /Semester\s*[:/]?\s*(\d{1,2})(?!\d)/i;

/**
 * Parse identitas mata kuliah dari `extracted_text` RPS menjadi bentuk yang
 * dipakai klien. Murni (tanpa DB) supaya mudah diuji.
 *
 * @param {string} text
 * @param {{ id?: number|null, meetings?: number }} [meta]
 * @returns {{ id: number|null, name: string|null, code: string|null,
 *            sks: number|null, semester: number|null, meetings: number,
 *            isAvailable: boolean }}
 */
const parseCourseIdentity = (text, { id = null, meetings = 0 } = {}) => {
  const raw = typeof text === 'string' ? text : '';

  const nameMatch = raw.match(NAME_PATTERN);
  const codeMatch = raw.match(CODE_PATTERN);
  const semesterMatch = raw.match(SEMESTER_PATTERN);

  const name = nameMatch ? cleanText(nameMatch[1]) : null;
  const code = codeMatch ? codeMatch[1].trim() : null;
  const sks = codeMatch ? Number(codeMatch[2]) : null;
  const semester = semesterMatch ? Number(semesterMatch[1]) : null;
  const meetingCount = Number.isFinite(Number(meetings)) ? Number(meetings) : 0;

  return {
    id,
    name: name || null,
    code,
    sks: Number.isFinite(sks) ? sks : null,
    semester: Number.isFinite(semester) ? semester : null,
    meetings: meetingCount,
    isAvailable: Boolean(name || code),
  };
};

/**
 * Factory dengan dependency injection supaya `listCourses` bisa diuji tanpa
 * Postgres. Default memakai repository asli.
 */
const createCourseService = (deps = {}) => {
  const getLatestRpsDocument =
    deps.getLatestRpsDocument || adminRepository.getLatestRpsDocument;
  const countTopics =
    deps.countTopics || topicRepository.countByRpsDocumentId;

  /**
   * Katalog mata kuliah aktif. Saat ini hanya satu RPS yang aktif sehingga
   * hasilnya selalu array berisi 0 atau 1 course (bukan data demo).
   *
   * @returns {Promise<Array<object>>}
   */
  const listCourses = async () => {
    const doc = await getLatestRpsDocument();
    if (!doc || !doc.extracted_text) return [];

    let meetings = 0;
    try {
      meetings = await countTopics(doc.id);
    } catch (err) {
      console.error('[courseService] Gagal menghitung topik RPS:', err.message);
    }

    const course = parseCourseIdentity(doc.extracted_text, {
      id: doc.id,
      meetings,
    });

    // Kontrak klien: `name` wajib ada (non-null). Jangan mengarang course bila
    // identitas tidak bisa dibaca sama sekali.
    if (!course.name) return [];

    return [course];
  };

  return { listCourses };
};

module.exports = {
  ...createCourseService(),
  createCourseService,
  parseCourseIdentity,
};
