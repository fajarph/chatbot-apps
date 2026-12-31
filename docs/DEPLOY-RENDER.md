# Deploy Backend ke Render (Free Tier)

Panduan singkat men-deploy backend Express (`backend/backend`) ke **Render Web Service** free tier memakai Blueprint `render.yaml` di root repo. Database tetap memakai **Neon PostgreSQL** (tidak ada database Render yang dibuat).

> File `vercel.json` dan `api/index.js` **tidak perlu dihapus**. Konfigurasi Render memakai `npm start` → `node src/index.js`, bukan handler Vercel.
>
> **Status:** prosedur ini belum dijalankan end-to-end ke akun Render sungguhan. Perlakuan Render di bawah mengacu pada dokumentasi Render dan kode repo; selalu cek hasilnya di dashboard setelah deploy.

---

## 1. Ringkasan `render.yaml`

| Field | Nilai |
|---|---|
| `type` / `runtime` | `web` / `node` |
| `name` | `chatbot-jaringan-api` (ganti di `render.yaml` **sebelum** Apply jika nama/subdomain sudah terpakai; mengubahnya setelah service ada tidak me-rename service) |
| `region` | `singapore` |
| `plan` | `free` |
| `rootDir` | `backend/backend` |
| `buildCommand` | `npm ci` |
| `startCommand` | `npm start` |
| `healthCheckPath` | `/api/health` |
| `autoDeployTrigger` | `commit` (deploy otomatis tiap push ke branch yang terhubung ke service di Render) |

- `PORT` **tidak** di-hardcode; Render menyetel `PORT` sendiri dan `src/index.js` membacanya.
- Versi Node diambil dari `engines.node` di `backend/backend/package.json` (`>=22 <25`, sama dengan Node lokal v24).
- Env non-rahasia sudah punya nilai default di `render.yaml`.
- Env rahasia ditandai `sync: false` → Render meminta nilainya saat Blueprint pertama kali dibuat.

---

## 2. Sebelum deploy: siapkan nilai env

Ambil nilai berikut dari dashboard Neon (Connection Details → connection string):

```
postgresql://USER:PASSWORD@HOST/DBNAME?sslmode=require
```

| Env | Wajib | Nilai |
|---|---|---|
| `DB_HOST` | ✅ | host Neon (mis. `ep-xxx.ap-southeast-1.aws.neon.tech`) |
| `DB_NAME` | ✅ | nama database |
| `DB_USER` | ✅ | user Neon |
| `DB_PASSWORD` | ✅ | password Neon |
| `DB_PORT` | default `5432` | sudah diisi di `render.yaml` |
| `DB_SSL` | default `true` | sudah diisi `true`; jangan ubah untuk Neon |
| `JWT_SECRET` | ✅ | string acak panjang |
| `GEMINI_API_KEY_1` | ✅ jika `AI_PROVIDER=gemini` | API key Gemini |
| `DEEPSEEK_API_KEY` | ✅ hanya jika `AI_PROVIDER=deepseek` | API key DeepSeek |

Opsional:

| Env | Keterangan |
|---|---|
| `AI_PROVIDER` | default `gemini`. Ganti ke `deepseek` di dashboard bila memakai DeepSeek. |
| `GEMINI_API_KEY_2`, `GEMINI_API_KEY_3`, … | key tambahan untuk rotasi (dibaca otomatis oleh key manager). |
| `GEMINI_MODEL`, `GEMINI_MAX_OUTPUT_TOKENS`, `GEMINI_KEY_COOLDOWN_MS` | default sudah di `render.yaml`. |
| `DEEPSEEK_MODEL`, `DEEPSEEK_BASE_URL`, `DEEPSEEK_MAX_OUTPUT_TOKENS`, `DEEPSEEK_TIMEOUT_MS`, `DEEPSEEK_THINKING` | default sudah di `render.yaml`. |
| `RAG_TOP_K`, `RAG_MAX_REFERENCES`, `RAG_MIN_RANK_SCORE`, `RAG_MIN_KEYWORD_LENGTH`, `RAG_RETRIEVAL_PROVIDER` | default sudah di `render.yaml`. |
| `MATERIAL_DAILY_UPLOAD_LIMIT` | default `2`. |
| `FRONTEND_URL` | origin frontend web (browser), pisahkan dengan koma, mis. `https://app-kamu.vercel.app`. Tidak dibutuhkan app Android. |

