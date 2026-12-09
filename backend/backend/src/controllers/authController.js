const bcrypt = require('bcryptjs');
const jwt = require('jsonwebtoken');
const pool = require('../config/database');
const USER_ROLE = require('../constants/roles');
const notificationService = require('../services/notificationService');
const {
  buildAvatarUrl,
  serializeUser,
  normalizeFocusCourse,
  normalizeFocusRpsDocumentId,
  detectAvatarMime,
} = require('../utils/userProfile');

const AVATAR_MAX_BYTES = 2 * 1024 * 1024; // 2MB (lebih ketat dari limit multer 10MB)

const generateToken = (user) => {
  return jwt.sign(
    { id: user.id, email: user.email, name: user.name, role: user.role },
    process.env.JWT_SECRET,
    { expiresIn: '7d' }
  );
};

// POST /api/auth/register
const register = async (req, res) => {
  const { name, email, password } = req.body;

  if (!name || !email || !password) {
    return res.status(400).json({ message: 'Semua field wajib diisi' });
  }

  if (password.length < 6) {
    return res.status(400).json({ message: 'Password minimal 6 karakter' });
  }

  try {
    const existing = await pool.query('SELECT id FROM users WHERE email = $1', [email]);
    if (existing.rows.length > 0) {
      return res.status(409).json({ message: 'Email sudah terdaftar' });
    }

    const hashedPassword = await bcrypt.hash(password, 10);
    const result = await pool.query(
      'INSERT INTO users (name, email, password, role) VALUES ($1, $2, $3, $4) RETURNING id, name, email, role',
      [name, email, hashedPassword, USER_ROLE.STUDENT]
    );

    const user = result.rows[0];
    const token = generateToken(user);

    await notificationService.notifyWelcome(user.id, user.name);

    res.status(201).json({
      message: 'Registrasi berhasil',
      token,
      user: { id: user.id, name: user.name, email: user.email, role: user.role },
    });
  } catch (err) {
    console.error('Register error:', err.message);
    res.status(500).json({ message: 'Terjadi kesalahan server' });
  }
};

// POST /api/auth/login
const login = async (req, res) => {
  const { email, password } = req.body;

  if (!email || !password) {
    return res.status(400).json({ message: 'Email dan password wajib diisi' });
  }

  try {
    const result = await pool.query(
      'SELECT id, name, email, password, role FROM users WHERE email = $1',
      [email]
    );
    if (result.rows.length === 0) {
      return res.status(401).json({ message: 'Email atau password salah' });
    }

    const user = result.rows[0];
    const isMatch = await bcrypt.compare(password, user.password);
    if (!isMatch) {
      return res.status(401).json({ message: 'Email atau password salah' });
    }

    const token = generateToken(user);

    res.json({
      message: 'Login berhasil',
      token,
      user: { id: user.id, name: user.name, email: user.email, role: user.role },
    });
  } catch (err) {
    console.error('Login error:', err.message);
    res.status(500).json({ message: 'Terjadi kesalahan server' });
  }
};

// GET /api/auth/me
const getMe = async (req, res) => {
  try {
    const result = await pool.query(
      `SELECT id, name, email, role, created_at,
              focus_course, focus_rps_document_id, avatar_updated_at
       FROM users WHERE id = $1`,
      [req.user.id]
    );
    if (result.rows.length === 0) {
      return res.status(404).json({ message: 'User tidak ditemukan' });
    }
    res.json({ user: serializeUser(result.rows[0]) });
  } catch (err) {
    console.error('Get profile error:', err.message);
    res.status(500).json({ message: 'Terjadi kesalahan server' });
  }
};

