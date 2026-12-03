# PRD — SiRPS: Chatbot AI Jaringan Komputer

| | |
|---|---|
| Versi | 2.0 (hasil analisis ulang kode) |
| Tanggal | 4 November 2026 |
| Lingkup | `backend/backend` (Express API) + `frontend` (Android Kotlin/Compose) |
| Status | Backend berjalan dengan RAG multi-tahap; mobile masih 100% mock; integrasi belum dimulai |
| Pemilik | Tim Chatbot AI Jaringan Komputer |

Dokumen ini menggambarkan kondisi repo **apa adanya** setelah membaca kode, bukan
rencana ideal. Semua endpoint di bagian 5 benar-benar ada di kode. Usulan perubahan
ditandai eksplisit sebagai **"belum ada di kode"**.

> **Koreksi terhadap PRD v1.** PRD sebelumnya memakai path `chatbot-ai-backend/backend`
> dan `chatbot-ai-mobile`. Struktur sebenarnya adalah `backend/backend` dan `frontend`.
> PRD v1 juga menyebut RAG hanya "FTS + ILIKE"; kenyataannya ada pipeline bertingkat
> (intent detection, query expansion, FTS, keyword, exact phrase, slide lookup, ranking).
> Bagian 3.6 merangkum seluruh koreksi.