Tips:

- **Host pooled Neon**: jika koneksi memakai endpoint *pooled* (`HOST` mengandung `-pooler`), itu tetap bisa dipakai backend. Untuk menjalankan migrasi dari lokal, lebih aman pakai host **direct** (tanpa `-pooler`).
- **JWT_SECRET**: buat acak panjang, misalnya:
  ```powershell
  node -e "console.log(require('crypto').randomBytes(48).toString('hex'))"
  ```
  Jangan pakai nilai dari `.env.example`. Jangan commit `.env`.
- Simpan `.env.example` sebagai daftar referensi; `.env` lokal tetap gitignored.
- `GEMINI_MODEL` (`gemini-3.8-flash`) dan `DEEPSEEK_MODEL` (`deepseek-flash`) di `render.yaml` harus valid untuk API key yang dipakai. Jika tidak tersedia, ganti lewat **Environment** di dashboard.

---

## 3. Jalankan migrasi database (manual, dari lokal)

Migrasi **tidak** berjalan otomatis saat deploy. Jalankan sekali dari mesin lokal dengan `backend/backend/.env` yang mengarah ke Neon (`DB_*` + `DB_SSL=true`). Cara ini paling disarankan karena `.env` sudah gitignored dan tidak menaruh kredensial di command line:

```powershell
cd backend/backend
npm install
npm run migrate
```

Alternatif tanpa mengubah `.env` (PowerShell). **Jangan** tulis password literal di command line — nilai itu masuk riwayat shell. Minta lewat `Read-Host`:

```powershell
cd backend/backend
$env:DB_HOST="ep-xxx.aws.neon.tech"
$env:DB_PORT="5432"
$env:DB_NAME="neondb"
$env:DB_USER="neondb_owner"
$secure = Read-Host "DB_PASSWORD Neon" -AsSecureString
$env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
  [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
$env:DB_SSL="true"
npm run migrate
```

Setelah selesai, tutup jendela PowerShell agar env rahasia tidak tertinggal di sesi.

Opsional: `npm run seed` untuk mengisi materi contoh.

---

## 4. Membuat Blueprint di Render

