# Handoff — Status Sprint 1 & 2

Terakhir diperbarui: 8 November 2026. Dokumen ini merangkum kondisi kerja agar sesi
berikutnya bisa langsung lanjut. Detail rencana tetap ada di [`PRD.md`](../PRD.md)
bagian 16.

## Status tiket — Sprint 1

| Tiket | Isi | Status | PR |
|---|---|---|---|
| S1-01 | Repo GitHub + push awal | selesai | — |
| BE-01 | `rps_documents.file_path` nullable (CREATE + ALTER) | selesai | #4 |
| BE-02 | Hapus log `[DIAG]`, `req.user`, header Authorization | selesai | #4 |
| BE-03 | `POST /api/materials/rechunk` admin-only | selesai | #4 |
| BE-04 | Pesan limit upload mengikuti `MATERIAL_DAILY_UPLOAD_LIMIT` | selesai | #4 |
| BE-05 | Env `DB_SSL` (default `true`) | selesai | #4 |
| BE-06 | Validasi `JWT_SECRET` + Gemini key saat bootstrap | selesai | #4 |
| FE-01 | INTERNET, cleartext khusus debug, Retrofit/OkHttp/serialization, `BuildConfig.API_BASE_URL` | selesai | #5 |
| FE-02 | `TokenStore` (DataStore + AES-GCM via Keystore) + `SessionManager` | selesai | #5 |
| FE-03 | `ApiClient` + `AuthInterceptor` + mapping error | selesai | #5 |
| FE-04 | `AuthApi`/`AuthRepository`/`AuthViewModel`, wiring Login & Register | selesai | #6 |
| FE-05 | Splash validasi token, retry saat jaringan gagal, logout hapus token | selesai | #6 |
| QA-01 | Uji auth end-to-end | sebagian | #7 |

## Status tiket — Sprint 2

| Tiket | Isi | Status | PR |
|---|---|---|---|
| BE-07 | Idempotency `client_message_id` di `POST /api/chat` + migrasi | selesai | #10 |
| FE-06 | `RemoteChatRepository` + DTO/mapper, mock bukan default | selesai | #11 |
| FE-07 | Sesi lazy + `sessionId` disimpan di state | selesai | #11 |
| FE-08 | Model `source`/`references`/`materialsUsed` + UI sitasi | selesai | #14 |
| FE-09 | Error state bertipe, hapus delay buatan, stop/retry aman | selesai | #15 |
| FE-10 | Daftar sesi dari `GET /api/chats` (sidebar + History) | selesai | #16 |
| FE-11 | Buka sesi lama lewat `GET /api/chats/:id` | selesai | #16 |
| FE-12 | Hapus sesi lewat `DELETE /api/chats/:id` + konfirmasi | selesai | #16 |
| QA-03 | E2E chat, riwayat, referensi, retry (skenario 6–14, 18, 20) | **9/10 lulus** (13 butuh materi/RPS) | #17 |
| OPS-02 | Uji device fisik via LAN (tanpa `adb reverse`) | selesai | #17 |

### Hasil uji perangkat 8 November 2026

Perangkat: Redmi Note 11 (2201117PG), Android 13, login `repal@gmail.com`.
Backend lokal port **5001**; diuji dua jalur: `adb reverse` (USB) dan **LAN
`http://192.168.0.102:5001` via Wi-Fi tanpa reverse**.

| # | Skenario | Hasil |
|---|---|---|
| 4 | Buka app dengan token valid | ✅ langsung Chat (USB dan LAN) |
| 6 | Kirim pesan pertama | ✅ `POST /api/chats/new` 201 lalu `POST /api/chat` 200; sesi `#30` |
| 7 | Kirim pesan kedua | ✅ masuk sesi yang sama (`#30`, tetap 4 baris) |
| 8 | Backend mati lalu kirim | ✅ kartu “Tidak dapat terhubung” + tombol Coba lagi, tanpa crash, token tidak dihapus |
| 9 | Retry setelah backend hidup | ✅ balasan tampil; DB tetap 1 baris user (tanpa duplikasi) |
| 10 | Buka History | ✅ daftar dari `GET /api/chats` (judul, grup `YESTERDAY`, jam lokal WIB) |
| 11 | Buka sesi lama | ✅ pesan asli urut dari `GET /api/chats/:id`, tanpa mock, tanpa panel sitasi |
| 12 | Hapus sesi | ✅ `DELETE /api/chats/27` 200; DB 4 → 3; baris hilang dari daftar |
| 13 | Balasan dari materi (`source=material`) | ⏳ belum — belum ada materi/RPS ter-upload (“No RPS uploaded”) |
| 14 | Balasan fallback | ✅ panel “Sumber materi · Jawaban umum · tanpa materi”, UI rapi |
| 18 | Stop generating | ✅ “Dihentikan / Jawaban dihentikan… / Lanjutkan”; pesan user tetap tersimpan, tanpa crash |
| 20 | Device fisik via LAN | ✅ `auth/me` dan `chats` 200 lewat Wi-Fi tanpa `adb reverse` |

