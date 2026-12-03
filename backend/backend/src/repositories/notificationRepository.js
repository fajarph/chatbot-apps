const pool = require('../config/database');

const mapRow = (row) => ({
  id: row.id,
  type: row.type,
  title: row.title,
  body: row.body,
  data: row.data,
  is_read: row.is_read,
  created_at: row.created_at,
});

const createNotification = async ({ userId, type = 'general', title, body = null, data = null }) => {
  const result = await pool.query(
    `INSERT INTO notifications (user_id, type, title, body, data)
     VALUES ($1, $2, $3, $4, $5)
     RETURNING *`,
    [userId, type, title, body, data ? JSON.stringify(data) : null]
  );
  return mapRow(result.rows[0]);
};

/** Kirim notifikasi yang sama ke semua user (mis. RPS baru). */
const createNotificationForAllUsers = async ({ type = 'general', title, body = null, data = null }) => {
  const result = await pool.query(
    `INSERT INTO notifications (user_id, type, title, body, data)
     SELECT id, $1, $2, $3, $4 FROM users
     RETURNING id`,
    [type, title, body, data ? JSON.stringify(data) : null]
  );
  return result.rowCount;
};

const listByUser = async (userId, limit = 50) => {
  const result = await pool.query(
    `SELECT id, type, title, body, data, is_read, created_at
     FROM notifications
     WHERE user_id = $1
     ORDER BY created_at DESC, id DESC
     LIMIT $2`,
    [userId, limit]
  );
  return result.rows.map(mapRow);
};

const countUnread = async (userId) => {
  const result = await pool.query(
    'SELECT COUNT(*)::int AS total FROM notifications WHERE user_id = $1 AND is_read = FALSE',
    [userId]
  );
  return result.rows[0]?.total ?? 0;
};

const markRead = async (id, userId) => {
  const result = await pool.query(
    `UPDATE notifications SET is_read = TRUE
     WHERE id = $1 AND user_id = $2 AND is_read = FALSE
     RETURNING id`,
    [id, userId]
  );
  return result.rows[0] || null;
};

const markAllRead = async (userId) => {
  const result = await pool.query(
    `UPDATE notifications SET is_read = TRUE
     WHERE user_id = $1 AND is_read = FALSE
     RETURNING id`,
    [userId]
  );
  return result.rowCount;
};

module.exports = {
  createNotification,
  createNotificationForAllUsers,
  listByUser,
  countUnread,
  markRead,
  markAllRead,
};
