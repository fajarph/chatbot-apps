# Handoff — Status Sprint 1

Terakhir diperbarui: 5 November 2026. Dokumen ini merangkum kondisi kerja agar sesi
berikutnya bisa langsung lanjut. Detail rencana tetap ada di [`PRD.md`](../PRD.md)
bagian 16.

## Status tiket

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
- Sapaan "Hi Alex" di Chat masih dari `MockData` — belum FE-06.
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

## Berikutnya (Sprint 2, PRD §16.3)

1. **BE-07** — idempotency `client_message_id` pada `POST /api/chat` + migrasi.
2. **FE-06** — `RemoteChatRepository` + DTO/mapper (mock bukan default).
3. **FE-07** — sesi lazy + simpan `sessionId`.
4. **FE-08** — model `source`/`references`/`materialsUsed` + UI sitasi.
5. **FE-09** — error state, hapus delay buatan, cancellation.
6. **FE-10..FE-12** — daftar sesi, buka sesi lama, hapus sesi.

## Alur kerja repo

- `main` dilindungi hook `.githooks/pre-push`; aktifkan sekali per clone:
  `git config core.hooksPath .githooks`.
- Semua perubahan lewat branch + pull request (dibuat oleh lead agent).
- Worktree: `chatbot-apps-wt-be` (`sprint1/be-foundation`) dan
  `chatbot-apps-wt-fe` (`sprint1/fe-foundation`, `sprint1/fe-auth`) — semuanya sudah
  ter-merge, aman dipakai ulang atau dihapus.
