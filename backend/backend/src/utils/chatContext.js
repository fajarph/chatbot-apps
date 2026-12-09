'use strict';

// Konteks internal yang ditempel ke pertanyaan AI. Dipisah dari chatController
// agar bisa diuji tanpa memuat provider AI / koneksi database.

const MAX_FOCUS_COURSE_LENGTH = 160;

/**
 * Normalisasi `focusCourse` dari body chat. Nilai kosong / bukan string → null
 * sehingga perilaku lama (tanpa fokus) tidak berubah.
 * @param {unknown} value
 * @returns {string|null}
 */
const normalizeFocusCourse = (value) => {
  if (typeof value !== 'string') return null;
  const trimmed = value.trim();
  if (!trimmed) return null;
  return trimmed.length > MAX_FOCUS_COURSE_LENGTH
    ? trimmed.slice(0, MAX_FOCUS_COURSE_LENGTH)
    : trimmed;
};

/**
 * Bangun isi blok `[CONTEXT INTERNAL RPS]` dari detail topik + mata kuliah
 * fokus. Mengembalikan null bila tidak ada yang perlu ditambahkan.
 *
 * @param {{ topic?: object|null, focusCourse?: string|null }} [params]
 * @returns {string|null}
 */
const buildInternalContext = ({ topic = null, focusCourse = null } = {}) => {
  const parts = [];

  if (topic) {
    if (topic.title) parts.push(`Topik: ${topic.title}`);
    if (topic.meeting_number) parts.push(`Pertemuan ${topic.meeting_number}`);

    const targetText = [];
    if (topic.cpmk) targetText.push(topic.cpmk);
    if (topic.sub_cpmk) targetText.push(topic.sub_cpmk);
    if (targetText.length > 0) {
      parts.push('Target Pembelajaran\n' + targetText.join('\n'));
    }
  }

  const focus = normalizeFocusCourse(focusCourse);
  if (focus) {
    const focusLine = `Mata kuliah fokus pengguna: ${focus}`;
    if (parts.length > 0) {
      parts[parts.length - 1] = `${parts[parts.length - 1]}\n${focusLine}`;
    } else {
      parts.push(focusLine);
    }
  }

  if (parts.length === 0) return null;
  return parts.join('\n\n');
};

module.exports = {
  MAX_FOCUS_COURSE_LENGTH,
  normalizeFocusCourse,
  buildInternalContext,
};
