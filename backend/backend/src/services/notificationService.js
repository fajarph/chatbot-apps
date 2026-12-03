const notificationRepository = require('../repositories/notificationRepository');

/**
 * Notifikasi bersifat "best effort": kegagalan membuat notifikasi tidak boleh
 * menggagalkan alur utama (register, upload materi, upload RPS).
 */
const runSafe = async (label, fn) => {
  try {
    return await fn();
  } catch (err) {
    console.error(`[Notification] Gagal membuat notifikasi ${label}:`, err.message);
    return null;
  }
};

const notifyWelcome = (userId, name) =>
  runSafe('welcome', () => notificationRepository.createNotification({
    userId,
    type: 'welcome',
    title: 'Selamat datang di SiRPS',
    body: `Halo ${name || 'mahasiswa'}! SiRPS siap membantu kamu mencapai capaian pembelajaran dari RPS. Mulai dengan memilih topik atau bertanya langsung.`,
  }));

const notifyMaterialReady = (userId, materialTitle) =>
  runSafe('material', () => notificationRepository.createNotification({
    userId,
    type: 'material',
    title: 'Materi siap dipakai',
    body: `Materi "${materialTitle}" berhasil diproses dan bisa dipakai sebagai sumber jawaban di sesi ini.`,
  }));

const notifyNewRps = (originalName) =>
  runSafe('rps', () => notificationRepository.createNotificationForAllUsers({
    type: 'rps',
    title: 'RPS baru tersedia',
    body: `RPS "${originalName || 'baru'}" sudah menggantikan acuan sebelumnya. Jawaban SiRPS kini mengikuti RPS tersebut.`,
  }));

module.exports = {
  notifyWelcome,
  notifyMaterialReady,
  notifyNewRps,
};
