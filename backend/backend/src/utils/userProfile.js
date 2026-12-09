'use strict';

// Helper murni (tanpa DB) untuk profil user: dipakai authController dan diuji
// langsung lewat `node --test`.

const MAX_FOCUS_COURSE_LENGTH = 160;

/**
 * Bangun URL avatar dari baris user. `avatar_updated_at` dipakai sebagai
 * cache-buster supaya gambar baru tidak tertahan cache klien.
 *
 * @param {{ id?: number, avatar_updated_at?: Date|string|null }} user
 * @returns {string|null}
 */
const buildAvatarUrl = (user) => {
  const id = user?.id;
  const updatedAt = user?.avatar_updated_at;
  if (!id || !updatedAt) return null;

  const version = new Date(updatedAt).getTime();
  if (!Number.isFinite(version)) return null;

  return `/api/auth/avatar/${id}?v=${version}`;
};

/**
 * Bentuk user yang dikirim ke klien (kontrak stabil camelCase).
 * @param {object} row baris users dari Postgres
 */
const serializeUser = (row) => ({
  id: row.id,
  name: row.name,
  email: row.email,
  role: row.role,
  created_at: row.created_at,
  focusCourse: row.focus_course ?? null,
  focusRpsDocumentId: row.focus_rps_document_id ?? null,
  avatarUrl: buildAvatarUrl(row),
});

/**
 * Validasi + normalisasi `focusCourse` dari body PATCH.
 * @param {unknown} raw
 * @returns {{ ok: true, value: string|null } | { ok: false, message: string }}
 */
const normalizeFocusCourse = (raw) => {
  if (raw === null || raw === undefined) return { ok: true, value: null };
  if (typeof raw !== 'string') {
    return { ok: false, message: 'Mata kuliah fokus harus berupa teks' };
  }

  const trimmed = raw.trim();
  if (!trimmed) return { ok: true, value: null };
  if (trimmed.length > MAX_FOCUS_COURSE_LENGTH) {
    return {
      ok: false,
      message: `Mata kuliah fokus maksimal ${MAX_FOCUS_COURSE_LENGTH} karakter`,
    };
  }

  return { ok: true, value: trimmed };
};

/**
 * Validasi `focusRpsDocumentId`: angka bulat positif atau null.
 * @param {unknown} raw
 * @returns {{ ok: true, value: number|null } | { ok: false, message: string }}
 */
const normalizeFocusRpsDocumentId = (raw) => {
  if (raw === null || raw === undefined) return { ok: true, value: null };

  let value = raw;
  if (typeof raw === 'string') {
    const trimmed = raw.trim();
    if (!trimmed) return { ok: true, value: null };
    value = Number(trimmed);
  }

  if (typeof value !== 'number' || !Number.isInteger(value) || value <= 0) {
    return { ok: false, message: 'ID RPS fokus tidak valid' };
  }

  return { ok: true, value };
};

/**
 * Deteksi tipe gambar dari magic bytes (jangan percaya mimetype klien).
 * Hanya JPG/PNG/WEBP yang diterima untuk avatar.
 *
 * @param {Buffer} buffer
 * @returns {'image/jpeg'|'image/png'|'image/webp'|null}
 */
const detectAvatarMime = (buffer) => {
  if (!Buffer.isBuffer(buffer) || buffer.length < 12) return null;

  if (buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    return 'image/jpeg';
  }
  if (
    buffer[0] === 0x89 &&
    buffer[1] === 0x50 &&
    buffer[2] === 0x4e &&
    buffer[3] === 0x47
  ) {
    return 'image/png';
  }
  if (
    buffer.slice(0, 4).toString('ascii') === 'RIFF' &&
    buffer.slice(8, 12).toString('ascii') === 'WEBP'
  ) {
    return 'image/webp';
  }

  return null;
};

module.exports = {
  MAX_FOCUS_COURSE_LENGTH,
  buildAvatarUrl,
  serializeUser,
  normalizeFocusCourse,
  normalizeFocusRpsDocumentId,
  detectAvatarMime,
};
