require('dotenv').config();
const express = require('express');
const cors = require('cors');
const { logAiStartup, validateAiConfig } = require('./services/ai');
const { corsOptions } = require('./config/cors');

const authRoutes = require('./routes/auth');
const chatRoutes = require('./routes/chat');
const materialRoutes = require('./routes/material');
const systemRoutes = require('./routes/system');
const adminRoutes = require('./routes/admin');
const topicRoutes = require('./routes/topics');
const courseRoutes = require('./routes/courses');
const notificationRoutes = require('./routes/notifications');
const { sendMessage, streamMessage } = require('./controllers/chatController');
const authMiddleware = require('./middleware/auth');

const app = express();
const PORT = process.env.PORT || 5000;
const HOST = process.env.HOST || '0.0.0.0';

// Validasi environment saat module load, bukan saat request pertama dan bukan di
// callback app.listen (callback itu dilewati ketika VERCEL=1).
// Script migrasi/seed tidak terpengaruh karena meng-import modul config langsung.
const validateStartupEnv = () => {
  const errors = [];

  if (!process.env.JWT_SECRET || !process.env.JWT_SECRET.trim()) {
    errors.push('JWT_SECRET wajib diisi di .env (lihat .env.example)');
  }

  try {
    validateAiConfig();
  } catch (err) {
    errors.push(err.message);
  }

  if (errors.length > 0) {
    errors.forEach((message) => console.error(`❌ ${message}`));
    console.error('❌ Server tidak dijalankan karena konfigurasi environment belum lengkap.');
    process.exit(1);
  }
};

validateStartupEnv();

// Middleware
app.use(cors(corsOptions));
app.options("*", cors(corsOptions));
app.use(express.json());

app.get("/ping", (req, res) => {
  res.json({
    ok: true,
    from: "express",
    time: new Date().toISOString()
  });
});

// Routes
app.use('/api/auth', authRoutes);
app.use('/api/chats', chatRoutes);
app.use('/api/materials', materialRoutes);
app.use('/api/system', systemRoutes);
app.use('/api/admin', adminRoutes);
app.use('/api/topics', topicRoutes);
app.use('/api/courses', courseRoutes);
app.use('/api/notifications', notificationRoutes);
app.post('/api/chat', authMiddleware, sendMessage);  // Send message endpoint
app.post('/api/chat/stream', authMiddleware, streamMessage);  // SSE streaming

// Health check
app.get('/api/health', (req, res) => {
  res.json({
    status: 'OK',
    message: 'Chatbot Jaringan Komputer API berjalan',
    uptime: process.uptime(),
    timestamp: new Date().toISOString(),
  });
});

// Alias singkat untuk cek Ngrok / uptime monitor
app.get('/health', (req, res) => {
  res.redirect('/api/health');
});

// 404 handler
app.use((req, res) => {
  res.status(404).json({ message: 'Endpoint tidak ditemukan' });
});

// Error handler
app.use((err, req, res, next) => {
  console.error(err.stack);
  res.status(500).json({ message: 'Terjadi kesalahan server' });
});

// Jalankan HTTP server hanya di luar Vercel (development lokal, VPS, dsb.)
// Vercel menginject env var VERCEL=1 secara otomatis di semua deployment-nya.
if (process.env.VERCEL !== '1') {
  app.listen(PORT, HOST, () => {
    console.log(`🚀 Server berjalan di http://${HOST}:${PORT}`);
    console.log(`🏥 Health check: http://${HOST}:${PORT}/api/health`);
    console.log(`🌐 CORS: localhost:3000/5173 + *.vercel.app + FRONTEND_URL`);
    logAiStartup();
  }).on('error', (err) => {
    console.error(`❌ Gagal bind server ke ${HOST}:${PORT}:`, err.message);
    process.exit(1);
  });
}

// Export app sebagai serverless function handler untuk Vercel
module.exports = app;
