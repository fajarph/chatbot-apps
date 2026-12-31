# Setup Development

Panduan ini menjelaskan cara menjalankan repo **apa adanya**: backend Express +
PostgreSQL + penyedia AI (Gemini/DeepSeek) di `backend/backend`, dan aplikasi Android
Kotlin/Compose di `frontend`.

Dokumen terkait:

- [`README.md`](../README.md) — ringkasan proyek dan quickstart.
- [`PRD.md`](../PRD.md) — kontrak API, kondisi proyek, dan rencana integrasi.
- [`frontend/README.md`](../frontend/README.md) — catatan khusus aplikasi Android.
- [`NEON-DBEAVER.md`](NEON-DBEAVER.md) — memakai Neon (PostgreSQL cloud) dan klien DBeaver.
- [`DEPLOY-RENDER.md`](DEPLOY-RENDER.md) — deploy backend ke Render (free tier) lewat Blueprint `render.yaml`.

> Versi Node dipatok lewat `engines` di `backend/backend/package.json` (Node 22–24);
> repo ini tidak memakai `.nvmrc`, `Dockerfile`, atau tool monorepo.
> Semua perintah backend dijalankan dari `backend/backend`; perintah Android dari
> `frontend`.
>
> Perintah ditulis untuk PowerShell. Di bash/WSL, ganti `Copy-Item` dengan `cp`,
> `notepad` dengan editor pilihan, dan `.\gradlew.bat` dengan `./gradlew`.

## 1. Prasyarat

