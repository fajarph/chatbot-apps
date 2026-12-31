# Chatbot Apps — SiRPS

Chatbot AI untuk mata kuliah Jaringan Komputer: backend Express + PostgreSQL dengan
penyedia AI Gemini atau DeepSeek (dipilih lewat `AI_PROVIDER`), dan aplikasi Android
Kotlin/Jetpack Compose.

Panduan setup lengkap (prasyarat, environment, troubleshooting, deploy) ada di
[`docs/SETUP.md`](docs/SETUP.md). Untuk deploy backend ke Render (free tier) lewat
Blueprint `render.yaml`, lihat [`docs/DEPLOY-RENDER.md`](docs/DEPLOY-RENDER.md).

## Status

| Bagian | Status |
|---|---|
| `backend/backend` | API berjalan: auth JWT, chat (Gemini/DeepSeek), riwayat, materi, RPS, RAG multi-tahap. Fokus belajar (`GET /api/courses`, `PATCH /api/auth/me`), foto profil (`/api/auth/me/avatar`), dan ekstraksi gambar materi (PDF/PPTX/DOCX → `material_images` → ikut di balasan chat) |
| `frontend` | Auth, chat streaming (lampiran file/gambar, gambar materi ditampilkan di balasan), riwayat, pencarian, materi RPS + detail, profil + foto profil, layar Fokus belajar, pengaturan, dan notifikasi memakai backend sungguhan (`Retrofit` + token terenkripsi) |

Status tiket per sprint dan catatan yang belum selesai ada di
[`docs/HANDOFF.md`](docs/HANDOFF.md). Rencana integrasi, kontrak API, temuan, dan
keputusan yang masih terbuka ada di [`PRD.md`](PRD.md).

## Konfigurasi Ngrok Tetap (jalankan backend + HP fisik)

Domain ngrok tetap untuk proyek ini:

```
https://direction-stylishly-jubilant.ngrok-free.dev
```

**Penting:** backend berjalan di port **5001** (`PORT=5001` di `.env`), jadi tunnel
harus diarahkan ke **5001**, bukan 80:

```powershell
ngrok http 5001 --url https://direction-stylishly-jubilant.ngrok-free.dev
```

Kalau ingin persis `ngrok http 80`, ubah `.env` backend menjadi `PORT=80`
(membutuhkan hak admin di Windows karena port < 1024).

Jalankan semuanya dengan satu perintah:

```powershell
.\scripts\run-dev.ps1
```

Script ini menyalakan backend (kalau belum jalan), membuka ngrok ke domain tetap di
atas, lalu build + install APK debug ke HP dengan `API_BASE_URL` mengarah ke domain
tersebut. Cek status tunnel kapan saja:

```powershell
Invoke-RestMethod http://127.0.0.1:4040/api/tunnels | Select-Object -ExpandProperty tunnels
```

Android:

### Auto-reconnect setelah backend/ngrok restart

Aplikasi tidak perlu force-close atau login ulang saat server kembali menyala:

- Setiap kembali ke foreground, aplikasi mengecek `GET /api/health`. Bila server
  pulih, banner error dibersihkan dan balasan terakhir yang gagal (offline /
  `502` / `503` / `504`) dikirim ulang otomatis.
- Tombol **Coba lagi** pada banner riwayat memakai alur yang sama.
- Sesi login hanya dihapus pada `401` asli dari backend — bukan saat `502`/`503`,
  `IOException`, atau halaman interstitial ngrok.
- `OkHttpClient` memakai `retryOnConnectionFailure(true)` dan `ConnectionPool`
  idle 30 detik agar soket lama yang putus saat tunnel mati tidak dipakai ulang.
- Semua request mengirim header `ngrok-skip-browser-warning: true`.

Catatan: cek koneksi baru dijalankan saat layar Chat aktif (destination utama),
jadi pastikan sudah berada di Chat setelah server dinyalakan ulang.



## Prasyarat

- Backend: Node.js 22–24 (`engines` di `backend/backend/package.json`) dan PostgreSQL; API key untuk provider AI aktif — Gemini
  (`GEMINI_API_KEY_1`, default) atau DeepSeek (`DEEPSEEK_API_KEY`).
