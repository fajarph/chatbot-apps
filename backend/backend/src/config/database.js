const { Pool } = require('pg');
require('dotenv').config();

// Neon dan sebagian besar PostgreSQL terkelola mewajibkan SSL, jadi default tetap
// aktif. Set DB_SSL=false hanya untuk PostgreSQL lokal yang SSL-nya dimatikan.
const sslEnabled = String(process.env.DB_SSL ?? 'true').toLowerCase() !== 'false';

const pool = new Pool({
  host: process.env.DB_HOST,
  port: process.env.DB_PORT,
  database: process.env.DB_NAME,
  user: process.env.DB_USER,
  password: process.env.DB_PASSWORD,

  ssl: sslEnabled
    ? {
        rejectUnauthorized: false,
      }
    : false,
});

if (sslEnabled) {
  console.log('🔒 Koneksi database memakai SSL (set DB_SSL=false untuk PostgreSQL lokal tanpa SSL)');
}

pool.on('connect', () => {
  console.log('✅ Terhubung ke database PostgreSQL');
});

pool.on('error', (err) => {
  console.error('❌ Error koneksi database:', err.message);
});

module.exports = pool;