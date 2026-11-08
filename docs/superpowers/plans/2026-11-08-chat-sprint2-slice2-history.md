# Sprint 2 Slice 2 (FE-10 + FE-11 + FE-12) — Riwayat chat nyata

Tanggal: 8 November 2026
Tiket: FE-10 (daftar sesi), FE-11 (buka sesi lama), FE-12 (hapus sesi)
Prasyarat: slice 1 (BE-07 + FE-06..FE-09) sudah ter-merge di `main`.

## Konteks

Chat sudah nyata, tetapi sidebar "Recent" dan layar Chat History masih memakai
`MockData.conversations`, dan membuka percakapan hanya menampilkan `thread` bohongan
dari mock. Tiga tiket ini menyambungkan riwayat ke endpoint yang sudah ada:

- `GET /api/chats` → daftar sesi (`id`, `title`, `created_at`, `updated_at`).
- `GET /api/chats/:id` → `{ messages: [{ id, sender, message, created_at }] }`.
- `DELETE /api/chats/:id` → `{ message }`, `404` bila sudah tidak ada.

Kontraknya dibekukan di PRD §6.4, jadi **backend tidak diubah** di slice ini.

## Keputusan

1. **Tanpa preview.** PRD §6.4 menyebut `GET /api/chats` tidak mengirim preview atau
   jumlah pesan. Baris riwayat menampilkan judul + "grup · jam"; tidak ada field
   tambahan di kontrak.