| Komponen | Dibutuhkan untuk | Wajib? | Catatan |
|---|---|---|---|
| Node.js 22–24 | Backend dan generator ikon | Ya, untuk backend | Dipatok lewat `engines` di `backend/backend/package.json` (`>=22 <25`). `tools/gen-icons.mjs` memakai `fetch` global. |
| npm | Install dependency backend | Ya | Ikut terpasang bersama Node.js. |
| PostgreSQL | Database backend | Ya | Butuh server PostgreSQL dan `psql`. Tidak ada versi minimum yang dipatok repo; migrasi memakai `to_tsvector('indonesian', ...)` dan GIN index. Bisa memakai PostgreSQL lokal **atau** Neon (cloud) — lihat [`NEON-DBEAVER.md`](NEON-DBEAVER.md). |
| API key provider AI | Fitur chat/AI | Ya, untuk start server | Isi key untuk provider yang dipilih `AI_PROVIDER`: `GEMINI_API_KEY_1` (Gemini, default) atau `DEEPSEEK_API_KEY` (DeepSeek). Tanpa key provider aktif, `src/index.js` (`validateStartupEnv`) gagal start dengan `process.exit(1)`. |
| JDK 21 | Build aplikasi Android | Ya, untuk build Android | `frontend/gradle.properties` menunjuk ke JDK 21 Temurin. Build menargetkan bytecode Java 17. Gradle 8.7 tidak kompatibel dengan JDK 25 bawaan Android Studio. |
| Android Studio | Membuka/menjalankan app | Ya, untuk Android | Gunakan versi yang mendukung AGP 8.6.0. |
| Android SDK Platform 35 | Compile/target Android | Ya, untuk build Android | `compileSdk = 35`, `targetSdk = 35`, `minSdk = 24`. |
| Emulator atau perangkat Android API 24+ | Menjalankan app | Ya, untuk `installDebug`/Run | `minSdk` aplikasi adalah 24. |
| Akun Vercel | Deploy backend | Opsional | Lihat bagian [Deploy ke Vercel](#5-deploy-backend-ke-vercel). |
| Akun Render | Deploy backend (disarankan) | Opsional | Free tier, tidur saat idle. Lihat [`DEPLOY-RENDER.md`](DEPLOY-RENDER.md). |

## 2. Backend

### 2.1 Install dependency

Setelah repo dikloning, dari root repo:

```powershell
cd backend/backend
npm install
```

### 2.2 Buat database

Migrasi **tidak** membuat database. Buat database terlebih dahulu:

```powershell
psql -U postgres -c "CREATE DATABASE chatbot_jaringan;"
```

Jika `psql` tidak dikenali di PowerShell, buka **SQL Shell (psql)** dari Start Menu,
atau tambahkan folder `bin` PostgreSQL ke `PATH`. Sesuaikan nama user (`postgres`)
dengan user PostgreSQL di mesin Anda.

Nama database harus sama dengan nilai `DB_NAME` di `.env`. Contoh di
`.env.example` memakai `chatbot_jaringan`.

> Memakai Neon (cloud)? Pembuatan database, pengambilan connection string, dan
> koneksi DBeaver dijelaskan di [`NEON-DBEAVER.md`](NEON-DBEAVER.md). Variabel
> `DB_*` tetap sama, hanya nilainya yang berbeda.

### 2.3 Siapkan `.env`

File `.env` berada di `backend/backend/.env`.

```powershell
Copy-Item .env.example .env
notepad .env
```

Isi minimal:

- `JWT_SECRET` — string acak panjang. Contoh membuatnya:
  ```powershell
  node -e "console.log(require('crypto').randomBytes(48).toString('hex'))"
  ```
- `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` — sesuai PostgreSQL lokal.
- `AI_PROVIDER` — `gemini` (default) atau `deepseek`. Hanya provider aktif yang
  divalidasi saat startup.
- Key provider aktif:
  - Gemini: `GEMINI_API_KEY_1`. Bisa menambahkan `GEMINI_API_KEY_2`, dan seterusnya;
    semua key bernomor dibaca dan dirotasi.
  - DeepSeek: `DEEPSEEK_API_KEY` (satu key, tanpa rotasi). Key API didapat dari
    [platform.deepseek.com](https://platform.deepseek.com); langganan aplikasi chat
    DeepSeek bukan akses API.

Jangan commit `.env`. File itu sudah di-ignore.

### 2.4 Jalankan migrasi

```powershell
npm run migrate
```

Perintah ini membuat tabel dan objek database yang sudah ada di
`src/config/migrate.js`:

- `users`
- `rps_documents`
- `chat_sessions`
- `chat_messages`
- `materials`
- `material_chunks`
- `rps_topics`

Migrasi juga membuat index, GIN index, dan trigger `to_tsvector('indonesian', ...)`
untuk pencarian materi. Tidak perlu pgvector atau extension PostgreSQL untuk
konfigurasi default.

### 2.5 Seed materi contoh (opsional)

```powershell
npm run seed
```

Seed hanya berjalan jika tabel `materials` masih kosong. Jika sudah ada materi,
seed dilewati dengan pesan bahwa materi sudah ada.

Materi seed tidak diberi `user_id`/`conversation_id`, sehingga tidak akan
ditemukan oleh retrieval chat. Untuk menguji RAG, upload materi lewat
`POST /api/materials/upload` (field `file`).

### 2.6 Jalankan server

```powershell
npm run dev
```

`npm run dev` memakai `nodemon`. Untuk menjalankan tanpa watcher:

```powershell
npm start
```

Default server:

- Host: `0.0.0.0` (`HOST`)
- Port: `5001` pada `.env` proyek ini (default `.env.example`: `5000`)

Tanpa key untuk provider yang aktif (`GEMINI_API_KEY_1`/`GEMINI_API_KEY` saat
`AI_PROVIDER=gemini`, atau `DEEPSEEK_API_KEY` saat `AI_PROVIDER=deepseek`), server
**tidak** start: `validateStartupEnv()` di `src/index.js` memanggil
`validateAiConfig()`, mencetak `❌ Server tidak dijalankan karena konfigurasi
environment belum lengkap`, lalu `process.exit(1)`. Hal yang sama berlaku jika
`JWT_SECRET` kosong. Key yang tidak valid tetapi terisi tetap lolos startup dan
baru gagal saat chat dipanggil.

### 2.6b Ngrok (domain tetap) untuk HP fisik

Domain ngrok tetap proyek: `https://direction-stylishly-jubilant.ngrok-free.dev`.
Tunnel diarahkan ke port backend di `.env` (5001):

```powershell
ngrok http 5001 --url https://direction-stylishly-jubilant.ngrok-free.dev
```

Atau satu perintah untuk semuanya (backend + ngrok + install APK):

```powershell
.\scripts\run-dev.ps1
```

### 2.7 Verifikasi health check

PowerShell:

```powershell
Invoke-RestMethod "http://localhost:5000/api/health" | ConvertTo-Json
Invoke-RestMethod "http://localhost:5000/ping" | ConvertTo-Json
```

Alternatif `curl.exe` (bukan alias `curl` PowerShell):

```powershell
curl.exe http://localhost:5000/api/health
curl.exe http://localhost:5000/ping
```

Endpoint health yang tersedia:

| Endpoint | Keterangan |
|---|---|
| `GET /api/health` | Status JSON server. |
| `GET /ping` | Cek cepat Express. |
| `GET /health` | Redirect ke `/api/health`. |

### 2.8 Uji auth dan chat (opsional)

Contoh alur singkat di PowerShell. Ganti email jika sudah terdaftar.

```powershell
$body = @{
  name     = "Demo Setup"
  email    = "demo-setup@example.com"
  password = "ganti-password-ini"
} | ConvertTo-Json

$auth = Invoke-RestMethod -Method Post `
  -Uri "http://localhost:5000/api/auth/register" `
  -ContentType "application/json" `
  -Body $body

$headers = @{ Authorization = "Bearer $($auth.token)" }

$session = Invoke-RestMethod -Method Post `
  -Uri "http://localhost:5000/api/chats/new" `
  -Headers $headers

$chat = @{
  session_id = $session.session.id
  message    = "Apa itu model OSI?"
} | ConvertTo-Json

Invoke-RestMethod -Method Post `
  -Uri "http://localhost:5000/api/chat" `
  -Headers $headers `
  -ContentType "application/json" `
  -Body $chat
```

Panggilan terakhir membutuhkan key provider AI yang valid. Respons chat berisi
`reply`, `source`, `sessionTitle`, dan `references`.

### 2.9 Referensi environment

Nilai default di bawah adalah default di kode atau contoh di `.env.example`.

| Variabel | Wajib? | Default | Catatan |
|---|---|---|---|
| `PORT` | Tidak | `5000` | Port HTTP server. |
| `HOST` | Tidak | `0.0.0.0` | Alamat bind server. |
| `JWT_SECRET` | Ya | — | Dipakai untuk menandatangani dan memverifikasi JWT. Token berlaku 7 hari. |
| `DB_HOST` | Ya | — | Host PostgreSQL. |
| `DB_PORT` | Ya | — | Port PostgreSQL, biasanya `5432`. |
| `DB_NAME` | Ya | — | Nama database. Contoh: `chatbot_jaringan`. Harus dibuat manual. |
| `DB_USER` | Ya | — | User PostgreSQL. |
| `DB_PASSWORD` | Ya | — | Password PostgreSQL. |
| `DB_SSL` | Tidak | `true` | SSL untuk koneksi database. Set `false` hanya untuk PostgreSQL lokal tanpa SSL; biarkan `true` untuk Neon. |
| `AI_PROVIDER` | Tidak | `gemini` | `gemini` atau `deepseek`. Hanya provider yang aktif yang divalidasi saat startup. |
| `GEMINI_API_KEY_1` | Ya bila `AI_PROVIDER=gemini` | — | Key bernomor. Semua `GEMINI_API_KEY_<angka>` dibaca dan dirotasi. |
| `GEMINI_API_KEY` | Tidak | — | Fallback tanpa nomor, hanya dipakai jika tidak ada key bernomor sama sekali. |
| `GEMINI_MODEL` | Tidak | `gemini-3.8-flash` | Nama model Gemini yang dipakai. Default ini berasal dari kode dan `.env.example`; pastikan nilainya adalah model yang benar-benar tersedia untuk API key Anda. |
| `GEMINI_MAX_OUTPUT_TOKENS` | Tidak | `1024` | Batas token output per respons. |
| `GEMINI_KEY_COOLDOWN_MS` | Tidak | `300000` | Cooldown key yang terkena kuota (5 menit). |
| `DEEPSEEK_API_KEY` | Ya bila `AI_PROVIDER=deepseek` | — | Satu key, tanpa rotasi multi-key. |
| `DEEPSEEK_BASE_URL` | Tidak | `https://api.deepseek.com` | Base URL API OpenAI-compatible; endpoint chat `/chat/completions`. |
| `DEEPSEEK_MODEL` | Tidak | `deepseek-flash` | Alternatif: `deepseek-v4-pro`. |
| `DEEPSEEK_MAX_OUTPUT_TOKENS` | Tidak | `1024` | Batas token output per respons. |
| `DEEPSEEK_TIMEOUT_MS` | Tidak | `60000` | Timeout request ke DeepSeek. |
| `DEEPSEEK_THINKING` | Tidak | `disabled` | `enabled`/`disabled`. API DeepSeek menyalakan thinking secara default; aplikasi mengirim `{ type: "disabled" }` agar respons cepat dan token output tidak habis untuk reasoning. |
| `RAG_TOP_K` | Tidak | `5` | Limit default retrieval. Alur chat saat ini mengirim `RAG_MAX_REFERENCES` sebagai limit, jadi nilai ini tidak mengubah jumlah chunk pada chat. |
| `RAG_MAX_REFERENCES` | Tidak | `3` | Jumlah referensi maksimal yang ditampilkan. |
| `RAG_MIN_RANK_SCORE` | Tidak | `0.05` | Dibaca di `config/rag.js`, tetapi belum dipakai pipeline retrieval (filter saat ini memakai skor > 0). |
| `RAG_MIN_KEYWORD_LENGTH` | Tidak | `3` | Panjang minimum kata kunci untuk fallback `ILIKE`. |
| `RAG_RETRIEVAL_PROVIDER` | Tidak | `postgres` | `postgres` memakai FTS + `ILIKE`. `vector` masih stub dan akan error. |
| `MATERIAL_DAILY_UPLOAD_LIMIT` | Tidak | `2` | Batas upload materi per user per hari. |
| `FRONTEND_URL` | Tidak | — | Daftar origin tambahan untuk CORS, dipisah koma. `localhost:3000`, `localhost:5173`, dan `*.vercel.app` sudah diizinkan oleh kode. |
| `VERCEL` | Tidak | — | Di-set otomatis oleh Vercel menjadi `1`; jangan set manual untuk development lokal. Saat nilainya `1`, server tidak memanggil `app.listen`. |

Catatan Neon: semua nilai `DB_*` diisi dari connection string Neon (host **direct**
untuk migrasi, host **pooler** untuk runtime serverless). SSL aktif secara default
(`DB_SSL` default `true`); untuk Neon biarkan default atau `true`, dan set
`DB_SSL=false` hanya untuk PostgreSQL lokal tanpa SSL. Detail: [`NEON-DBEAVER.md`](NEON-DBEAVER.md).

### 2.10 Route dan admin

Ringkasan route yang terdaftar:

| Prefix | Auth | Keterangan |
|---|---|---|
| `/api/auth` | Publik untuk register/login; Bearer untuk `/me` | `POST /register`, `POST /login`, `GET /me`. |
| `/api/chats` | Bearer | `POST /new`, `GET /`, `GET /:id`, `DELETE /:id`. |
| `/api/chat` | Bearer | `POST /` dengan `{ session_id, message }`. |
| `/api/materials` | Bearer | Upload, daftar, detail, hapus, rechunk. `GET /` membutuhkan query `conversationId`. |
| `/api/system` | Bearer | `GET /ai-status`. |
| `/api/admin` | Bearer + role `admin` | Upload RPS PDF dan ambil RPS terbaru. |
| `/api/topics` | Publik | Daftar dan detail topik dari RPS. |

Kontrak request/response lengkap ada di [`PRD.md`](../PRD.md), bagian 6.

Admin tidak bisa dibuat lewat API: `POST /api/auth/register` selalu membuat role
`student`. Ubah role manual di database, lalu login ulang karena role disimpan di
dalam JWT:

```powershell
psql -U postgres -d chatbot_jaringan -c "UPDATE users SET role = 'admin' WHERE email = 'admin@example.com';"
```

## 3. Aplikasi Android

### 3.1 Buka proyek

Buka folder `frontend` (bukan root repo) di Android Studio. Pastikan **Android SDK
Platform 35** sudah terpasang lewat SDK Manager.

`frontend/local.properties` berisi lokasi SDK dan sudah di-ignore. Jika file itu
belum ada, Android Studio biasanya membuatnya otomatis. Contoh isi:

```properties
sdk.dir=C\:\\Users\\<nama-user>\\AppData\\Local\\Android\\Sdk
```

Jangan commit file tersebut.

### 3.2 Set Gradle JDK

`frontend/gradle.properties` saat ini mem-pin JDK 21:

```properties
org.gradle.java.home=C:/Users/fajar/.jdks/temurin-21
```

Di mesin lain:

- Ganti path tersebut ke lokasi JDK 21, atau
- Hapus baris `org.gradle.java.home` jika Gradle JDK di Android Studio sudah
  menunjuk ke JDK 21.

Di Android Studio, atur lewat **Settings → Build, Execution, Deployment → Build
Tools → Gradle → Gradle JDK**. JDK 25 bawaan Android Studio tidak kompatibel dengan
Gradle 8.7 yang dipakai repo ini.

### 3.3 Build dan install

Dari folder `frontend`:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:installDebug
```

Di bash/Git Bash:

```bash
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

`installDebug` membutuhkan emulator yang berjalan atau perangkat dengan USB
debugging aktif.

APK debug dihasilkan di (dari root repo):

```text
frontend/app/build/outputs/apk/debug/app-debug.apk
```

### 3.4 Generate ikon (opsional)

File `app/src/main/java/com/chatbotai/mobile/ui/icons/NetbotIcons.kt` sudah ada di
repo. Generator hanya perlu dijalankan jika daftar ikon di script diubah. Dari
folder `frontend`:

```powershell
node tools/gen-icons.mjs
```

Script mengambil SVG Lucide dari internet dan membutuhkan Node.js dengan `fetch`
global. Generator ini bukan bagian dari proses build Gradle.

### 3.5 Status integrasi

Aplikasi masih **100% mock**. Yang belum ada di kode:

- Izin `android.permission.INTERNET` di `AndroidManifest.xml`.
- HTTP client (misalnya Retrofit/OkHttp/Ktor) di dependency Gradle.
- Base URL API dan `BuildConfig` untuk konfigurasi network.
- Penyimpanan token JWT.

Semua balasan chat berasal dari `MockChatRepository` dan `MockData`. Jangan
menganggap aplikasi sudah terhubung ke backend sebelum komponen di atas
ditambahkan.

## 4. Troubleshooting

### (a) PostgreSQL lokal menolak koneksi SSL

**Gejala:** `npm run migrate` gagal, atau log server menampilkan error koneksi
seperti `The server does not support SSL connections`.

**Sebab:** `src/config/database.js` mengaktifkan SSL secara default (`DB_SSL`
default `true`, `rejectUnauthorized: false`), sedangkan server PostgreSQL lokal
tidak mendukung SSL.

**Solusi:** set `DB_SSL=false` di `backend/backend/.env`, lalu restart server.
Alternatifnya, aktifkan SSL di server PostgreSQL lokal atau gunakan instance
PostgreSQL yang menerima koneksi SSL. `rejectUnauthorized: false` membuat
sertifikat self-signed tetap diterima, tetapi server tetap harus mendukung SSL.
Untuk Neon, biarkan `DB_SSL` kosong (default `true`) atau `true`.

### (b) Database belum ada

**Gejala:** error seperti `database "chatbot_jaringan" does not exist` saat
migrasi atau saat server mengakses database.

**Solusi:** buat database manual (bagian 2.2), lalu jalankan `npm run migrate`
lagi. Migrasi tidak membuat database.

### (c) JDK/Gradle tidak cocok

**Gejala:** build Android gagal dengan pesan seperti `Unsupported class file major
version 69`, atau Gradle menolak JDK yang sedang dipakai.

**Sebab:** Gradle 8.7 tidak bisa berjalan di JDK 25. `gradle.properties` di repo
mem-pin JDK 21.

**Solusi:** set Gradle JDK ke JDK 21, atau perbaiki/hapus baris
`org.gradle.java.home` di `frontend/gradle.properties` sesuai lokasi JDK di mesin
Anda. Jalankan ulang `.\gradlew.bat :app:assembleDebug`.

### (d) Chat mengembalikan 503

**Gejala:** `POST /api/chat` mengembalikan status 503 dengan pesan publik bahwa
layanan AI sedang sibuk/kuota habis. Pesan itu generik, jadi penyebab sebenarnya
harus dibaca dari log server, bukan dari respons HTTP.

**Kemungkinan penyebab:**

- `AI_PROVIDER` tidak cocok dengan key yang diisi (mis. `AI_PROVIDER=deepseek`
  tetapi hanya `GEMINI_API_KEY_*` yang terisi, atau sebaliknya). Jika key provider
  aktif sama sekali kosong, server sudah gagal saat startup (`process.exit(1)`),
  bukan mengembalikan 503.
- Key provider aktif tidak terbaca. Jika kosong sama sekali, server gagal start
  (`validateStartupEnv` → `exit 1`); untuk Gemini, cek pesan `[Gemini] Loaded 0 API Keys`.
- Placeholder `your_key_here` dari `.env.example` belum diganti. Nilai itu tetap
  terbaca sebagai key, lalu permintaan AI gagal karena key dianggap tidak valid.
- Untuk Gemini: semua key sedang ditandai tidak tersedia sementara setelah error
  kuota/API. Cooldown default 5 menit (`GEMINI_KEY_COOLDOWN_MS`).
- Untuk DeepSeek: key tidak valid, kuota habis, atau request melewati
  `DEEPSEEK_TIMEOUT_MS` (default 60 detik).
- Key tidak valid atau tidak punya akses ke model yang dipilih.

**Pemeriksaan:** login, lalu panggil `GET /api/system/ai-status` dengan header
`Authorization: Bearer <token>`. Respons berisi `provider`, `model`, `totalKeys`,
`available`, `unavailable`, dan `currentKey`. Periksa juga nilai `AI_PROVIDER`,
model provider aktif, dan isi `.env`.

### (e) Port 5000 sudah dipakai

**Gejala:** server gagal start dengan `EADDRINUSE` pada port 5000.

**Solusi:** hentikan proses yang memakai port tersebut, atau ubah `PORT` di
`.env`:

```powershell
$env:PORT = "5001"
npm run dev
```

Health check lalu diarahkan ke `http://localhost:5001`.

### (f) Upload materi ditolak

**Batas dan format materi mahasiswa:**

- Field multipart: `file`.
- Ekstensi yang lolos filter: `.pdf`, `.doc`, `.docx`, `.ppt`, `.pptx`.
- Ukuran maksimal: **10 MB**.
- Batas upload: **2 file per hari per user** (`MATERIAL_DAILY_UPLOAD_LIMIT`).
- Melewati batas harian menghasilkan status **429**.
- `.doc` dan `.ppt` (format lama) lolos filter ekstensi, tetapi ekstraksi teks
  menolaknya dan meminta konversi ke `.docx`/`.pptx`. Gunakan PDF, DOCX, atau
  PPTX.
- `GET /api/materials` membutuhkan query `conversationId`; tanpa itu respons 400.

**Upload RPS (admin):**

- Field multipart: `rpsFile`.
- Hanya `application/pdf`.
- Ukuran maksimal: **20 MB**.
- Butuh role `admin`.
- Diketahui: skema migrasi membuat `rps_documents.file_path` `NOT NULL`, sedangkan
  controller mengirim `file_path: null`. Dengan skema migrasi standar, upload RPS
  akan gagal (respons 500). Detail temuan ada di [`PRD.md`](../PRD.md) bagian 9.1.

Pesan batas upload bawaan masih menyebut "Maksimal 2 file per hari" meskipun
`MATERIAL_DAILY_UPLOAD_LIMIT` diubah.

### (g) Aplikasi Android tidak bisa mengakses jaringan

Ini bukan bug setup. `AndroidManifest.xml` belum mendeklarasikan
`android.permission.INTERNET`, dan aplikasi belum memiliki HTTP client, base URL,
atau penyimpanan token. Mengganti `MockChatRepository` saja tidak cukup; izin dan
layer network harus ditambahkan terlebih dahulu. Rencana integrasinya ada di
[`PRD.md`](../PRD.md).

### (h) CORS menolak origin frontend web

Kode mengizinkan `http://localhost:3000`, `http://localhost:5173`, dan origin
`https://*.vercel.app`. Untuk origin lain, tambahkan ke `FRONTEND_URL` (pisahkan
dengan koma) lalu restart server.

## 5. Deploy backend ke Vercel

> **Disarankan: Render (free tier).** Untuk backend yang selalu hidup, pakai Render
> lewat Blueprint `render.yaml` di root repo. Catatan: free tier Render tidur saat
> idle, jadi request pertama setelah lama diam bisa lambat. Panduan lengkap (env,
> migrasi, URL Android) ada di [`DEPLOY-RENDER.md`](DEPLOY-RENDER.md).
>
> Bagian di bawah tetap berlaku untuk opsi Vercel.

Backend sudah memiliki konfigurasi Vercel:

- `api/index.js` mengekspor aplikasi Express.
- `vercel.json` menulis ulang semua path ke `/api/index.js`.
- `src/index.js` hanya memanggil `app.listen` jika `VERCEL !== '1'`.

Langkah deploy:

1. Import repo ke Vercel.
2. Set **Root Directory** ke `backend/backend`.
3. Set environment variable di dashboard Vercel (Production dan Preview):
   `JWT_SECRET`, `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`,
   `AI_PROVIDER`, key provider aktif (`GEMINI_API_KEY_1` atau `DEEPSEEK_API_KEY`),
   dan variabel opsional yang dibutuhkan. `PORT` dan `HOST` tidak dipakai karena
   serverless tidak memanggil `app.listen`.
4. Deploy. Vercel akan memakai `api/index.js` sebagai function.
5. Verifikasi:

   ```text
   https://<domain-vercel>/api/health
   https://<domain-vercel>/ping
   ```

Catatan:

- Langkah di atas berdasarkan konfigurasi repo; deployment ke akun Vercel belum
  diuji dalam dokumen ini.
- Database harus dapat diakses dari internet dan **mendukung SSL**, karena `DB_SSL`
  default `true` (jangan set `false` di produksi).
- Migrasi tidak dijalankan otomatis saat deploy. Jalankan `npm run migrate` dari
  mesin yang bisa mengakses database produksi, dengan environment database
  produksi.
- Jika frontend web memakai domain kustom, tambahkan origin tersebut ke
  `FRONTEND_URL` di dashboard Vercel.
- Upload tetap diproses di memori (`multer.memoryStorage`); tidak ada file yang
  ditulis permanen ke disk serverless.

## 6. Yang belum ada

- **Test otomatis:** backend punya `npm test` (`node --test "test/**/*.test.js"`,
  13 file / 71 test, tanpa network/DB) dan Android punya unit test
  (`.\gradlew.bat :app:testDebugUnitTest`), tetapi keduanya belum dijalankan otomatis.
- **CI:** tidak ada folder `.github/workflows` atau pipeline otomatis lainnya.
- **Linter/formatter:** tidak ada konfigurasi ESLint, Prettier, ktlint, atau
  detekt.
- **Integrasi frontend–backend:** aplikasi Android masih memakai data mock; belum
  ada izin `INTERNET`, HTTP client, base URL, atau penyimpanan token.
- **Versioning migrasi:** semua SQL migrasi ditulis inline dan idempoten, tanpa
  tabel riwayat migrasi atau rollback.
- **Docker:** tidak ada `Dockerfile` atau `docker-compose` untuk menjalankan
  PostgreSQL/backend secara terisolasi.

## 7. Referensi

- [`PRD.md`](../PRD.md) — kontrak API, pemetaan data/UI, rencana kerja.
- [`README.md`](../README.md) — ringkasan dan quickstart.
- [`frontend/README.md`](../frontend/README.md) — struktur dan status aplikasi
  Android.
- [`DEPLOY-RENDER.md`](DEPLOY-RENDER.md) — deploy backend ke Render (free tier).

Dokumen ini diverifikasi terhadap kode repo per 4 November 2026.

## 8. Skill agent (opsional, untuk tim)

Skill agent dipasang **global** (bukan di repo) supaya otomatis aktif di semua
proyek dan tidak ikut ter-commit. Pengelolanya [skillshare](https://github.com/runkids/skillshare),
yang juga menjadi sumber panel *skillshare* di Herdr.

| Hal | Lokasi |
|---|---|
| Sumber global (git repo) | `%APPDATA%\skillshare\skills` |
| Target OpenCode (junction) | `%USERPROFILE%\.config\opencode\skills` |
| Konfigurasi | `%APPDATA%\skillshare\config.yaml` |

Skill yang sudah terpasang:

- **ui-ux-pro-max** ([nextlevelbuilder/ui-ux-pro-max-skill](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill)) -
  panduan desain UI/UX: 80 style, 192 palet, 74 pasangan font, 119 pedoman UX,
  22 stack. Butuh Python 3 untuk script pencariannya (`scripts/search.py`,
  sudah dicek dengan Python 3.11).

### 8.1 Memasang skill lain

```powershell
skillshare install <url-repo> -g          # semua skill di repo
skillshare install <url-repo> -g -s nama  # satu skill saja
skillshare sync                           # tautkan ke target OpenCode
skillshare list -g                        # verifikasi
```

Untuk satu skill di dalam repo, pakai URL subfolder, misalnya
`https://github.com/owner/repo/tree/main/.claude/skills/nama-skill`.
Repo `ui-ux-pro-max-skill` juga menyediakan skill lain (`design`, `brand`,
`design-system`, `ui-styling`, `slides`, `banner-design`).

### 8.2 Memperbarui

```powershell
skillshare update ui-ux-pro-max -g   # ambil versi terbaru dari sumber
skillshare sync
```

Panel *skillshare* di Herdr menampilkan daftar skill, status sinkron, tombol
**Install**, dan **Update**; sumbernya `skillshare list/diff/status --json`.

### 8.3 Catatan Windows

- CLI skillshare di mesin ini ada di `%USERPROFILE%\.local\bin\skillshare.exe`
  (folder itu sudah masuk `PATH` yang dipakai mod skillshare).
- Mod `mods/skillshare/main.js` di `%USERPROFILE%\.config\herdr-app` dipatch agar
  folder sementara `mktemp -d` diterjemahkan lewat `cygpath -w`; tanpa patch,
  `readTextFile` tidak bisa membaca path MSYS (`/tmp/...`) dan panel menunggu
  15 menit lalu menampilkan "skillshare could not be read". Patch hilang jika mod
  di-install ulang dari upstream.
- `SKILL.md` milik ui-ux-pro-max memakai `${HOME}/.config/opencode/skills/ui-ux-pro-max`
  sebagai akar script (aslinya `${CLAUDE_PLUGIN_ROOT}`), karena skill dipasang
  global untuk OpenCode. Perubahan ini ikut hilang bila skill di-update.

### 8.4 Superpowers (plugin OpenCode)

[Superpowers](https://github.com/obra/superpowers) dipasang sebagai **plugin**
OpenCode, bukan lewat skillshare, jadi ia tidak muncul di panel skillshare -
skill-nya didaftarkan plugin saat runtime dan terlihat di `skill` tool.

```powershell
opencode plugin add "superpowers@git+https://github.com/obra/superpowers.git"
opencode plugin list
opencode plugin check     # cek update
opencode plugin update    # ambil versi terbaru
```

Hasil: entri `"plugins": ["superpowers@git+..."]` di `~/.config/opencode/opencode.jsonc`
dan paketnya di-cache di `~/.cache/opencode/npm/git-superpowers-*`. Versi terpasang
saat ini `22f0b46` dan memuat 15 skill (brainstorming, systematic-debugging,
test-driven-development, writing-plans, subagent-driven-development, dst).

Kalau `opencode plugin add` gagal karena masalah git/cache di Windows, jalur
cadangan dari dokumen upstream: `npm install superpowers@git+... --prefix
"$HOME\.config\opencode"` lalu isi `plugins` dengan path absolut
`C:\Users\<user>\.config\opencode\node_modules\superpowers`.