Tambahan di luar daftar PRD (jalur kode baru FE-10..FE-12):

- Hapus sesi yang **sedang terbuka** → chat kembali ke ruang kosong, `sessionId` bersih.
- Buka sesi yang sudah dihapus di server → `GET /api/chats/26` 404, muncul pemberitahuan
  “Percakapan tidak ditemukan. Mungkin sudah dihapus.” dan chat kosong; pesan berikutnya
  membuat sesi **baru** (bukan 404 berulang).
- `scripts/verify-chat-idempotency.js` kini **PASS 8/8** dengan kunci Gemini sehat
  (retry kembar, 3 request bersamaan, replay tanpa Gemini, `client_message_id` 65
  karakter → 400, sesi user lain → 404). Catatan `SKIP (Gemini)` di handoff lama
  sudah tidak berlaku.

Catatan alat: MIUI memblokir `adb shell input` (`INJECT_EVENTS`), jadi uji dijalankan
manual di HP dan diverifikasi lewat `uiautomator dump` + log `okhttp.OkHttpClient` +
query database. Dua sesi QA (`#24`, `#26`) dihapus saat pengujian jalur 404.

### Catatan riwayat (FE-10..FE-12)

- Backend tidak berubah: kontrak riwayat sudah ada di PRD §6.4 dan tidak menyertakan
  `preview`/jumlah pesan, jadi baris riwayat hanya menampilkan judul + "grup · jam".
- `MockChatRepository` dihapus (`AppContainer` memakai `RemoteChatRepository` sejak
  FE-06 dan kelas itu tidak lagi direferensikan).
