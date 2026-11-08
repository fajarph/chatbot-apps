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
| QA-03 | E2E chat, riwayat, referensi, retry (skenario 6–14, 18, 20) | belum | — |
| OPS-02 | Uji device fisik via LAN/ngrok | sebagian | — |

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

## Yang sudah terbukti jalan

- `npm run migrate` sukses dua kali (idempoten) ke Neon; `file_path` menjadi nullable.
- `POST /api/admin/upload-rps` → 201; `rechunk` student 403 / admin 200.
- Server menolak start (exit 1) saat `JWT_SECRET` kosong.
- `assembleDebug` sukses; manifest debug memuat INTERNET + cleartext, release tidak.
- Di HP fisik (Redmi Note 11, Android 13): login `qaui@example.com` → Chat, token
  tersimpan di `files/datastore/netbot_auth.preferences_pb`, dan **force-stop → buka
  ulang langsung masuk Chat**.

## Belum selesai / diketahui

- **QA-01 baru sebagian**: skenario 1, 2, 3, 5, 19 (PRD §13.3) belum dijalankan.
- **QA-03 belum dijalankan**: skenario 6–14, 18, 20 (chat, riwayat, referensi, retry)
  belum diuji end-to-end setelah FE-10..FE-12.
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

- Skrip `scripts/verify-chat-idempotency.js` pemeriksaan 3 dan 4 **baru sebagian**:
  selama seluruh `GEMINI_API_KEY` mengembalikan 401/503, asersi `reply` identik,
  kedua response `200`, dan `{user:1, bot:1}` dilaporkan `SKIP (Gemini)` — hanya
  dedup baris user (`user:1`) yang terverifikasi. Sebelum QA-03 boleh menyatakan
  BE-07 "terverifikasi penuh", skrip harus dijalankan ulang hijau dengan kunci
  Gemini yang sehat (tanpa `SKIP`), sehingga jalur replay + dedup bot ikut terbukti.

## Cara melanjutkan di mesin lokal

```powershell
# 1. Backend (database Neon, .env sudah terisi)
cd backend/backend
npm run dev

# 2. HP fisik: sambungkan lewat USB, lalu teruskan port backend
adb reverse tcp:5000 tcp:5000

# 3. Build + install (base URL lewat USB)
cd frontend
.\gradlew.bat :app:installDebug -PAPI_BASE_URL=http://127.0.0.1:5000

# Alternatif emulator: 10.0.2.2 (default)
.\gradlew.bat :app:installDebug
```

Akun uji: `qaui@example.com` / `rahasia123` dan `qa.ui@example.com` / `rahasia123`.

## Berikutnya (PRD §16.3)

Sprint 2 tiket FE-06..FE-12 sudah selesai. Sisa pekerjaan:

1. **QA-03** — jalankan skenario 6–14, 18, 20 di HP fisik (chat, riwayat, referensi,
   retry, stop). Sekaligus jalankan ulang `scripts/verify-chat-idempotency.js` dengan
   kunci Gemini yang sehat dari `backend/backend` supaya BE-07 bisa dinyatakan
   "terverifikasi penuh" (lihat catatan slice 1 di atas).
2. **OPS-02** — uji alur utama lewat LAN/ngrok di device fisik (tanpa `adb reverse`).
3. Peta nama profil dari `GET /api/auth/me` ke `AppViewModel.profile` (sapaan
   "Hi <nama>" masih contoh).

## Alur kerja repo

- `main` dilindungi hook `.githooks/pre-push`; aktifkan sekali per clone:
  `git config core.hooksPath .githooks`.
- Semua perubahan lewat branch + pull request (dibuat oleh lead agent).
- Worktree: `chatbot-apps-wt-be` (`sprint1/be-foundation`) dan
  `chatbot-apps-wt-fe` (`sprint1/fe-foundation`, `sprint1/fe-auth`) — semuanya sudah
  ter-merge, aman dipakai ulang atau dihapus.