1. **Commit dan push `render.yaml`** (dan `backend/backend/package.json` beserta lockfile) ke branch yang akan dipilih Render, karena Blueprint membaca file yang ada di repo remote, bukan di working tree lokal.
2. Buka [dashboard.render.com](https://dashboard.render.com) → **New +** → **Blueprint**.
3. Pilih/otorisasi repo GitHub proyek ini, lalu pilih **branch** yang akan dipakai. Branch inilah yang diikuti `autoDeployTrigger: commit`: setiap push ke branch tersebut memicu deploy otomatis.
4. Isi **Blueprint Path**: `render.yaml` (root repo).
5. Render membaca `render.yaml` dan menampilkan service `chatbot-jaringan-api`. Karena repo ini berisi frontend Android + backend, `rootDir: backend/backend` sudah menunjuk ke folder backend yang benar.
6. Jika nama service sudah dipakai di Render (subdomain `*.onrender.com` harus unik), ubah `name` di `render.yaml` **sebelum Apply**, commit, push, lalu sync ulang Blueprint. Mengubah `name` setelah service berdiri tidak me-rename service yang sudah ada.
7. Render meminta nilai untuk semua env bertanda `sync: false` (daftar di bagian 2). Isi nilainya, lalu **Apply / Create**.

> `sync: false` hanya ditanyakan saat Blueprint **pertama kali** dibuat. Untuk perubahan nilai berikutnya atau menambah env baru, edit lewat tab **Environment** di dashboard service.

---

## 5. Verifikasi

Setelah status deploy **Live**, cek:

```powershell
curl.exe https://chatbot-jaringan-api.onrender.com/api/health
curl.exe https://chatbot-jaringan-api.onrender.com/ping
```

Ganti `chatbot-jaringan-api` dengan nama service Anda (tanpa tanda kurung siku — `<` dan `>` adalah operator redirection di PowerShell).

- `/api/health` → `{ "status": "OK", ... }`
- `/ping` → `{ "ok": true, "from": "express", ... }`

Cek juga tab **Logs** di dashboard Render:

- `🚀 Server berjalan di http://0.0.0.0:<port>`
- `[AI] Provider aktif: ...` dan info model/key
- tidak ada pesan `❌ Server tidak dijalankan karena konfigurasi environment belum lengkap`

Jika gagal start, hampir selalu karena `JWT_SECRET` atau API key provider aktif belum terisi (validasi startup `src/index.js` langsung `process.exit(1)`).

Verifikasi pasca-deploy (sekali saja, jangan hanya `/api/health`):

1. Login dari aplikasi Android release yang sudah diarahkan ke Render (bagian 7) atau lewat `curl.exe -X POST` ke `/api/auth/login`.
2. Kirim satu pesan chat dari APK release sehingga aplikasi memanggil `POST /api/chat/stream` (SSE), dan pastikan jawaban mengalir sampai selesai — bukan berhenti di tengah.
3. Cek tab **Logs** service untuk memastikan tidak ada error AI/DB saat request itu.
4. Setelah idle ~15 menit, kirim satu request lagi untuk memastikan cold start dan retry aplikasi berjalan.

---

## 6. Catatan free tier Render

- Instance gratis **spin down setelah ~15 menit tanpa request**. Request berikutnya memicu **cold start 30–60 detik** (kadang lebih lama).
- Kuota **750 jam instance gratis per bulan** per workspace (cukup untuk 1 service yang hidup 24/7, tapi berbagi dengan service gratis lain).
- Resource instance gratis **0.1 CPU dan 512 MB RAM**. Upload materi (maks. 10 MB) diproses di memori (`multer.memoryStorage`) lalu di-parse (PDF/PPTX/DOCX + ekstraksi gambar), jadi bisa lambat atau OOM saat request besar/bersamaan. Risiko ini nyata di free tier.
- Render dapat **men-suspend free web service** bila *service-initiated traffic* dinilai terlalu tinggi. Pola backend ini — koneksi ke Neon (DB eksternal) + panggilan API AI eksternal (Gemini/DeepSeek) — persis termasuk lalu lintas keluar dari service, jadi pantau peringatan di dashboard/email Render.
- Free tier juga dibatasi **outbound bandwidth** dan **build minutes** per workspace; habis kuota berarti deploy atau traffic bisa diblokir sampai bulan berikutnya.
- Render menyatakan instance gratis **bukan untuk produksi**. Untuk pemakaian kelas/proyek nyata, pertimbangkan plan berbayar.
- Aplikasi Android sudah memperlakukan `502/503/504` dan gangguan koneksi sebagai error sementara yang bisa di-retry, jadi cold start aman.
- **Jangan** pasang cron ping agresif untuk “menjaga hidup”. Tidak melanggar aturan, tapi boros kuota dan tidak perlu; cukup andalkan retry di aplikasi.
- Instance gratis dapat restart/deploy ulang kapan saja. Karena upload disimpan di memori lalu ke DB (`bytea`), **tidak ada file di disk** yang hilang — filesystem ephemeral aman. Namun server belum punya handler `SIGTERM`, jadi request AI atau SSE `/api/chat/stream` yang sedang berjalan akan terputus saat Render restart/deploy; pengguna perlu mengirim ulang.
- SSE `/api/chat/stream` didukung Render. Kode sudah mengirim `X-Accel-Buffering: no` dan `flushHeaders`; pastikan tidak menambah reverse proxy lain yang melakukan buffering. Timeout eksplisit 60 detik hanya ada di sisi DeepSeek (`DEEPSEEK_TIMEOUT_MS`); Gemini tidak punya timeout eksplisit di kode, sehingga batas 60 detik praktis datang dari sisi klien Android (`readTimeout`/`writeTimeout` di `ApiClient.kt`). Request Gemini yang lebih lama dari itu akan tampak gagal di aplikasi.

---

## 7. Mengarahkan aplikasi Android ke backend Render

Base URL release ada di `frontend/app/build.gradle.kts`:

```kotlin
val releaseApiBaseUrl = apiBaseUrlOverride ?: "https://direction-stylishly-jubilant.ngrok-free.dev"
```

Pilih salah satu:

1. **Ganti default**: ubah string ngrok di atas menjadi `https://chatbot-jaringan-api.onrender.com` (sesuaikan dengan nama service Anda), commit, lalu rebuild APK.
2. **Override saat build** (tanpa mengubah kode):
   ```powershell
   cd frontend
   .\gradlew.bat :app:assembleRelease -PAPI_BASE_URL=https://chatbot-jaringan-api.onrender.com
   ```
   Untuk debug: `.\gradlew.bat :app:assembleDebug -PAPI_BASE_URL=https://chatbot-jaringan-api.onrender.com` (default debug adalah `http://10.0.2.2:5000` untuk emulator).

Catatan:

- `NgrokBypassInterceptor` di `ApiClient.kt` selalu mengirim header `ngrok-skip-browser-warning` ke semua host; `AuthInterceptor.kt` memeriksa header `Server` mengandung `ngrok`. Keduanya **tidak berbahaya** jika dibiarkan — Render mengabaikan header tersebut dan HTTPS Render tidak memerlukannya.
- `retryOnConnectionFailure(true)` dan `connectionPool` pendek di Android (idle keep-alive 30 detik) umumnya aman ke Render karena request yang gagal akan di-retry otomatis oleh OkHttp. Ini bukan jaminan bebas gangguan: Node/Express memakai `keepAliveTimeout` default 5 detik, jadi koneksi yang sudah idle lebih lama bisa ditutup server lalu dibuka ulang oleh klien. Jika muncul `unexpected end of stream` sesekali, request berikutnya biasanya berhasil.
- App Android tidak terkena CORS (tidak mengirim header `Origin`), jadi `FRONTEND_URL` tidak wajib untuk Android.

---

## 8. Troubleshooting

| Gejala | Penyebab & solusi |
|---|---|
| Deploy/build sukses tapi service langsung berhenti, log `Server tidak dijalankan karena konfigurasi environment belum lengkap` | `JWT_SECRET` kosong atau API key provider aktif kosong. Isi di **Environment** dashboard. Jika `AI_PROVIDER=deepseek`, isi `DEEPSEEK_API_KEY`; jika `gemini`, isi `GEMINI_API_KEY_1`. |
| `AI_PROVIDER "..." tidak dikenal` | Isi `gemini` atau `deepseek` (huruf kecil). |
| `npm ci` gagal saat build | Pastikan `backend/backend/package-lock.json` ter-commit dan sinkron dengan `package.json`. Jika ragu, ganti sementara `buildCommand` menjadi `npm install`. |
| Error koneksi DB / timeout | Cek `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`; pastikan `DB_SSL=true`. Neon yang lama idle bisa cold start beberapa detik. |
| `self signed certificate` / SSL error | Kode sudah memakai `ssl: { rejectUnauthorized: false }` saat `DB_SSL=true`. Pastikan `DB_SSL` tidak diset `false`, dan host benar-benar endpoint Neon (bukan localhost). |
| Browser kena CORS (`Origin ... tidak diizinkan oleh CORS`) | Tambahkan origin frontend ke `FRONTEND_URL` di dashboard (pisah koma). App Android tidak mengirim `Origin`, jadi tidak terkena. |
| SSE terputus / jawaban streaming berhenti | Pastikan request langsung ke `https://chatbot-jaringan-api.onrender.com` (tanpa proxy buffering tambahan). Cold start atau restart/deploy Render bisa memutus koneksi; ulangi request. Timeout eksplisit 60 detik hanya untuk DeepSeek (`DEEPSEEK_TIMEOUT_MS`); untuk Gemini, batas 60 detik berasal dari `readTimeout` di aplikasi Android (`ApiClient.kt`), bukan dari server. |
| `/api/health` OK tapi fitur AI error | Cek kuota/validitas API key di dashboard Render dan log service. Aplikasi sengaja tidak menampilkan detail internal error upstream. |
| Service “Sleeping” lalu lambat saat dibuka | Perilaku normal free tier (spin down setelah idle). Request pertama memicu cold start 30–60 detik. |
