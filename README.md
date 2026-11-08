# Chatbot Apps — NETBOT

Chatbot AI untuk mata kuliah Jaringan Komputer: backend Express + PostgreSQL + Gemini,
dan aplikasi Android Kotlin/Jetpack Compose.

Panduan setup lengkap (prasyarat, environment, troubleshooting, deploy) ada di
[`docs/SETUP.md`](docs/SETUP.md).

## Status

| Bagian | Status |
|---|---|
| `backend/backend` | API berjalan: auth JWT, chat, riwayat, materi, RPS, RAG multi-tahap |
| `frontend` | Auth, chat, dan riwayat memakai backend sungguhan (`Retrofit` + token terenkripsi). Materials, Search, dan Notifications masih data contoh |

Status tiket per sprint dan catatan yang belum selesai ada di
[`docs/HANDOFF.md`](docs/HANDOFF.md). Rencana integrasi, kontrak API, temuan, dan
keputusan yang masih terbuka ada di [`PRD.md`](PRD.md).

## Prasyarat

- Backend: Node.js 18+ dan PostgreSQL; satu Gemini API key untuk fitur chat.
- Database: PostgreSQL lokal **atau** Neon (cloud) — lihat [`docs/NEON-DBEAVER.md`](docs/NEON-DBEAVER.md).
- Android: JDK 21 dan Android SDK Platform 35.

## Menjalankan backend

```powershell
cd backend/backend
npm install
Copy-Item .env.example .env   # isi DB, JWT_SECRET, GEMINI_API_KEY_1
npm run migrate
npm run dev
```

Cek: `http://localhost:5000/api/health` dan `http://localhost:5000/ping`.
Tidak ada test otomatis. Detail database, environment, dan troubleshooting ada di
[`docs/SETUP.md`](docs/SETUP.md).

## Menjalankan aplikasi Android

```powershell
cd frontend
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:installDebug
```

Prasyarat: JDK 21 dan Android SDK Platform 35. Detail setup (termasuk Gradle JDK
dan `local.properties`) ada di [`docs/SETUP.md`](docs/SETUP.md); catatan khusus
aplikasi ada di [`frontend/README.md`](frontend/README.md).

## Alur kontribusi

Branch `main` dijaga: **jangan commit atau push langsung ke `main`**. Semua perubahan
lewat branch dan pull request.

```powershell
git config core.hooksPath .githooks   # sekali per clone
git switch -c sprint1/nama-tugas
# ...kerjakan perubahan...
git add -A
git commit -m "feat(scope): ringkasan"
git push -u origin HEAD               # lalu buka pull request ke main
```

Hook `pre-push` di `.githooks/` menolak push ke `main`. Ini dipakai karena repo
private pada GitHub Free tidak menyediakan branch protection/ruleset; kalau nanti
repo di-upgrade ke Pro atau dibuat public, aktifkan juga proteksi di sisi GitHub.

## Struktur

```
backend/backend/   # Express API + migrasi + service RAG
frontend/          # Android app (Compose)
docs/SETUP.md      # setup development, environment, troubleshooting, deploy
docs/NEON-DBEAVER.md  # database Neon (cloud) dan klien DBeaver
docs/USER-DIAGRAM.md  # aktor, use case diagram, user journey
PRD.md             # analisis kondisi, kontrak API, rencana kerja
```

## Catatan

- Jangan commit `.env`, `local.properties`, `node_modules`, `build`, atau `uploads/`.
  Semua sudah di-ignore.
- File di `backend/backend/uploads/` adalah sisa lama; kode memakai `multer`
  memoryStorage dan tidak menulis file ke disk.
- Admin tidak bisa dibuat lewat API; role harus diubah manual di database.
