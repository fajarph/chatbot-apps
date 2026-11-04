# Chatbot Apps — NETBOT

Chatbot AI untuk mata kuliah Jaringan Komputer: backend Express + PostgreSQL + Gemini,
dan aplikasi Android Kotlin/Jetpack Compose.

## Status

| Bagian | Status |
|---|---|
| `backend/backend` | API berjalan: auth JWT, chat, riwayat, materi, RPS, RAG multi-tahap |
| `frontend` | UI lengkap, tetapi **masih 100% mock** — belum ada HTTP client, izin `INTERNET`, atau penyimpanan token |

Rencana integrasi, kontrak API, temuan, dan keputusan yang masih terbuka ada di
[`PRD.md`](PRD.md).

## Menjalankan backend

```powershell
cd backend/backend
npm install
Copy-Item .env.example .env   # isi DB, JWT_SECRET, GEMINI_API_KEY_1
npm run migrate
npm run dev
```

Cek: `http://localhost:5000/api/health` dan `http://localhost:5000/ping`.
Tidak ada test otomatis.

## Menjalankan aplikasi Android

```powershell
cd frontend
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:installDebug
```

Prasyarat: JDK 21. Di mesin lain, hapus baris `org.gradle.java.home` di
`frontend/gradle.properties` bila path JDK-nya berbeda. Detail ada di
[`frontend/README.md`](frontend/README.md).

## Struktur

```
backend/backend/   # Express API + migrasi + service RAG
frontend/          # Android app (Compose)
PRD.md             # analisis kondisi, kontrak API, rencana kerja
```

## Catatan

- Jangan commit `.env`, `local.properties`, `node_modules`, `build`, atau `uploads/`.
  Semua sudah di-ignore.
- File di `backend/backend/uploads/` adalah sisa lama; kode memakai `multer`
  memoryStorage dan tidak menulis file ke disk.
- Admin tidak bisa dibuat lewat API; role harus diubah manual di database.