- Database: PostgreSQL lokal **atau** Neon (cloud) — lihat [`docs/NEON-DBEAVER.md`](docs/NEON-DBEAVER.md).
- Android: JDK 21 dan Android SDK Platform 35.

## Menjalankan backend

```powershell
cd backend/backend
npm install
Copy-Item .env.example .env   # isi DB, JWT_SECRET, lalu key provider AI
npm run migrate
npm run dev
```

Cek: `http://localhost:5000/api/health` dan `http://localhost:5000/ping`.
Test backend: `npm test` (node:test, tanpa network/DB). Test Android:
`.\gradlew.bat :app:testDebugUnitTest`. Detail database, environment, dan
troubleshooting ada di [`docs/SETUP.md`](docs/SETUP.md).

### Memilih provider AI

Default-nya Gemini. Provider dipilih lewat env `AI_PROVIDER` dan hanya provider yang
aktif yang divalidasi saat startup, jadi key provider lain tidak wajib diisi.

```dotenv
AI_PROVIDER=gemini            # gemini (default) atau deepseek
```

Untuk DeepSeek (API OpenAI-compatible, satu key tanpa rotasi):

```dotenv
AI_PROVIDER=deepseek
DEEPSEEK_API_KEY=...          # ambil dari platform.deepseek.com
# Opsional:
DEEPSEEK_BASE_URL=https://api.deepseek.com
DEEPSEEK_MODEL=deepseek-flash # alternatif: deepseek-v4-pro
DEEPSEEK_MAX_OUTPUT_TOKENS=1024
DEEPSEEK_TIMEOUT_MS=60000
DEEPSEEK_THINKING=disabled    # enabled | disabled (default disabled)
```

- Gemini tetap mendukung rotasi multi-key lewat `GEMINI_API_KEY_1..n`.
- DeepSeek hanya memakai satu `DEEPSEEK_API_KEY` dan memanggil
  `POST https://api.deepseek.com/chat/completions` (auth Bearer).
- Jika variabel `AI_PROVIDER`/`DEEPSEEK_*` belum ada di `.env.example`, tambahkan
  manual ke `.env`.
- `DEEPSEEK_THINKING` default `disabled` karena API DeepSeek menyalakan thinking mode
  secara default; mematikannya menjaga respons tetap cepat dan `max_tokens` 1024 tidak
  habis untuk reasoning.
- Langganan aplikasi chat DeepSeek **bukan** akses API. Key API didapat dari
  [platform.deepseek.com](https://platform.deepseek.com).
- Setelah mengubah `AI_PROVIDER`, restart backend.
- Status provider aktif: `GET /api/system/ai-status` (Bearer token) →
  `{ provider, model, totalKeys, available, unavailable, currentKey }`.

## RPS sebagai acuan chatbot

SiRPS **tidak** meminta mahasiswa mengunggah RPS. RPS dikelola di tingkat sistem/admin,
dan setiap jawaban AI dibatasi pada isi RPS tersebut:

- Ringkasan CPMK, Sub-CPMK, dan rencana pertemuan + isi RPS lengkap disuntikkan ke
  prompt **setiap** panggilan (Gemini maupun DeepSeek) lewat
  `src/services/rpsContextService.js`.
- Pertanyaan di luar cakupan RPS ditolak dengan sopan dan diarahkan ke topik RPS
  terdekat — bukan dijawab sebagai chatbot umum.
- Setiap penjelasan dikaitkan dengan Sub-CPMK/CPMK yang didukung.

Memasukkan RPS yang sudah ada di repo (file PDF di `backend/backend/uploads/rps/`):

```powershell
cd backend/backend
node scripts/ingest-rps.js                    # file PDF terbaru di uploads/rps
node scripts/ingest-rps.js path\ke\rps.pdf    # file tertentu
```

Skrip mengekstrak teks, menyimpannya sebagai RPS terbaru, lalu mem-parsing topik
(tabel mingguan + CPMK/Sub-CPMK) ke `rps_topics`. RPS terbaru selalu menjadi acuan.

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
                   #   src/services/ai/ = facade & registry provider AI (Gemini/DeepSeek)
frontend/          # Android app (Compose)
docs/SETUP.md      # setup development, environment, troubleshooting, deploy
docs/DEPLOY-RENDER.md # deploy backend ke Render (free tier)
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