- Pesan yang dimuat dari riwayat tidak menampilkan panel sitasi karena `source`/
  `references` tidak disimpan backend (keputusan #3).
- Tap hasil layar Search hanya menampilkan toast: data pencarian masih contoh dan di
  luar scope v1 (keputusan #6).
- Belum ada uji otomatis untuk riwayat; verifikasi = `compileDebugKotlin` + alur manual
  (lihat `docs/superpowers/plans/2026-11-08-chat-sprint2-slice2-history.md`).

### Animasi buka sesi (branch `sprint2/chat-animation`)

- Layar `Opening your space...` ditahan minimal **900 ms** (`OPENING_MIN_MS`) supaya
  animasi `TypingDots` sempat berjalan walau backend LAN menjawab < 0,5 detik.
- Perpindahan `Opening → Welcome → Conversation` memakai `AnimatedContent` dengan
  **fade-through** (110 ms keluar, 200 ms masuk) agar tidak ada dua layar bertumpuk.
- Panel sidebar hanya di-**slide** (240 ms masuk / 180 ms keluar); scrim tetap fade.
  Dengan begitu isi chat tidak menembus panel saat animasi tutup.
- Daftar pesan membuat `LazyListState` per `sessionId` dengan posisi awal di pesan
  terakhir, jadi membuka riwayat tidak melompat dari atas ke bawah.
- `openSession` juga menangkap exception tak terduga, sehingga `isOpening` tidak
  mungkin menggantung jika respons gagal diproses.
- Unit test: `frontend/app/src/test/java/com/chatbotai/mobile/ui/chat/ChatViewModelOpeningTest.kt`
  (6 kasus: durasi minimum, New Chat saat opening, buka sesi B saat A masih loading,
  404, kegagalan jaringan, exception tak terduga). Jalankan:
  `cd frontend; .\gradlew.bat :app:testDebugUnitTest`
- Verifikasi perangkat: rekaman 10 fps membuktikan opening + sidebar berjalan.
  Verifikasi visual akhir (fade-through & posisi scroll) menunggu HP tersambung lagi.

## Yang sudah terbukti jalan

- `npm run migrate` sukses dua kali (idempoten) ke Neon; `file_path` menjadi nullable.
- `POST /api/admin/upload-rps` → 201; `rechunk` student 403 / admin 200.
- Server menolak start (exit 1) saat `JWT_SECRET` kosong.
- `assembleDebug` sukses; manifest debug memuat INTERNET + cleartext, release tidak.
- Di HP fisik (Redmi Note 11, Android 13): login `qaui@example.com` → Chat, token
  tersimpan di `files/datastore/netbot_auth.preferences_pb`, dan **force-stop → buka
  ulang langsung masuk Chat**.

## Belum selesai / diketahui

- **QA-01 belum dijalankan ulang**: skenario 1, 2, 3, 5, 19 (PRD §13.3) belum diuji
  pada build terbaru.
- **QA-03 skenario 13** (balasan `source=material` + `displayLabel`) belum bisa diuji:
  belum ada materi/RPS ter-upload (`No RPS uploaded`), dan upload materi P1 di luar
  Sprint 2.
- Sapaan "Hi Alex" di `ChatWelcome` masih memakai nama profil contoh dari
  `AppViewModel`; nama asli dari `GET /api/auth/me` belum dipetakan ke profil.
- Layar Materials, Search, dan Notifications masih `MockData` (di luar scope v1,
  keputusan #6).
- Instrumented test (`app/src/androidTest`) belum bisa dijalankan di HP MIUI:
  `INSTALL_FAILED_USER_RESTRICTED`. Perlu *Developer options → Install via USB*,
  atau jalankan di emulator/CI.
- Emulator di laptop ini berat (i3-1115G4, 8 GB RAM). Jika perlu emulator, pakai
  `-gpu swiftshader_indirect`; lebih nyaman uji di HP fisik.
- Belum ada CI, test backend, linter.

### Sprint 2 slice 1 (BE-07 + FE-06)

- ~~Skrip `scripts/verify-chat-idempotency.js` pemeriksaan 3 dan 4 baru sebagian
  (`SKIP (Gemini)`)~~ → **selesai**: dijalankan 8 November 2026 dengan kunci Gemini
  sehat, hasil `PASS 8/8` (replay kembar, 3 request bersamaan, replay tanpa Gemini,
  validasi `client_message_id` 65 karakter, sesi user lain 404).

## Cara melanjutkan di mesin lokal

```powershell
# 1. Backend (database Neon, .env sudah terisi). PORT di .env = 5001.
cd backend/backend
npm run dev

# 2a. HP fisik via Wi-Fi (dipakai pada uji terakhir, tanpa adb reverse)
#     Ganti IP sesuai output `ipconfig` (Wi-Fi) dan pastikan profil jaringan Private.
cd frontend
.\gradlew.bat :app:installDebug -PAPI_BASE_URL=http://192.168.0.102:5001

# 2b. Alternatif via USB
adb reverse tcp:5001 tcp:5001
.\gradlew.bat :app:installDebug -PAPI_BASE_URL=http://127.0.0.1:5001

# 3. Alternatif emulator: 10.0.2.2 (default)
.\gradlew.bat :app:installDebug
```

Akun uji: `qaui@example.com` / `rahasia123` dan `qa.ui@example.com` / `rahasia123`.
Akun di HP uji terakhir: `repal@gmail.com`.

Catatan MIUI: `adb shell input` diblokir (`INJECT_EVENTS`) kecuali opsi
*Developer options → USB debugging (Security settings)* berhasil diaktifkan (butuh
Mi Account). Tanpa itu, uji dilakukan manual dan diverifikasi dengan
`adb shell uiautomator dump`, `adb logcat` (tag `okhttp.OkHttpClient`), dan query DB.

## Berikutnya (PRD §16.3)

Sprint 2 tiket BE-07, FE-06..FE-12, QA-03 (kecuali skenario 13), dan OPS-02 sudah
selesai. Sisa pekerjaan:

1. **QA-01** — ulangi skenario auth 1–5 dan 19 di build terbaru (token kedaluwarsa
   dan logout belum diuji sejak FE-09).
2. **QA-03 skenario 13** — setelah ada materi/RPS ter-upload, pastikan
   `source=material` dan `displayLabel` tampil di panel sitasi.
3. Peta nama profil dari `GET /api/auth/me` ke `AppViewModel.profile` (sapaan
   "Hi <nama>" masih contoh).
4. Verifikasi visual animasi buka sesi di HP (branch `sprint2/chat-animation`):
   pastikan fade-through tidak menampilkan teks bertumpuk dan daftar langsung
   berada di pesan terakhir.

## Alur kerja repo

- `main` dilindungi hook `.githooks/pre-push`; aktifkan sekali per clone:
  `git config core.hooksPath .githooks`.
- Semua perubahan lewat branch + pull request (dibuat oleh lead agent).
- Worktree: `chatbot-apps-wt-be` (`sprint1/be-foundation`) dan
  `chatbot-apps-wt-fe` (`sprint1/fe-foundation`, `sprint1/fe-auth`) — semuanya sudah
  ter-merge, aman dipakai ulang atau dihapus.