2. **Model baru `ChatSession`** (`id: Long`, `title`, `group`, `time`) di
   `data/model/ChatSession.kt`. `Conversation` (mock) tetap dipakai layar Search yang
   memang di luar scope v1 (keputusan #6). Label grup/jam dihitung di mapper dengan
   `SimpleDateFormat` — `java.time` butuh minSdk 26 sedangkan aplikasi minSdk 24 tanpa
   desugaring.
3. **Sitasi disembunyikan untuk pesan riwayat.** `source`/`references` tidak disimpan
   backend (PRD §6.4 poin 5, keputusan #3), jadi `AssistantMessage` tidak menampilkan
   `SourceDisclosure` bila `source == null`. Tanpa ini setiap pesan lama menampilkan
   panel "Jawaban umum · tanpa materi" yang menyesatkan.
4. **`MockChatRepository` dihapus.** Sejak FE-06 kelas ini tidak direferensikan
   (`AppContainer` memakai `RemoteChatRepository`); membiarkannya berarti menulis
   implementasi riwayat palsu yang tidak dipakai.
5. **`openSession` gagal `404`** mengosongkan percakapan dan membuang sesi itu dari
   daftar, supaya pesan berikutnya membuat sesi baru alih-alih menabrak `404` berulang.
   Kegagalan jaringan hanya menampilkan banner error tanpa menghapus apa pun.
6. **`deleteSession` `404` dianggap sukses** (sesi memang sudah tidak ada), sementara
   error lain memunculkan banner dan mempertahankan baris.
7. **`newChat()` mempertahankan daftar sesi.** State baru tidak boleh menghapus
   `sessions`, kalau tidak sidebar kosong setiap kali menekan "New Chat".
8. **Tap hasil Search** menampilkan toast "Belum tersedia di demo ini." Search masih
   data contoh dan tidak boleh membuka thread palsu.

## Perubahan file

- `data/remote/ChatApi.kt` — `sessions()`, `sessionMessages(id)`, `deleteSession(id)`,
  DTO envelope + `updated_at`.
- `data/model/ChatSession.kt` (baru) — model + label grup/jam.
- `data/ChatRepository.kt`, `data/RemoteChatRepository.kt` — tiga method riwayat.
- `data/MockChatRepository.kt` — dihapus.
- `ui/chat/ChatViewModel.kt` — `sessions`, `isLoadingSessions`, `deletingSessionId`,
  `historyError`; `refreshSessions()`, `openSession()`, `deleteSession()`,
  `clearHistoryError()`.
- `ui/chat/ChatScreen.kt`, `ui/chat/ChatSidebar.kt` — daftar "Recent" dari state.
- `ui/chat/ChatMessages.kt` — sitasi hanya untuk balasan baru.
- `ui/history/HistoryScreen.kt` — data nyata, loading, banner error, dialog hapus.
- `ui/NetbotApp.kt`, `ui/AppViewModel.kt` — wiring dan hapus `conversations` mock.

## Verifikasi

```powershell
cd frontend
.\gradlew.bat :app:compileDebugKotlin
```

Manual (perangkat/emulator, backend jalan + `adb reverse tcp:5000 tcp:5000`):

1. Kirim dua pesan → buka sidebar: sesi muncul dengan judul dari backend.
2. Chat History → buka sesi lama: pesan asli urut, tanpa panel sitasi.
3. Hapus sesi lewat ikon `⋮` → konfirmasi → baris hilang dan `GET /api/chats` berkurang.
4. Hapus sesi yang sedang terbuka → layar kembali ke ruang kosong ("New Chat").
5. Matikan backend lalu buka Chat History → banner error muncul, daftar lama tetap ada.

### Hasil verifikasi sesi ini

- `.\gradlew.bat :app:compileDebugKotlin` → `BUILD SUCCESSFUL`.
- `.\gradlew.bat :app:assembleDebug` → `BUILD SUCCESSFUL`.
- Kontrak API dicocokkan langsung ke backend lokal (port dari `.env` = 5001):
  - `GET /api/chats` → `{"sessions":[{"id":25,"title":"...","created_at":"...","updated_at":"2026-11-07T03:04:02.624Z"}]}`
    — cocok dengan `SessionsEnvelopeDto`/`SessionDto`.
  - `GET /api/chats/25` → `{"messages":[{"id":113,"sender":"user","message":"...","created_at":"..."}]}`
    — cocok dengan `MessagesEnvelopeDto`/`MessageDto`.
  - `POST /api/chats/new` → id baru; `DELETE /api/chats/:id` → `200
    {"message":"Chat berhasil dihapus"}`, diulang → `404` (jalur `ApiError.NotFound`
    pada `deleteSession`).
- Label grup/jam diuji di JVM: pola `yyyy-MM-dd'T'HH:mm:ss.SSSXXX` dan varian tanpa
  milidetik sama-sama mem-parse `2026-11-07T03:04:02.624Z` (hasil 10:04 WIB).

### Hasil uji di HP (8 November 2026)

Redmi Note 11 (Android 13), backend lokal port 5001, diuji lewat `adb reverse` dan
lewat Wi-Fi `http://192.168.0.102:5001` tanpa reverse.

- **FE-10** — sidebar “RECENT” menampilkan 3 sesi teratas `GET /api/chats` milik user
  yang login, urut `updated_at DESC`; layar History menampilkan semua sesi dengan grup
  `YESTERDAY` + jam lokal (10:33 / 10:24 / 10:18 / 06:58) dan tombol hapus per baris.
- **FE-11** — membuka sesi memanggil `GET /api/chats/:id` → 200 dan menampilkan pesan
  asli urut; panel sitasi **tidak** muncul untuk pesan riwayat.
- **FE-12** — `DELETE /api/chats/27` → 200, DB 4 → 3 sesi, baris langsung hilang.
- Menghapus sesi yang sedang terbuka → chat kembali ke ruang kosong (`sessionId` bersih).
- Membuka sesi yang sudah dihapus di server → `GET /api/chats/26` 404, muncul
  pemberitahuan “Percakapan tidak ditemukan. Mungkin sudah dihapus.”, chat kosong, dan
  pesan berikutnya membuat sesi baru (`POST /api/chats/new` 201) — bukan 404 berulang.
- Regresi chat (FE-06..FE-09) tetap jalan: sesi lazy 201 → `POST /api/chat` 200,
  kartu error saat backend mati (token tidak dihapus), retry tanpa duplikasi baris user,
  dan tombol stop menghasilkan status “Dihentikan”.

### Perbaikan yang lahir dari uji ini

Kegagalan `openSession` terjadi **setelah** navigasi ke layar Chat, sehingga
`historyError` tidak terlihat (banner hanya ada di layar History). Ditambahkan
`ChatNotice` di `ChatScreen` yang menampilkan `historyError` saat percakapan kosong,
lengkap dengan tombol “Tutup”.