**Isi:** [Ringkasan](#1-ringkasan-eksekutif) ·
[Struktur repo](#2-struktur-repo) ·
[Tujuan](#3-tujuan-dan-non-tujuan) ·
[Kondisi saat ini](#4-kondisi-saat-ini) ·
[Arsitektur target](#5-arsitektur-integrasi-target) ·
[Kontrak API](#6-kontrak-api-yang-sudah-ada) ·
[Pemetaan](#7-pemetaan-data-dan-ui) ·
[Pekerjaan mobile](#8-pekerjaan-yang-dibutuhkan-di-mobile) ·
[Pekerjaan backend](#9-pekerjaan-backend-usulan) ·
[Rencana](#10-rencana-kerja-dan-acceptance) ·
[NFR](#11-non-functional-requirements) ·
[Risiko](#12-risiko) ·
[QA](#13-verifikasi-dan-qa) ·
[Keputusan](#14-keputusan-yang-diminta-dari-lead) ·
[Referensi](#15-referensi-kode) ·
[Addendum](#16-addendum--keputusan-lead-dan-backlog-sprint)

---

## 1. Ringkasan eksekutif

- **Backend** (Express 4 + PostgreSQL + Gemini/DeepSeek) sudah menyediakan auth JWT,
  sesi chat, riwayat, upload materi, topik dari RPS, upload RPS admin, health check,
  dan RAG. RAG bukan sekadar full-text search: ada deteksi intent, ekspansi kueri,
  empat strategi retrieval, penggabungan skor, dan pemformatan referensi per slide.
- **Mobile** (Kotlin 2.0.21 + Jetpack Compose) sudah punya seluruh layar dan alur UI,
  tetapi **belum punya** izin `INTERNET`, HTTP client, penyimpanan token, `BuildConfig`
  untuk base URL, atau satu pun panggilan API. Semua data berasal dari `MockData` dan
  `MockChatRepository`.
- **Inti pekerjaan integrasi ada di mobile**: menambah layer network + auth + mapping
  DTO, lalu mengganti sumber data mock. Backend hanya butuh perbaikan kecil dan
  keputusan produk (bagian 9).
- **Tidak ada blocker arsitektural** untuk MVP P0: auth, chat, riwayat, dan tampilan
  referensi bisa diselesaikan tanpa mengubah skema database. Perubahan skema baru
  dibutuhkan bila sitasi dipersistenkan (B7) atau idempotency ditambahkan (B8).
- **Temuan yang perlu segera ditangani**: upload RPS berpotensi gagal pada database
  baru karena `rps_documents.file_path` `NOT NULL` tetapi controller mengirim `null`
  (lihat 9.1 B0). Log debug juga masih mencetak `req.user`.

---

## 2. Struktur repo

```
chatbot-apps/
├── PRD.md                     # dokumen ini
├── backend/
│   └── backend/               # Express API (bukan backend/ langsung)
│       ├── api/index.js       # entry serverless Vercel
│       ├── src/
│       │   ├── index.js       # app Express + route + 404/error handler
│       │   ├── routes/        # auth, chat, material, topics, admin, system
│       │   ├── controllers/
│       │   ├── services/      # RAG, provider AI (Gemini/DeepSeek), retrieval, ekstraksi dokumen
│       │   ├── repositories/
│       │   ├── middleware/
│       │   ├── config/        # database, migrate, upload, cors, rag, gemini
│       │   ├── constants/     # prompt SiRPS, role
│       │   └── utils/
│       ├── uploads/           # sisa file lama; di-ignore git, kode tidak menulis ke disk
│       ├── .env.example
│       └── vercel.json
└── frontend/                  # Android app
    ├── README.md
    ├── app/src/main/java/com/chatbotai/mobile/
    │   ├── data/              # ChatRepository, MockChatRepository, MockData, model/
    │   └── ui/                # NetbotApp, AppViewModel, layar, komponen, tema
    ├── design/figma/          # referensi desain (PNG)
    └── gradle/libs.versions.toml
```

Catatan:

- `backend/backend/uploads/` masih berisi PDF/PPTX lama, tetapi kode **memakai
  `multer.memoryStorage()`** dan tidak menulis file ke disk. Folder itu di-ignore git.
- `backend/backend/.env` ada di mesin ini dan **tidak boleh** di-commit.
- Repo ini belum diinisialisasi sebagai git repository saat PRD ditulis.

---

## 3. Tujuan dan non-tujuan

### Tujuan MVP (P0)

1. Register dan login memakai API nyata; token disimpan dan dipakai di setiap request.
2. Chat nyata: pesan user terkirim, balasan AI tampil, sesi tersimpan di backend.
3. Riwayat chat diambil dari backend; membuka riwayat memuat pesan aslinya.
4. Referensi sumber (`references`) dan `source` dari response ditampilkan di UI.
5. Error 401/429/5xx dan kondisi offline ditangani dengan state yang jelas.
6. Base URL dapat dikonfigurasi per build (emulator, device fisik, staging).

### P1 (setelah MVP stabil)

- Upload materi ke sesi aktif, daftar materi per sesi, hapus materi.
- Judul sesi dan preview di sidebar/history diambil dari backend.
- Edit profil memakai API (butuh endpoint baru).

### P2 (belum masuk v1)

- ~~Streaming token-per-token (SSE)~~ **selesai** (`POST /api/chat/stream`).
- Pencarian global, notifikasi, reset password, ganti bahasa.
- Pemilih topik/RPS di chat (backend sudah menerima `topicId`, UI belum ada).

### Non-tujuan

- Mengubah prompt atau strategi retrieval. Pemilihan provider/model AI lewat env
  (`AI_PROVIDER`, `DEEPSEEK_MODEL`, `GEMINI_MODEL`) sudah didukung.
- Multi-tenant, kuota berbayar, atau analitik produk.
- Dukungan iOS.

---

## 4. Kondisi saat ini

### 4.1 Backend

| Aspek | Fakta |
|---|---|
| Runtime | Node.js + Express 4, entry `src/index.js` |
| Database | PostgreSQL via `pg` (`src/config/database.js`); `ssl` **selalu aktif** |
| Auth | JWT `Bearer`, expiry 7 hari, role `student`/`admin` |
| AI | Provider dipilih lewat `AI_PROVIDER`: `gemini` (default) atau `deepseek`. Layer dipusatkan di `src/services/ai/` (facade + `providerRegistry.js`); `ragService` dan controller tidak berubah |
| Model | Gemini default `gemini-3.8-flash`, rotasi multi-key (`GEMINI_API_KEY_1..n`); DeepSeek default `deepseek-flash` (alternatif `deepseek-v4-pro`), satu `DEEPSEEK_API_KEY` |
| RAG | Intent detection + FTS + ILIKE + exact phrase + slide lookup + ranking; provider `vector` masih stub |
| Upload materi | `multer` memoryStorage, max 10 MB, PDF/DOCX/PPTX |
| Upload RPS | `multer` memoryStorage, hanya PDF, max 20 MB, admin-only |
| Deploy | Vercel serverless lewat `api/index.js` + `vercel.json`; `app.listen` dilewati saat `VERCEL=1` |
| Test | Backend: `node:test` (`npm test`, tanpa network/DB). Android: unit test `ChatViewModel`. Belum ada CI |
| Dokumentasi | Belum ada README backend |
| Dependency tak terpakai | `@anthropic-ai/sdk` terpasang tetapi tidak diimpor di `src/` |

Struktur: `routes/` → `controllers/` → `services/` → `repositories/` → `config/`.

Log diagnostik masih aktif:

- `src/index.js`: middleware `[DIAG]` mencetak method + URL setiap request, dan seluruh
  daftar route saat boot.
- `src/routes/admin.js` dan `src/controllers/adminController.js`: mencetak status header
  Authorization, `req.user`, dan hasil query RPS.
- `src/services/retrieval/retrievalLogger.js` dan `rpsTopicService.js` mencetak detail
  retrieval/parsing.

#### Pipeline jawaban (perilaku aktual)

```
POST /api/chat
  → simpan pesan user
  → auto-title sesi bila masih "Chat Baru" (sekali, maks 50 karakter)
  → ambil 10 pesan terakhir sebagai history
  → bila topicId: tambahkan konteks RPS internal ke pertanyaan
  → generateAnswer()
       → ambil extracted_text RPS terbaru
       → detectQuestionIntent()
            sapaan/terima kasih/konfirmasi → fallback (tanpa RAG)
       → hitung materi di sesi
       → intent material_question + ada materi:
            retrieval.searchRelevantChunks(query, { conversationId, intent })
            → ada chunk → provider AI aktif RAG → source="material" + references
            → tidak ada chunk → MATERIAL_NOT_FOUND_REPLY, source="fallback"
       → tanpa materi / intent general → provider AI aktif fallback (RPS tetap di-inject)
  → simpan balasan bot
  → response { reply, source, sessionTitle, materialsUsed?, references }
```

Penting: **RPS terbaru selalu di-inject** ke prompt provider AI aktif sebagai konteks utama,
baik mode RAG maupun fallback. Retrieval hanya mencari di `conversation_id` yang
sama, jadi materi dari sesi lain tidak pernah dipakai.

#### Retrieval (aktual)

- `preprocessQuery()`: deteksi nomor slide, kata kunci, frasa, sinonim, ekspansi topik.
- Strategi: `searchBySlideNumber`, `searchFullText` (Indonesian + simple), `searchKeywords`
  (ILIKE), `searchExactPhrases` (ILIKE + boost).
- `rankChunks()`: boost untuk kecocokan slide, frasa, kata kunci, judul slide; penalti
  untuk pengantar generik saat kueri spesifik.
- Kueri perbandingan "OSI vs TCP/IP" punya jalur ekspansi khusus.
- `buildReferences()` mengelompokkan per materi dan memformat rentang slide
  (contoh: `Modul 3 - Subnetting — Slide 4–5`).
- `source="material"` hanya bila balasan provider AI aktif bukan kalimat "tidak ditemukan".

#### Pemrosesan materi

- PDF: satu halaman = satu segmen/chunk (dengan nomor halaman).
- PPTX: satu slide = satu segmen/chunk (dengan nomor dan judul slide).
- DOCX: teks penuh dipecah 1000 karakter, overlap 200.
- `.doc` dan `.ppt` lama **ditolak** dengan pesan agar convert ke `.docx`/`.pptx`.
- `POST /api/materials/rechunk` memproses ulang **semua** materi di database dan hanya
  butuh login, **tidak** dibatasi admin.

#### RPS dan topik

- Admin upload RPS → teks diekstrak → `rps_documents` → parsing topik
  **fire-and-forget** setelah response.
- Parser topik mencoba tiga format berurutan: format lama (`N. Materi ...`),
  **tabel mingguan `Mg Ke-`** (paling akurat untuk pemetaan pertemuan → Sub-CPMK),
  lalu format `Rancangan Interaksi Dosen-Mahasiswa`.
- RPS yang sudah ada di repo dapat dimasukkan tanpa UI admin lewat
  `backend/backend/scripts/ingest-rps.js` (memakai pipeline ekstraksi yang sama).
- Bila parsing menghasilkan minimal satu topik valid, seluruh isi `rps_topics`
  dihapus lalu diisi ulang. Bila nol topik valid, data lama **tidak** dihapus dan
  tidak ada error ke client.
- `GET /api/topics` publik dan mengembalikan array langsung.

#### RPS sebagai basis pengetahuan (grounding)

- **Mahasiswa tidak mengunggah RPS.** RPS dikelola sistem/admin dan menjadi
  satu-satunya acuan jawaban.
- `rpsContextService` membangun blok konteks berisi identitas mata kuliah, daftar
  CPMK, daftar Sub-CPMK, ringkasan rencana pertemuan, dan isi RPS lengkap. Blok ini
  disuntikkan ke **setiap** panggilan provider (Gemini & DeepSeek), di-cache per isi
  RPS agar tidak di-parse ulang tiap pesan.
- Prompt (`src/constants/prompts.js`) mewajibkan AI: menjawab hanya topik yang ada
  di RPS, menolak pertanyaan di luar cakupan dan mengarahkannya ke topik RPS
  terdekat, serta mengaitkan setiap penjelasan dengan Sub-CPMK/CPMK.
- Materi yang diunggah mahasiswa (jika ada) hanya pendukung; jika bertentangan
  dengan RPS, RPS yang menang.

### 4.2 Mobile

| Aspek | Fakta |
|---|---|
| Stack | Kotlin 2.0.21, Compose BOM 2024.10.01, Material 3, Navigation Compose |
| SDK | minSdk 24, compile/target 35, AGP 8.6.0, Java 17 target, Gradle JDK 21 |
| Networking | **Tidak ada** Retrofit/OkHttp/Ktor di `gradle/libs.versions.toml` |
| Izin | `AndroidManifest.xml` **tidak punya** `android.permission.INTERNET` |
| Build config | `buildConfig` tidak aktif; tidak ada `API_BASE_URL` |
| Auth | Login/Register hanya navigasi; kredensial demo terisi otomatis |
| State | `AppViewModel` memegang `MockData`; `ChatViewModel` memakai `MockChatRepository` |
| Penyimpanan | Tidak ada DataStore/SharedPreferences untuk token |
| Test | Tidak ada folder `test`/`androidTest` |

Layar yang sudah ada: Splash, Onboarding, Login, Register, Forgot Password, Chat,
History, Search, Materials, Material Detail, Profile, Edit Profile, Settings,
Notifications.

Perilaku mock yang harus diganti:

- `data/MockChatRepository.kt` — balasan palsu, di-emit per blok dengan `delay(380)`.
  Prompt mengandung "offline" sengaja melempar `IOException`.
- `data/MockData.kt` — conversations, materials, notifications, searchHits, suggestions.
- `ui/AppViewModel.kt` — pemegang seluruh data mock; profil "Alex Morgan", semua
  perubahan settings/profil hanya di memori.
- `ui/chat/ChatViewModel.kt` — `delay(1300)` sebelum memanggil repository dan
  `delay(900)` saat membuka sesi lama.
- `ui/auth/LoginScreen.kt` — default `alex.morgan@example.com` / `netbot12345`.
- `ui/NetbotApp.kt` — Splash selalu ke Onboarding; Login/Register langsung ke Chat;
  Logout hanya membersihkan stack navigasi.
- `ui/components/SourceDisclosure.kt` — label "View RPS Source" dan teks
  "Source unavailable · No RPS uploaded" hardcoded; tombol Upload RPS hanya toast.
- `ui/materials/MaterialsScreen.kt` — panduan statis "General networking guides,
  not RPS materials."

### 4.3 Matriks kesiapan

| Kapabilitas | Backend | Mobile | Gap utama |
|---|---|---|---|
| Register / login | Siap | UI saja | Network + token store |
| Validasi sesi saat buka app | Siap (`/auth/me`) | Belum | Splash harus cek token |
| Kirim pesan | Siap (non-streaming + SSE) | Nyata (streaming) | — |
| Riwayat sesi | Siap | Mock | Ganti `AppViewModel.conversations` |
| Buka sesi lama | Siap | Mock + delay 900 ms | Mapping pesan |
| Referensi sumber | Siap di response | Hardcoded "Unavailable" | Model + UI baru |
| Daftar materi | Siap per sesi | Nyata (daftar materi RPS + detail) | — |
| Upload materi | Siap | Nyata di composer chat (maks. 2 file + 2 gambar per akun) | — |
| Topik/RPS | Siap (baca + upload admin) | Belum | Keputusan scope |
| Pencarian | Siap (`GET /api/chats/search`) | UI nyata | — |
| Notifikasi | Siap | Nyata (daftar, tandai dibaca) | — |
| Edit profil | Tidak ada endpoint update | Mock | P1 |
| Streaming | Siap (`POST /api/chat/stream`, SSE) | Nyata | — |

### 4.4 Koreksi dan temuan dari analisis ulang

| # | Temuan | Dampak |
|---|---|---|
| T1 | Path repo sebenarnya `backend/backend` dan `frontend`, bukan `chatbot-ai-backend/backend` + `chatbot-ai-mobile` | Dokumentasi dan perintah `cd` di PRD v1 salah |
| T2 | RAG sudah multi-tahap (intent, expansion, 4 strategi, ranking), bukan hanya FTS + ILIKE | Estimasi pekerjaan dan ekspektasi kualitas jawaban berubah |
| T3 | RPS terbaru di-inject ke **semua** panggilan provider AI, termasuk fallback | Token prompt lebih besar; perilaku jawaban dipengaruhi RPS |
| T4 | `rps_documents.file_path` `NOT NULL` di migrasi, tetapi `adminController` mengirim `file_path: null` | Upload RPS berpotensi `500` pada database baru (lihat 9.1 B0) |
| T5 | `validateAiConfig()` hanya memvalidasi provider yang aktif saat startup | Key provider non-aktif tidak dicek; pastikan `AI_PROVIDER` dan key provider tersebut konsisten |
| T6 | `JWT_SECRET` tidak divalidasi saat startup | Login bisa gagal dengan error 500 yang tidak jelas |
| T7 | `@anthropic-ai/sdk` terpasang tetapi tidak dipakai | Dependency membengkak; tidak ada fallback provider |
| T8 | `uploads/` masih berisi file lama meski kode memoryStorage | Jangan anggap file di folder itu dipakai; sudah di-ignore |
| T9 | `POST /api/materials/rechunk` bisa dipanggil user biasa | Risiko beban database |
| T10 | `GET /api/chats` tidak punya `preview`/`last_message` | Sidebar butuh N+1 fetch atau data turunan client |
| T11 | `source`/`references` tidak disimpan di `chat_messages` | Sesi lama kehilangan sitasi |
| T12 | Retry chat menduplikasi pesan user | Riwayat dan konteks AI bisa bias |
| T13 | Parser topik RPS hanya cocok untuk format tertentu | Upload RPS format lain bisa menghasilkan nol topik |
| T14 | `GET /api/materials` mewajibkan `conversationId` | Layar Materials butuh sesi aktif atau empty state |
| T15 | Tidak ada test/CI di kedua sisi | Regresi hanya terdeteksi lewat QA manual |

---

## 5. Arsitektur integrasi target

```
Compose Screen
   ↓ collectAsStateWithLifecycle
ViewModel (ChatViewModel / AppViewModel / AuthViewModel baru)
   ↓
Repository (ChatRepository, AuthRepository, MaterialRepository)
   ↓
ApiClient (OkHttp + Retrofit/Ktor + Auth Interceptor)
   ↓ HTTPS + Bearer JWT
Express API  →  PostgreSQL
             →  Provider AI aktif: Gemini/DeepSeek (RPS + retrieval)
```

Prinsip:

- ViewModel tidak boleh tahu DTO backend; mapping dilakukan di `data/remote/mapper`.
- `AuthInterceptor` menambahkan header dan meneruskan 401 ke `SessionManager`.
- Satu sumber kebenaran untuk `sessionId` chat aktif dan token.
- Semua timestamp backend (ISO 8601) diformat di layer UI, bukan disimpan sebagai
  string siap tampil.

---

## 6. Kontrak API yang sudah ada

### 6.1 Konvensi

- Base path: `/api`. Semua response JSON.
- Auth: header `Authorization: Bearer <token>`. Token berlaku **7 hari**, tanpa refresh.
- Error: `{ "message": "..." }`. Beberapa endpoint sukses memakai wrapper `success`.
- ID berupa **integer** (Postgres serial), bukan UUID.
- Body JSON memakai `snake_case` untuk chat (`session_id`) dan `camelCase` untuk
  parameter materi (`conversationId`). Ini tidak konsisten dan harus diikuti apa adanya.
- Tidak ada pagination, versioning, atau rate limit.
- CORS tidak relevan untuk native Android (tanpa header `Origin`), tetapi backend
  mengizinkan `localhost:3000`, `localhost:5173`, `*.vercel.app`, `FRONTEND_URL`, dan
  header `ngrok-skip-browser-warning`.

### 6.2 Daftar endpoint

| Method | Path | Auth | Role | Fungsi |
|---|---|---|---|---|
| GET | `/ping` | — | — | Cek server |
| GET | `/api/health` | — | — | Health + uptime |
| GET | `/health` | — | — | Redirect ke `/api/health` |
| POST | `/api/auth/register` | — | — | Daftar (selalu `student`) |
| POST | `/api/auth/login` | — | — | Login, dapat token |
| GET | `/api/auth/me` | ✔ | any | Profil user dari token |
| PATCH | `/api/auth/me` | ✔ | any | Perbarui nama/email user |
| POST | `/api/chats/new` | ✔ | any | Buat sesi baru |
| GET | `/api/chats` | ✔ | any | Daftar sesi user (+ `last_message`, `last_sender`) |
| GET | `/api/chats/search?q=` | ✔ | any | Cari pesan milik user (min. 2 karakter) |
| GET | `/api/chats/:id` | ✔ | any | Pesan satu sesi (+ `source`, `references`) |
| DELETE | `/api/chats/:id` | ✔ | any | Hapus sesi + cascade |
| POST | `/api/chat` | ✔ | any | Kirim pesan, dapat balasan AI (non-streaming) |
| POST | `/api/chat/stream` | ✔ | any | Versi SSE: `delta` bertahap lalu `done` |
| POST | `/api/materials/upload` | ✔ | any | Upload file materi (multipart) |
| POST | `/api/materials/upload-image` | ✔ | any | Upload gambar (dibaca via AI vision) |
| GET | `/api/materials?conversationId=` | ✔ | any | Daftar materi per sesi |
| GET | `/api/materials/:id` | ✔ | any | Detail materi + teks penuh |
| DELETE | `/api/materials/:id` | ✔ | any | Hapus materi |
| POST | `/api/materials/rechunk` | ✔ | any | Rebuild chunk semua materi |
| GET | `/api/topics` | — | — | Daftar topik (id + title) |
| GET | `/api/topics/:id` | — | — | Detail topik |
| GET | `/api/system/ai-status` | ✔ | any | Status provider AI aktif |
| GET | `/api/notifications` | ✔ | any | Daftar notifikasi user + jumlah belum dibaca |
| PATCH | `/api/notifications/:id/read` | ✔ | any | Tandai satu notifikasi dibaca |
| POST | `/api/notifications/read-all` | ✔ | any | Tandai semua notifikasi dibaca |
| GET | `/api/admin/rps/latest` | ✔ | admin | Metadata RPS terakhir |
| POST | `/api/admin/upload-rps` | ✔ | admin | Upload RPS PDF |

### 6.3 Auth

**POST `/api/auth/register`**

```json
{ "name": "Alex Morgan", "email": "alex@example.com", "password": "min6char" }
```

- `201` → `{ "message": "Registrasi berhasil", "token": "<jwt>", "user": { "id": 1, "name": "...", "email": "...", "role": "student" } }`
- `400` field kosong / password < 6 karakter, `409` email sudah terdaftar.

**POST `/api/auth/login`**

```json
{ "email": "alex@example.com", "password": "min6char" }
```

- `200` → `{ "message": "Login berhasil", "token": "<jwt>", "user": { "id", "name", "email", "role" } }`
- `401` → `{ "message": "Email atau password salah" }`.

**PATCH `/api/auth/me`**

```json
{ "name": "Nama Baru", "email": "baru@example.com" }
```

- `200` → `{ "message": "Profil berhasil diperbarui", "user": { "id", "name", "email", "role" } }`
- `400` nama kosong/terlalu panjang atau format email tidak valid, `409` email sudah dipakai akun lain.

**GET `/api/auth/me`** → `{ "user": { "id", "name", "email", "role", "created_at" } }`

Tidak ada endpoint logout, refresh token, ganti password, atau update profil. Logout
cukup menghapus token di client. Akun admin **tidak bisa dibuat lewat API**; role
harus diubah manual di database.

### 6.4 Chat dan sesi

**POST `/api/chats/new`** → `201`

```json
{ "session": { "id": 12, "user_id": 1, "title": "Chat Baru", "created_at": "...", "updated_at": "..." } }
```

**GET `/api/chats`** → `{ "sessions": [ { "id", "title", "created_at", "updated_at" } ] }`

Diurutkan `updated_at DESC`. **Tidak ada `preview` atau jumlah pesan.**

**GET `/api/chats/:id`** → `{ "messages": [ { "id", "sender", "message", "created_at" } ] }`

`sender` hanya `"user"` atau `"bot"`, urut `created_at ASC`. `404` bila sesi bukan
milik user. ID non-angka → `400`.

**DELETE `/api/chats/:id`** → `{ "message": "Chat berhasil dihapus" }`. Pesan dan materi
terhapus via cascade.

**POST `/api/chat`**

```json
{ "session_id": 12, "message": "Apa itu subnetting?", "topicId": 3 }
```

`topicId` opsional. Bila diisi, backend mengambil detail topik dan menambahkan konteks
RPS internal (judul topik, pertemuan, CPMK/Sub-CPMK) ke pertanyaan; konteks ini tidak
dikembalikan ke client.

Response `200`:

```json
{
  "reply": "## Subnetting singkat\n...",
  "source": "material",
  "sessionTitle": "Apa itu subnetting",
  "materialsUsed": ["Modul 3 - Subnetting"],
  "references": [
    {
      "materialTitle": "Modul 3 - Subnetting",
      "slideNumbers": [4, 5],
      "displayLabel": "Modul 3 - Subnetting — Slide 4–5"
    }
  ]
}
```

- `source` ∈ `"material"` | `"fallback"`.
- `materialsUsed` hanya ada bila `source = "material"`.
- `references` selalu array (bisa kosong). Tiap item berisi `materialTitle`,
  `displayLabel` (siap tampil), dan `slideNumbers` bila ada.
- `400` bila `session_id`/`message` kosong, `404` bila sesi tidak ditemukan,
  `401` token invalid, `502`/`503` bila provider AI gagal (Gemini: semua key cooldown).

Perilaku penting:

1. Pesan user **disimpan sebelum** AI dipanggil. Jika AI gagal, pesan user tetap ada
   di database.
2. Judul sesi otomatis diganti dari pesan pertama (maks. 50 karakter + `...`), sekali
   saja, dan tetap disimpan walau AI gagal.
3. Konteks yang dikirim ke provider AI aktif adalah **10 pesan terakhir** sesi tersebut.
4. RPS terbaru di-inject ke prompt; retrieval hanya pada sesi yang sama.
5. `source`/`references` **disimpan** di `chat_messages` (kolom `source` dan
   `"references"` JSONB), sehingga sitasi tetap tampil saat sesi dibuka ulang.
   Pesan lama sebelum migrasi tetap tanpa sitasi.
6. Streaming tersedia lewat `POST /api/chat/stream` (SSE): event `delta`, lalu `done`.
7. Idempotency: retry dengan `client_message_id` yang sama tidak membuat pesan ganda.

**GET `/api/chats/search`**

Query: `q` (wajib, 2–200 karakter), `limit` (default 20, maks 50), `offset` (default 0).

```json
{
  "query": "subnet",
  "total": 2,
  "results": [
    { "messageId": 10, "sessionId": 3, "sessionTitle": "Subnetting", "sender": "bot", "snippet": "…", "createdAt": "2026-12-03T00:00:00.000Z" }
  ]
}
```

- Hanya pesan dari sesi milik user; wildcard `%`, `_`, `\` di-escape.
- `400` bila `q` kurang dari 2 atau lebih dari 200 karakter.
- `snippet` dipotong ±180 karakter di sekitar kecocokan.

**POST `/api/chat/stream`** — `text/event-stream`

Body sama dengan `POST /api/chat`. Respons berisi baris `data: <json>`:

```text
data: {"type":"delta","text":"Pertemuan 12 "}
data: {"type":"delta","text":"membahas ..."}
data: {"type":"done","reply":"...","source":"fallback","sessionTitle":"...","references":[]}
```

- Error di tengah stream: `{ "type": "error", "statusCode": 503, "message": "..." }`.
- Balasan final tetap disimpan ke `chat_messages` (termasuk `source`/`references`).
- Replay `client_message_id` mengirim satu event `done` tanpa `delta`.

### 6.5 Materi

**POST `/api/materials/upload`** — `multipart/form-data`

| Field | Wajib | Keterangan |
|---|---|---|
| `file` | ✔ | `.pdf`, `.docx`, `.pptx`, max 10 MB; `.doc`/`.ppt` ditolak |
| `title` | — | Default dari nama file |
| `conversationId` | — | Bila kosong, backend membuat sesi baru `"Chat Baru"` |

`201`:

```json
{
  "success": true,
  "material": { "id": 7, "title": "...", "filename": "...", "file_type": "pdf", "file_path": null, "conversation_id": 12, "uploaded_at": "...", "created_at": "..." },
  "conversationId": 12,
  "charactersExtracted": 8123,
  "chunksCreated": 24
}
```

- `429` bila batas upload **per akun** tercapai: maksimal **2 file** (PDF/DOCX/PPTX)
  dan terpisah **2 gambar** (JPG/PNG/WEBP/GIF). Pesan error menyebut kategori yang habis.
- `404` bila `conversationId` bukan milik user.
- `400` untuk format tidak didukung, file tanpa teks, atau `.doc`/`.ppt` lama.

**POST `/api/materials/upload-image`** — `multipart/form-data`

Field sama (`file`, `title`, `conversationId`), tetapi hanya menerima gambar
(JPG/PNG/WEBP/GIF, maks 10 MB). Backend memakai AI vision untuk mengekstrak teks
dan deskripsi gambar, lalu menyimpannya sebagai materi (`file_type: "image"`) agar
ikut pipeline RAG. Respons sama dengan upload file. Batas: **2 gambar per akun**.

Catatan: bila `conversationId` kosong, sesi baru `"Chat Baru"` langsung dibuat dan
akan muncul di `GET /api/chats` walau belum ada pesan. UI sebaiknya selalu mengirim
`conversationId` atau langsung membuka sesi hasil upload.

**GET `/api/materials?conversationId=12`** → `{ "materials": [...] }`

`conversationId` **wajib**; tanpa itu → `400`. Setiap baris berisi `id`, `title`,
`filename`, `file_path`, `file_type`, `content_length`, `chunk_count`,
`conversation_id`, `uploaded_at`, `created_at`, `updated_at`.

**GET `/api/materials/:id`** → `{ "material": { ...termasuk "content": "<teks penuh>" } }`

**POST `/api/materials/rechunk`** — tanpa body; memproses ulang **semua** materi di
database. Endpoint ini hanya butuh login, **tidak** dibatasi admin.

### 6.6 Topik dan RPS

- `GET /api/topics` → **array langsung**
  `[ { "id": 1, "title": "Komunikasi Data · Jaringan Komputer", "meeting_number": 12, "sub_cpmk": "Sub-CPMK 7: ..." } ]`
  Dipakai pemilih topik di aplikasi; `id` dikirim balik sebagai `topicId` pada `POST /api/chat`.
- `GET /api/topics/:id` → objek langsung `{ "id", "title", "meeting_number", "sub_cpmk", "cpmk", "references", "created_at" }`
- `GET /api/admin/rps/latest` → `{ "document": null }` atau `{ "document": { "id", "original_name", "created_at" } }`
- `POST /api/admin/upload-rps` — multipart field **`rpsFile`**, hanya PDF, max 20 MB.
  `201` → `{ "message": "RPS berhasil diupload.", "document": { ... } }`.
  Parsing topik berjalan fire-and-forget setelah response.
- Parser topik menghapus seluruh `rps_topics` lalu mengisi ulang dari RPS terbaru.

### 6.7 Status dan kesehatan

- `GET /api/health` → `{ "status": "OK", "message", "uptime", "timestamp" }`
- `GET /ping` → `{ "ok": true, "from": "express", "time" }`
- `GET /api/system/ai-status` → `{ "provider", "model", "totalKeys", "available", "unavailable", "currentKey" }`
  (`provider` = `gemini`/`deepseek`; `currentKey` adalah ID key terakhir yang dipakai,
  bukan isi key. Untuk DeepSeek `totalKeys` selalu `1` karena tidak ada rotasi multi-key).

### 6.8 Notifikasi

- `GET /api/notifications?limit=50` →
  `{ "notifications": [ { "id", "type", "title", "body", "data", "is_read", "created_at" } ], "unread": 2 }`
- `PATCH /api/notifications/:id/read` → `{ "message", "id" }` (idempoten).
- `POST /api/notifications/read-all` → `{ "message", "updated": 2 }`.
- Notifikasi dibuat otomatis (best effort, tidak menggagalkan alur utama):
  - `welcome` saat registrasi,
  - `material` setelah materi berhasil diproses,
  - `rps` untuk semua user saat admin mengunggah RPS baru.
- `type` menentukan ikon di aplikasi (`material`, `rps`, `welcome`).

---

## 7. Pemetaan data dan UI

### 7.1 Model

| Mobile sekarang | Backend | Tindakan |
|---|---|---|
| `Conversation.id: String` (UUID) | `id: number` | Ubah ke `Long`/`Int`; UUID hanya untuk pesan optimistis |
| `Conversation.title` | `title` | Langsung |
| `Conversation.preview` | `last_message` (maks 160 char) | Sudah tersedia |
| `Conversation.time` | `updated_at` | Format di UI (mis. `10:24` / `Yesterday`) |
| `Conversation.group` | `updated_at` | Hitung "Today"/"Yesterday"/tanggal di UI |
| `Conversation.thread` | `GET /chats/:id` | Load saat dibuka, bukan disimpan di list |
| `ChatMessage.id` | `id: number` | Ubah tipe; pesan optimistis pakai ID sementara |
| `ChatMessage.role` | `sender`: `user` / `bot` | Map ke `MessageRole` |
| `ChatMessage.text` | `message` | Langsung |
| `ChatMessage.isStreaming/failed` | — | Tetap state lokal UI |
| (belum ada) | `sessionTitle`, `source`, `materialsUsed`, `references` | Tambah ke model/state |
| `Material` (panduan kurasi) | `materials` (dokumen upload) | Keputusan produk, lihat 7.4 |
| `UserProfile.name/email` | `user.name/email` | Langsung |
| `UserProfile.focus` | tidak ada | Simpan lokal atau hapus dari UI |
| `AppNotification` | tidak ada | P2 |
| `SearchHit` | tidak ada | P2 |

### 7.2 Alur chat

1. User kirim pesan → tambahkan bubble user optimistis.
2. Jika belum ada `sessionId`: `POST /api/chats/new`, simpan `session.id`.
3. `POST /api/chat` dengan `session_id`, `message`, dan `topicId` bila ada.
4. Tampilkan indikator "thinking"; **hapus delay 1300 ms buatan** di
   `ChatViewModel.requestReply()` karena latensi sekarang berasal dari network.
5. Setelah response: isi bubble assistant, perbarui judul dari `sessionTitle`, simpan
   `source` + `references` pada pesan tersebut, refresh daftar sesi bila perlu.
6. `stopGenerating()` membatalkan request di client. Backend tetap menyelesaikan
   generate dan menyimpan balasan; saat sesi dibuka lagi, balasan akan muncul.
7. `retry()` mengirim ulang teks yang sama → **risiko duplikat pesan user di DB**
   (lihat keputusan #7).

Karena backend tidak streaming, `ChatRepository.reply()` sebaiknya diubah menjadi
`suspend fun reply(...): AssistantReply` (atau `Flow` yang mengemit satu item).
Memecah balasan jadi beberapa chunk di client hanya kosmetik dan tidak disarankan
untuk MVP.

### 7.3 Alur auth dan startup

1. Splash membaca token dari storage.
2. Ada token → `GET /api/auth/me`.
   - `200` → Chat.
   - `401` → hapus token → Login.
   - Gagal jaringan/5xx → tampilkan retry; **jangan** hapus token.
3. Tidak ada token → Onboarding (perilaku sekarang).
4. Login/Register memanggil API, menyimpan token + user, lalu `clearStackTo(Chat)`.
5. Logout di Settings menghapus token dan kembali ke Login.
6. Interceptor global: response `401` → hapus token → arahkan ke Login sekali
   (hindari loop redirect).

### 7.4 Materi dan RPS

Backend membedakan dua hal yang saat ini tercampur di UI:

- **Materi mahasiswa** — file yang di-upload ke satu sesi, dipakai RAG untuk sesi itu.
- **RPS** — dokumen kurikulum yang hanya bisa di-upload **admin**, dipakai sebagai
  konteks semua chat.

Keputusan (sudah diterapkan):
- `MaterialsScreen` hanya menampilkan **materi dari RPS** (daftar pertemuan + penjelasan
  singkat) dan membuka layar **Panduan belajar** dengan tombol "Jelaskan dengan SiRPS".
- Tidak ada upload maupun pemilih topik di layar chat/materi; topik dipilih dari
  daftar RPS di Materials.
- Upload file/gambar dilakukan dari **composer chat** (ikon +), maksimal **2 file
  dan 2 gambar per akun**. Gambar diekstrak teks/deskripsinya lewat AI vision lalu
  disimpan sebagai materi agar ikut pipeline RAG.

---

## 8. Pekerjaan yang dibutuhkan di mobile

### 8.1 Fondasi

| # | Pekerjaan | File yang disentuh |
|---|---|---|
| M1 | Tambah `INTERNET` permission | `app/src/main/AndroidManifest.xml` |
| M2 | Izinkan HTTP hanya untuk debug (emulator/LAN) | `app/src/debug/AndroidManifest.xml` + `network_security_config.xml` |
| M3 | Tambah dependency HTTP + serialization | `gradle/libs.versions.toml`, `app/build.gradle.kts` |
| M4 | Aktifkan `buildConfig` dan `API_BASE_URL` per build type | `app/build.gradle.kts` |
| M5 | Buat `TokenStore` + `SessionManager` | `data/auth/` (baru) |
| M6 | Buat `ApiClient` + `AuthInterceptor` + mapping error | `data/remote/` (baru) |
| M7 | Buat `AuthViewModel` dan sambungkan Login/Register | `ui/auth/`, `ui/AppViewModel.kt` |
| M8 | Splash cek token, logout hapus token | `ui/splash/`, `ui/settings/`, `ui/NetbotApp.kt` |

Rekomendasi teknis: **Retrofit + OkHttp + kotlinx.serialization** (butuh plugin
`kotlinx-serialization`), atau Retrofit + Moshi. Belum ada di katalog versi; pilih
satu dan kunci versinya. Alternatif Ktor Client juga valid, tetapi menambah dua
konsep baru sekaligus.

Base URL:

- Emulator Android → `http://10.0.2.2:5000`
- Device fisik → `http://<IP-LAN>:5000` (satu jaringan) atau URL ngrok `https://...`
- Release → wajib HTTPS

Cleartext HTTP **hanya** diizinkan di build debug; jangan aktifkan
`usesCleartextTraffic` di manifest utama.

### 8.2 Chat

| # | Pekerjaan | Acceptance criteria |
|---|---|---|
| C1 | `RemoteChatRepository` memanggil `POST /api/chat` | Balasan nyata tampil; tidak ada `MockChatRepository` default |
| C2 | Buat sesi lazy via `POST /api/chats/new` | Sesi baru muncul di `GET /api/chats` setelah pesan pertama |
| C3 | Simpan `sessionId` di `ChatViewModel` | Kirim pesan kedua tidak membuat sesi baru |
| C4 | Perluas model pesan dengan `source`, `references`, `materialsUsed` | `SourceDisclosure` menampilkan `displayLabel` nyata |
| C5 | Tangani error per status | 401 → Login; 404 → buat sesi baru; 502/503 → kartu retry; offline → pesan koneksi |
| C6 | Hapus `delay(900)`/`delay(1300)` buatan | Indikator muncul hanya selama request berjalan |
| C7 | Batalkan request saat `stopGenerating` | UI berhenti; tidak crash; state konsisten |

### 8.3 Riwayat, materi, dan lain-lain

| # | Pekerjaan | Acceptance criteria |
|---|---|---|
| H1 | `AppViewModel.conversations` dari `GET /api/chats` | Sidebar & History menampilkan sesi nyata |
| H2 | Buka sesi → `GET /api/chats/:id` | Pesan lama tampil urut; tanpa data mock |
| H3 | Hapus sesi → `DELETE /api/chats/:id` | Sesi hilang dari list setelah sukses |
| H4 | Upload materi (P1) | File picker, progress, sukses → daftar materi refresh, 429 → pesan limit |
| H5 | Daftar materi (P1) | Hanya materi milik sesi aktif |
| H6 | Hapus materi (P1) | Konfirmasi, lalu list refresh |

Catatan: `GET /api/materials` mewajibkan `conversationId`, jadi layar Materials butuh
sesi aktif. Jika belum ada sesi, tampilkan empty state, bukan memanggil endpoint.

### 8.4 Yang tidak boleh diubah

- Struktur visual dan tema tidak perlu berubah untuk integrasi.
- `MockChatRepository` dan `MockData` sebaiknya dipertahankan untuk preview/test,
  tetapi tidak boleh menjadi default produksi.

---

## 9. Pekerjaan backend (usulan)

### 9.1 P0 — perbaikan sebelum integrasi selesai

| # | Usulan | Alasan | Effort |
|---|---|---|---|
| B0 | Perbaiki `rps_documents.file_path`: `ALTER TABLE ... DROP NOT NULL` dan sesuaikan `CREATE TABLE` untuk DB baru | Migrasi memakai `CREATE TABLE IF NOT EXISTS`, jadi DB lama tidak ikut berubah; controller mengirim `null` dan upload RPS berpotensi `500` di DB baru maupun lama | S |
| B1 | Hapus middleware `[DIAG]` dan log debug di `src/index.js` / `src/routes/admin.js` / `adminController` | Log setiap request & seluruh isi `req.user` tidak layak produksi | S |
| B2 | Batasi `POST /api/materials/rechunk` ke admin | Saat ini user biasa bisa memicu rechunk seluruh database | S |
| B3 | Pesan limit upload mengikuti env | `DAILY_LIMIT_MESSAGE` hardcoded "2 file" walau limit bisa diubah | S |
| B4 | Izinkan SSL database dimatikan lewat env | `ssl` selalu aktif; Postgres lokal tanpa SSL akan gagal konek | S |
| B5 | Panggil `validateAiConfig()` dan validasi `JWT_SECRET` saat **module load**, bukan hanya di callback `app.listen` | `app.listen` dilewati saat `VERCEL=1`; tanpa validasi, error baru muncul saat request pertama | S |

### 9.2 P1 — dibutuhkan untuk pengalaman penuh

| # | Usulan | Alasan |
|---|---|---|
| B6 | ~~Tambah `last_message`/`preview` di `GET /api/chats`~~ **Selesai** | Preview sesi tampil di History & Sidebar |
| B7 | ~~Simpan `source` + `references` per pesan bot~~ **Selesai** | Sitasi tetap tampil saat sesi dibuka ulang |
| B8 | Idempotency `client_message_id` pada `POST /api/chat` | Retry saat ini menduplikasi pesan user |
| B9 | `PATCH /api/auth/me` (nama, email, password) | Edit profil sekarang hanya lokal |
| B10 | Endpoint daftar materi lintas sesi | `GET /api/materials` tanpa `conversationId` saat ini `400` |
| B11 | Bungkus `GET /api/topics` dalam objek | Sekarang array langsung, beda dari endpoint lain |
| B12 | Rate limit login dan upload | Belum ada perlindungan brute force/abuse |

### 9.3 P2 — opsional

- SSE `POST /api/chat/stream` untuk streaming nyata.
- Endpoint pencarian (`/api/search`) dan notifikasi.
- Pagination sesi/pesan.
- Structured logging + request ID; hapus `console.log` retrieval yang verbose.
- Test otomatis (Jest + Supertest) dan CI.
- Hapus `@anthropic-ai/sdk` bila tidak dipakai; provider Gemini dan DeepSeek sudah
  terdaftar di `src/services/ai/providerRegistry.js`.

Catatan RPS: parsing topik berjalan fire-and-forget, sehingga setelah upload RPS
`GET /api/topics` bisa masih kosong selama beberapa saat. Mobile sebaiknya tidak
menganggapnya error.

---

## 10. Rencana kerja dan acceptance

Urutan ini tidak mengikat tanggal; lead dapat memetakan ke sprint.

### Fase 0 — Fondasi (blocking semua)

- Bekukan kontrak API (bagian 6) dan setujui keputusan bagian 14.
- M1–M6 selesai; `GET /api/health` bisa dipanggil dari emulator.
- Bersihkan log backend (B1), batasi rechunk (B2), perbaiki upload RPS (B0).
- **DoD:** aplikasi bisa memanggil health check tanpa mengubah UI.

### Fase 1 — Auth end-to-end

- M7, M8; hapus kredensial demo dari `LoginScreen`.
- Simpan token; validasi di Splash; logout.
- **DoD:** register → login → tutup app → buka lagi langsung masuk Chat;
  token invalid memaksa login ulang; logout menghapus sesi.

### Fase 2 — Chat nyata

- C1–C3, C6, C7.
- **DoD:** dua pesan berturut-turut masuk ke satu sesi; `GET /api/chats` menampilkan
  sesi tersebut; judul berubah dari `Chat Baru`; tidak ada balasan mock.

### Fase 3 — Riwayat dan referensi

- H1–H3, C4, C5.
- **DoD:** buka sesi lama menampilkan pesan asli; sitasi tampil untuk balasan baru;
  error 401/5xx tidak membuat app stuck.

### Fase 4 — Materi (P1, jika masuk scope)

- H4–H6, plus keputusan produk 7.4.
- **DoD:** upload PDF 1 file → muncul di daftar sesi; upload ke-3 di hari yang sama
  menampilkan pesan limit; chat berikutnya memakai materi tersebut (`source=material`).

### Fase 5 — Hardening

- Uji device fisik via LAN/ngrok, rotasi key Gemini (bila memakai Gemini), timeout
  DeepSeek (bila memakai DeepSeek), sesi dihapus dari device lain,
  upload > 10 MB, file `.doc` lama, jaringan putus.
- Uji upload RPS dan parsing topik pada database baru.
- Perbarui README frontend dan buat README backend.

---

## 11. Non-functional requirements

### Keamanan

- Token disimpan di penyimpanan privat app (DataStore + enkripsi, atau
  EncryptedSharedPreferences). Jangan di `SharedPreferences` biasa atau log.
- Tidak ada token/secret di repo. `.env` backend dan `local.properties` sudah
  di-ignore.
- Semua trafik release via HTTPS.
- 401 harus menghapus token, bukan menampilkan pesan generik berulang.
- Admin hanya dibuat manual di database; dokumentasikan cara promote.
- Risiko yang belum dimitigasi backend: tidak ada rate limit login, tidak ada
  validasi kekuatan password selain panjang 6, `rechunk` tidak admin-only, log
  debug mencetak `req.user`.

### Performa

- Chat non-streaming: response baru muncul setelah provider AI selesai. Gemini dapat
  melakukan hingga 3 kali continuation saat `MAX_TOKENS`; DeepSeek dibatasi
  `DEEPSEEK_TIMEOUT_MS` (default 60 detik) dan `DEEPSEEK_MAX_OUTPUT_TOKENS` (default
  1024). Siapkan timeout client minimal 60 detik dan indikator yang jujur.
- Konteks 10 pesan + RPS penuh + 3 chunk dapat memperlambat response; tidak ada batas
  ukuran RPS selain 20 MB saat upload.
- Tidak ada pagination; daftar sesi/pesan akan membesar. Untuk MVP dapat diterima,
  tetapi catat sebagai utang teknis.

### Keandalan

- Retry manual harus jelas: saat ini berpotensi menduplikasi pesan user.
- Pembatalan di client tidak membatalkan proses di server.
- Gemini multi-key: bila semua key cooldown, response `503` dengan pesan aman.
  DeepSeek memakai satu key tanpa rotasi, jadi key tidak valid atau kuota habis
  langsung memengaruhi semua chat.
- Upload diproses di memori; file 10 MB + serverless berarti batas memori platform
  perlu diperhatikan.

### Observability

- Backend memakai `console.log`; belum ada structured logging, request ID, atau
  metrics. Tidak ada crash reporting di mobile.
- Minimal untuk pilot: log error 5xx di backend tanpa data sensitif, dan tampilkan
  pesan error yang bisa ditindaklanjuti di mobile.

---

## 12. Risiko

| Risiko | Dampak | Mitigasi |
|---|---|---|
| Mobile belum punya networking layer | Seluruh integrasi tertunda | Fase 0 sebagai pekerjaan pertama |
| Backend tidak streaming | Persepsi "lambat", UX berbeda dari mock | Indikator thinking; komunikasikan ke lead; SSE masuk P2 |
| `source`/`references` tidak persisten | Sesi lama tanpa sitasi | Terima untuk MVP atau B7 |
| Retry menduplikasi pesan | Riwayat kotor, konteks AI bias | B8 atau nonaktifkan retry otomatis |
| Batas upload 2 file + 2 gambar per akun | Mahasiswa gagal upload saat uji | Naikkan batas lewat konstanta saat QA; pesan error dinamis |
| Materi hanya bisa dicari dalam sesi yang sama | Upload di sesi lain tidak terpakai | Dokumentasikan; arahkan upload ke sesi aktif |
| Upload RPS gagal karena `file_path` NOT NULL | Fitur admin tidak bisa dipakai di DB baru maupun lama | B0 + uji migrasi pada DB fresh dan existing |
| Parser RPS format-spesifik | Topik kosong untuk RPS lain | Validasi saat upload; tampilkan status parsing |
| `ssl` database selalu aktif | Gagal konek Postgres lokal | B4 |
| Debug log mencetak `req.user` | Kebocoran data ke log | B1 sebelum deploy |
| Admin tidak bisa dibuat via API | Upload RPS tidak bisa diuji | Dokumentasikan SQL promote |
| Pin JDK di `gradle.properties` | Build gagal di mesin lain | Hapus/instruksikan override (sudah dicatat README) |
| Tidak ada test otomatis | Regresi tidak terdeteksi | QA manual bagian 13; test menyusul |
| `@anthropic-ai/sdk` tidak dipakai | Dependency dan permukaan serangan ekstra | Hapus atau implementasikan provider |
| Provider AI salah konfigurasi (`AI_PROVIDER` tidak cocok dengan key yang diisi) | Chat gagal walau key provider lain valid | Startup hanya memvalidasi provider aktif; cek `GET /api/system/ai-status` dan log server |

---

## 13. Verifikasi dan QA

### 13.1 Menjalankan backend

```powershell
cd backend/backend
npm install
Copy-Item .env.example .env   # isi DB, JWT_SECRET, lalu key provider AI
npm run migrate
npm run dev
```

Variabel environment yang dibaca kode:

| Variabel | Wajib | Default |
|---|---|---|
| `JWT_SECRET` | ✔ | — |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | ✔ | — |
| `AI_PROVIDER` | — | `gemini` (`gemini`/`deepseek`) |
| `GEMINI_API_KEY_1..n` (atau `GEMINI_API_KEY`) | ✔ bila `AI_PROVIDER=gemini` | — |
| `PORT`, `HOST` | — | `5000`, `0.0.0.0` |
| `GEMINI_MODEL` | — | `gemini-3.8-flash` |
| `GEMINI_MAX_OUTPUT_TOKENS` | — | `1024` |
| `GEMINI_KEY_COOLDOWN_MS` | — | `300000` (5 menit) |
| `DEEPSEEK_API_KEY` | ✔ bila `AI_PROVIDER=deepseek` | — |
| `DEEPSEEK_BASE_URL` | — | `https://api.deepseek.com` |
| `DEEPSEEK_MODEL` | — | `deepseek-flash` |
| `DEEPSEEK_MAX_OUTPUT_TOKENS` | — | `1024` |
| `DEEPSEEK_TIMEOUT_MS` | — | `60000` |
| `DEEPSEEK_THINKING` | — | `disabled` (`enabled`/`disabled`) |
| `MATERIAL_DAILY_UPLOAD_LIMIT` | — | `2` (legacy; batas baru: 2 file + 2 gambar per akun) |
| `RAG_TOP_K`, `RAG_MAX_REFERENCES` | — | `5`, `3` |
| `RAG_MIN_RANK_SCORE`, `RAG_MIN_KEYWORD_LENGTH` | — | `0.05`, `3` |
| `RAG_RETRIEVAL_PROVIDER` | — | `postgres` |
| `FRONTEND_URL` | — | — (hanya untuk CORS) |

Cek: `http://localhost:5000/api/health` dan `http://localhost:5000/ping`.

`npm run seed` hanya mengisi materi contoh tanpa `user_id`/`conversation_id`,
sehingga **tidak akan pernah ditemukan retrieval**. Gunakan upload nyata untuk
menguji RAG.

### 13.2 Menjalankan mobile

```powershell
cd frontend
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:installDebug
```

Prasyarat: JDK 21. `gradle.properties` saat ini menunjuk path absolut
`C:/Users/fajar/.jdks/temurin-21`; hapus baris `org.gradle.java.home` di mesin lain.
APK: `app/build/outputs/apk/debug/app-debug.apk`.

### 13.3 Skenario uji manual

| # | Skenario | Ekspektasi |
|---|---|---|
| 1 | Register email baru | 201, token tersimpan, masuk Chat |
| 2 | Register email sama | Pesan "Email sudah terdaftar" |
| 3 | Login password salah | Pesan error, tetap di Login |
| 4 | Buka app dengan token valid | Langsung Chat tanpa Onboarding |
| 5 | Buka app dengan token kedaluwarsa | Kembali ke Login, token terhapus |
| 6 | Kirim pesan pertama | Sesi baru dibuat, judul berubah |
| 7 | Kirim pesan kedua | Masuk sesi yang sama, bukan sesi baru |
| 8 | Matikan backend lalu kirim | Kartu error + tombol retry, app tidak crash |
| 9 | Retry setelah backend hidup | Balasan tampil (catat duplikasi pesan user) |
| 10 | Buka History | Daftar sesi dari backend |
| 11 | Buka sesi lama | Pesan asli urut, tanpa data mock |
| 12 | Hapus sesi | Hilang dari list; `GET /chats` tidak memuatnya |
| 13 | Balasan dari materi | `source=material`, `displayLabel` tampil |
| 14 | Balasan fallback | Tidak ada sitasi, UI tetap rapi |
| 15 | Upload materi (P1) | 201, muncul di daftar, `chunksCreated > 0` |
| 16 | Upload file ke-3 atau gambar ke-3 | 429, pesan limit per kategori |
| 17 | Upload file > 10 MB | 400, pesan ukuran maksimal |
| 18 | Stop generating | UI berhenti; buka sesi lagi balasan tetap ada |
| 19 | Logout | Token terhapus, kembali ke Login |
| 20 | Device fisik via LAN/ngrok | Semua di atas tetap berjalan |

### 13.4 Perintah cek cepat

```bash
curl http://localhost:5000/api/health

curl -X POST http://localhost:5000/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"alex@example.com","password":"min6char"}'

curl -X POST http://localhost:5000/api/chats/new \
  -H "Authorization: Bearer <TOKEN>"

curl -X POST http://localhost:5000/api/chat \
  -H "Authorization: Bearer <TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{"session_id":1,"message":"Apa itu subnetting?"}'
```

---

## 14. Keputusan yang diminta dari lead

1. **Scope v1:** hanya auth + chat + riwayat + referensi (P0), atau sekaligus upload
   materi (P1)?
2. **Streaming:** apakah UX non-streaming diterima untuk pilot? Jika tidak, SSE harus
   masuk scope backend sejak awal.
3. **Sitasi:** cukup untuk balasan baru, atau harus tersimpan dan muncul saat sesi
   dibuka ulang (butuh kolom baru)?
4. **Layar Materials:** menjadi daftar materi upload per sesi, atau tetap panduan
   statis?
5. **Upload RPS:** siapa yang boleh? Saat ini hanya admin dan tidak ada UI admin di
   mobile. Apakah tombol "Upload RPS" di chat dihapus untuk mahasiswa?
6. **Pencarian & notifikasi:** tetap mock untuk v1?
7. **Retry:** terima duplikasi pesan, atau backend menambahkan idempotency key?
8. **Penyimpanan token:** DataStore + enkripsi, atau EncryptedSharedPreferences?
9. **Admin:** siapa yang bertanggung jawab promote role via SQL, dan bagaimana
   prosedurnya di staging/production?
10. **Base URL staging/production:** siapa yang menyediakan dan menyimpannya di CI?

---

## 15. Referensi kode

| Topik | Lokasi |
|---|---|
| Route & middleware | `backend/backend/src/index.js` |
| Auth | `src/controllers/authController.js`, `src/middleware/auth.js`, `src/middleware/requireAdmin.js` |
| Chat & sesi | `src/controllers/chatController.js`, `src/routes/chat.js` |
| RAG orchestration | `src/services/ragService.js` |
| Retrieval | `src/services/retrieval/` (index, postgresRetrievalService, queryPreprocessor, chunkRanker, strategies/) |
| Referensi | `src/utils/referenceFormatter.js` |
| Intent | `src/utils/questionIntent.js` |
| Gemini & key | `src/services/gemini/`, `src/config/gemini.js` |
| Provider AI (Gemini/DeepSeek) | `src/services/ai/` (facade + `providerRegistry.js`), `src/services/deepseek/` |
| Prompt | `src/constants/prompts.js` |
| Materi | `src/controllers/materialController.js`, `src/services/materialService.js`, `src/config/upload.js` |
| Ekstraksi dokumen | `src/services/documentExtractorService.js`, `src/services/pdfService.js`, `src/services/chunkService.js` |
| RPS & topik | `src/controllers/adminController.js`, `src/services/rpsParserService.js`, `src/services/rpsTopicService.js`, `src/controllers/topicController.js` |
| Skema database | `src/config/migrate.js` |
| Kontrak mobile | `frontend/app/src/main/java/com/chatbotai/mobile/data/ChatRepository.kt` |
| Mock | `.../data/MockChatRepository.kt`, `.../data/MockData.kt` |
| State chat | `.../ui/chat/ChatViewModel.kt` |
| State app | `.../ui/AppViewModel.kt` |
| Navigasi | `.../ui/NetbotApp.kt`, `.../ui/navigation/Routes.kt` |
| UI sumber | `.../ui/components/SourceDisclosure.kt` |
| Build | `frontend/app/build.gradle.kts`, `frontend/gradle/libs.versions.toml` |

---

## 16. Addendum — keputusan lead dan backlog sprint

Bagian ini adalah hasil handoff ke lead. Default di bawah dipakai sampai ada keputusan
lain; lead dapat mengubahnya tanpa mengubah kontrak API di bagian 6.

### 16.1 Decision log

| # | Topik | Default rekomendasi | Implikasi |
|---|---|---|---|
| 1 | Scope v1 | **P0 saja**: auth + chat + riwayat + referensi; upload materi P1/Sprint 3 | Materials screen MVP cukup empty state |
| 2 | Streaming | **Terima non-streaming** untuk pilot; hapus fake streaming; timeout 60 detik; SSE P2 | Indikator "menyusun jawaban" yang jujur |
| 3 | Sitasi | **Hanya balasan baru**; B7 ditunda; field response tetap nullable | Riwayat lama tanpa sitasi = known limitation |
| 4 | Layar Materials | **Daftar materi per sesi aktif** (P1); MVP empty state; upload selalu kirim `conversationId` | Menghindari sesi `"Chat Baru"` hantu |
| 5 | Upload RPS | **Admin-only**; hapus tombol "Upload RPS" dari UI mahasiswa; admin via API/Postman | `SourceDisclosure` diganti label "Sumber materi" |
| 6 | Search & notifications | **Out of scope v1**; sembunyikan entry point atau label "Segera hadir" | Navigasi tidak menawarkan fitur palsu |
| 7 | Retry | **Adopsi B8** (`client_message_id`); sebelum live, retry hanya memuat ulang sesi | Perlu migrasi + field kontrak baru |
| 8 | Token storage | **DataStore + Android Keystore (AES-GCM)**; `allowBackup=false`; token tidak di-log | Tambah dependency DataStore |
| 9 | Admin | Backend lead untuk staging, DevOps untuk production; SQL promote + runbook; **wajib login ulang** | Role ada di JWT, bukan dibaca ulang dari DB |
| 10 | Base URL | Debug: `10.0.2.2:5000` / LAN / ngrok; staging & production HTTPS Vercel lewat `BuildConfig` | Tidak ada URL hardcoded |

### 16.2 Backlog Sprint 1 — fondasi + auth

| ID | Pri | Item | Owner | Acceptance criteria |
|---|---|---|---|---|
| S1-01 | P0 | Inisialisasi git + repo GitHub private + push awal | DevOps | Repo ada; `.env`, `node_modules`, `build`, `uploads/` tidak ter-track |
| S1-02 | P0 | Bekukan kontrak API + decision log + Postman collection | Docs + Lead | Tidak ada kontrak ambigu; collection auth/chat bisa dijalankan |
| BE-01 | P0 | B0: perbaiki `rps_documents.file_path` (CREATE + ALTER) | Backend | DB fresh: migrate → promote admin → upload RPS `201` |
| BE-02 | P0 | B1: hapus `[DIAG]` dan log `req.user`/Authorization | Backend | Log tidak memuat data sensitif |
| BE-03 | P0 | B2: `rechunk` admin-only | Backend | Student `403`, admin `200` |
| BE-04 | P0 | B5: validasi `JWT_SECRET` + key provider AI aktif saat module load | Backend | Env hilang → gagal cepat dengan pesan jelas |
| BE-05 | P1 | B4: toggle SSL DB via env | Backend | `DB_SSL=false` bisa connect Postgres lokal |
| FE-01 | P0 | M1–M4: INTERNET, debug cleartext, Retrofit/OkHttp/serialization, `BuildConfig.API_BASE_URL` | Frontend | `assembleDebug` sukses; `/api/health` `200` dari emulator |
| FE-02 | P0 | M5: `TokenStore` + `SessionManager` | Frontend | Token bertahan, terenkripsi, terhapus saat logout |
| FE-03 | P0 | M6: `ApiClient` + `AuthInterceptor` + error mapping | Frontend | Bearer otomatis; `401` logout sekali; timeout 60 detik |
| FE-04 | P0 | M7: `AuthViewModel` + wiring Login/Register | Frontend | Register/login nyata; kredensial demo dihapus |
| FE-05 | P0 | M8: Splash cek token; logout hapus token | Frontend | Skenario 4, 5, 19 lulus; error jaringan tidak menghapus token |
| QA-01 | P0 | E2E auth di emulator + 1 device | QA | Skenario 1–5, 19 lulus |
| QA-02 | P0 | Smoke DB fresh + promote admin + upload RPS | QA + Backend | Migrasi dari nol sukses; topik muncul atau status parsing jelas |
| DOC-01 | P1 | README/runbook: path benar, env lengkap, SQL promote + re-login | Docs | Tidak ada path `chatbot-ai-backend` |

### 16.3 Backlog Sprint 2 — chat + riwayat + referensi

| ID | Pri | Item | Owner | Acceptance criteria |
|---|---|---|---|---|
| BE-07 | P0 | B8: idempotency `client_message_id` + migrasi | Backend | Dua request ID sama → 1 baris user, bot tidak dobel |
| FE-06 | P0 | C1: `RemoteChatRepository` + DTO/mapper | Frontend | Balasan nyata; mock bukan default |
| FE-07 | P0 | C2/C3: sesi lazy + simpan `sessionId` | Frontend | Dua pesan masuk 1 sesi; judul berubah |
| FE-08 | P0 | C4: model `source`/`references`/`materialsUsed` + UI sitasi | Frontend | `displayLabel` nyata; fallback tanpa sitasi |
| FE-09 | P0 | C5/C6/C7: error state, hapus delay, cancellation | Frontend | `401`→Login; `502/503`→retry; stop tidak crash |
| FE-10 | P0 | H1: daftar sesi dari `GET /api/chats` | Frontend | Sidebar/History data nyata |
| FE-11 | P0 | H2: buka sesi via `GET /api/chats/:id` | Frontend | Pesan asli urut; tanpa mock |
| FE-12 | P0 | H3: hapus sesi via `DELETE /api/chats/:id` | Frontend | Konfirmasi; list refresh; `404` ditangani |
| QA-03 | P0 | E2E chat, riwayat, referensi, retry | QA | Skenario 6–14, 18, 20 lulus |
| OPS-02 | P1 | Uji device fisik via LAN/ngrok | DevOps + QA | Semua alur utama jalan di device fisik |

**Di luar 2 sprint:** upload/daftar/hapus materi, UI admin/RPS, SSE, search,
notifications, edit profil, refresh token, topic picker, pagination, B6 preview,
sitasi persisten, CI/test menyeluruh, iOS.

### 16.4 Risiko MVP dan aksi pertama

| Risiko | Aksi pertama | Owner |
|---|---|---|
| Fondasi networking mobile lebih besar dari perkiraan | Spike 1 hari: Retrofit + OkHttp + serialization, panggil `/api/health` dari emulator, kunci versi | Frontend |
| Environment backend tidak reproducible (B0, SSL, admin, env) | Script DB fresh: migrate → promote admin → upload RPS via curl → cek topik | Backend + DevOps |
| Semantik sitasi/retry belum final | Bekukan keputusan #3/#7; field nullable + `client_message_id` sejak awal | Backend + Frontend |

### 16.5 Status eksekusi

- PRD v2.0, root `README.md`, dan `.gitignore` sudah dibuat.
- PRD sudah dikoreksi berdasarkan review lead (B0 untuk DB lama, validasi env saat
  module load, perilaku parser saat nol topik, efek sesi kosong dari upload materi).
- **Repo GitHub belum dibuat**: target akun **https://github.com/fajarph**, nama repo
  `chatbot-apps`, visibilitas **private**. `gh` terpasang tetapi belum login. Jalankan
  `gh auth login --hostname github.com --git-protocol https --web`, lalu lanjutkan
  dengan `gh repo create fajarph/chatbot-apps --private --source=. --remote=origin --push`.
- Commit lokal siap di branch `main` (133 file, working tree bersih, belum ada remote);
  jalankan `git log -1` untuk hash terbaru.
