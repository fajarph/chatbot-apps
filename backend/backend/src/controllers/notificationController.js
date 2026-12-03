const notificationRepository = require('../repositories/notificationRepository');

const DEFAULT_LIMIT = 50;
const MAX_LIMIT = 100;

// GET /api/notifications?limit=50
const getNotifications = async (req, res) => {
  const parsed = Number.parseInt(req.query.limit, 10);
  const limit = Number.isFinite(parsed) && parsed > 0
    ? Math.min(parsed, MAX_LIMIT)
    : DEFAULT_LIMIT;

  try {
    const [notifications, unread] = await Promise.all([
      notificationRepository.listByUser(req.user.id, limit),
      notificationRepository.countUnread(req.user.id),
    ]);

    res.json({ notifications, unread });
  } catch (err) {
    console.error('[Notification] Get error:', err.message);
    res.status(500).json({ message: 'Gagal mengambil notifikasi' });
  }
};

// PATCH /api/notifications/:id/read
const readNotification = async (req, res) => {
  const { id } = req.params;
  if (!/^\d+$/.test(id)) {
    return res.status(400).json({ message: 'ID notifikasi tidak valid' });
  }

  try {
    const updated = await notificationRepository.markRead(Number(id), req.user.id);
    if (!updated) {
      // Sudah dibaca atau bukan milik user: anggap idempoten, cek keberadaan.
      return res.json({ message: 'Notifikasi sudah dibaca', id: Number(id) });
    }
    res.json({ message: 'Notifikasi ditandai dibaca', id: Number(id) });
  } catch (err) {
    console.error('[Notification] Read error:', err.message);
    res.status(500).json({ message: 'Gagal menandai notifikasi' });
  }
};

// POST /api/notifications/read-all
const readAllNotifications = async (req, res) => {
  try {
    const updated = await notificationRepository.markAllRead(req.user.id);
    res.json({ message: 'Semua notifikasi ditandai dibaca', updated });
  } catch (err) {
    console.error('[Notification] Read all error:', err.message);
    res.status(500).json({ message: 'Gagal menandai semua notifikasi' });
  }
};

module.exports = {
  getNotifications,
  readNotification,
  readAllNotifications,
};