// PATCH /api/auth/me — perbarui nama/email dan/atau fokus belajar (parsial)
const updateMe = async (req, res) => {
  const body = req.body || {};
  const has = (key) => Object.prototype.hasOwnProperty.call(body, key);

  const hasName = has('name');
  const hasEmail = has('email');
  const hasFocusCourse = has('focusCourse');
  const hasFocusRps = has('focusRpsDocumentId');

  // Pertahankan perilaku lama: request tanpa field yang dikenal ditolak dengan
  // pesan nama. Request fokus-saja tetap boleh.
  if (!hasName && !hasEmail && !hasFocusCourse && !hasFocusRps) {
    return res.status(400).json({ message: 'Nama wajib diisi (maksimal 100 karakter)' });
  }

  let name = null;
  if (hasName) {
    name = typeof body.name === 'string' ? body.name.trim() : '';
    if (!name || name.length > 100) {
      return res.status(400).json({ message: 'Nama wajib diisi (maksimal 100 karakter)' });
    }
  }

  let email = null;
  if (hasEmail) {
    email = typeof body.email === 'string' ? body.email.trim().toLowerCase() : '';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || email.length > 160) {
      return res.status(400).json({ message: 'Format email tidak valid' });
    }
  }

  let focusCourse = null;
  if (hasFocusCourse) {
    const parsed = normalizeFocusCourse(body.focusCourse);
    if (!parsed.ok) {
      return res.status(400).json({ message: parsed.message });
    }
    focusCourse = parsed.value;
  }

  let focusRpsDocumentId = null;
  if (hasFocusRps) {
    const parsed = normalizeFocusRpsDocumentId(body.focusRpsDocumentId);
    if (!parsed.ok) {
      return res.status(400).json({ message: parsed.message });
    }
    focusRpsDocumentId = parsed.value;
  }

  try {
    if (hasEmail) {
      const existing = await pool.query(
        'SELECT id FROM users WHERE email = $1 AND id <> $2',
        [email, req.user.id]
      );
      if (existing.rows.length > 0) {
        return res.status(409).json({ message: 'Email sudah digunakan akun lain' });
      }
    }

    if (hasFocusRps && focusRpsDocumentId !== null) {
      const rps = await pool.query('SELECT id FROM rps_documents WHERE id = $1', [
        focusRpsDocumentId,
      ]);
      if (rps.rows.length === 0) {
        return res.status(400).json({ message: 'RPS yang dipilih tidak ditemukan' });
      }
    }

    const result = await pool.query(
      `UPDATE users SET
         name = COALESCE($1, name),
         email = COALESCE($2, email),
         focus_course = CASE WHEN $3::boolean THEN $4::varchar ELSE focus_course END,
         focus_rps_document_id = CASE WHEN $5::boolean THEN $6::integer ELSE focus_rps_document_id END,
         updated_at = NOW()
       WHERE id = $7
       RETURNING id, name, email, role, created_at,
                 focus_course, focus_rps_document_id, avatar_updated_at`,
      [name, email, hasFocusCourse, focusCourse, hasFocusRps, focusRpsDocumentId, req.user.id]
    );

    if (result.rows.length === 0) {
      return res.status(404).json({ message: 'User tidak ditemukan' });
    }

    res.json({ message: 'Profil berhasil diperbarui', user: serializeUser(result.rows[0]) });
  } catch (err) {
    if (err.code === '23505') {
      return res.status(409).json({ message: 'Email sudah digunakan akun lain' });
    }
    console.error('Update profile error:', err.message);
    res.status(500).json({ message: 'Terjadi kesalahan server' });
  }
};

// POST /api/auth/me/avatar — simpan foto profil di database (bytea)
const uploadAvatar = async (req, res) => {
  if (!req.file) {
    return res.status(400).json({ message: 'Pilih foto terlebih dahulu.' });
  }

  if (req.file.size > AVATAR_MAX_BYTES) {
    return res.status(400).json({ message: 'Ukuran foto maksimal 2MB.' });
  }

  const mime = detectAvatarMime(req.file.buffer);
  if (!mime) {
    return res.status(400).json({ message: 'Format foto harus JPG, PNG, atau WEBP.' });
  }

  try {
    const result = await pool.query(
      `UPDATE users
       SET avatar_data = $1, avatar_mime = $2, avatar_updated_at = NOW(), updated_at = NOW()
       WHERE id = $3
       RETURNING id, avatar_updated_at`,
      [req.file.buffer, mime, req.user.id]
    );

    if (result.rows.length === 0) {
      return res.status(404).json({ message: 'User tidak ditemukan' });
    }

    res.json({ avatarUrl: buildAvatarUrl(result.rows[0]) });
  } catch (err) {
    console.error('Upload avatar error:', err.message);
    res.status(500).json({ message: 'Terjadi kesalahan server' });
  }
};

// DELETE /api/auth/me/avatar — hapus foto profil
const deleteAvatar = async (req, res) => {
  try {
    const result = await pool.query(
      `UPDATE users
       SET avatar_data = NULL, avatar_mime = NULL, avatar_updated_at = NULL, updated_at = NOW()
       WHERE id = $1
       RETURNING id`,
      [req.user.id]
    );

    if (result.rows.length === 0) {
      return res.status(404).json({ message: 'User tidak ditemukan' });
    }

    res.status(204).end();
  } catch (err) {
    console.error('Delete avatar error:', err.message);
    res.status(500).json({ message: 'Terjadi kesalahan server' });
  }
};

// GET /api/auth/avatar/:userId — stream bytea avatar (butuh auth)
const getAvatar = async (req, res) => {
  const { userId } = req.params;

  if (!/^\d+$/.test(userId)) {
    return res.status(400).json({ message: 'ID user tidak valid' });
  }

  try {
    const result = await pool.query(
      'SELECT avatar_data, avatar_mime FROM users WHERE id = $1',
      [userId]
    );
    const row = result.rows[0];

    if (!row || !row.avatar_data) {
      return res.status(404).json({ message: 'Avatar tidak ditemukan' });
    }

    res.set('Content-Type', row.avatar_mime || 'application/octet-stream');
    res.set('Cache-Control', 'public, max-age=86400');
    res.send(row.avatar_data);
  } catch (err) {
    console.error('Get avatar error:', err.message);
    res.status(500).json({ message: 'Terjadi kesalahan server' });
  }
};

module.exports = {
  register,
  login,
  getMe,
  updateMe,
  uploadAvatar,
  deleteAvatar,
  getAvatar,
};
