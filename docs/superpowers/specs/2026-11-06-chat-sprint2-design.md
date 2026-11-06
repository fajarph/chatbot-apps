# Design — Sprint 2, slice pertama: BE-07 + FE-06

Tanggal: 6 November 2026
Status: menunggu persetujuan
Tiket: BE-07 (idempotency `client_message_id`), FE-06 (chat nyata di Android)

## Intent dan alasan

Sprint 1 sudah selesai: auth nyata, token terenkripsi, dan fondasi jaringan
(Retrofit/OkHttp/ApiClient) jalan. Yang belum: chat di aplikasi masih memakai
`MockChatRepository`, jadi jawaban yang dilihat pengguna bukan dari backend.
Sprint 2 dimulai dari dua tiket yang membuka jalan itu:

- **BE-07** — `POST /api/chat` belum idempoten. Retry setelah timeout
  (klien tidak tahu apakah pesan sudah diproses) menduplikasi pesan user dan
  memanggil Gemini dua kali.
- **FE-06** — mengganti mock dengan repository nyata: DTO, mapper, pemanggilan
  `POST /api/chat`, pembuatan sesi bila belum ada, dan penanganan error
  memakai `ApiError` yang sudah ada.

Tanpa keduanya, tiket berikutnya (FE-07 sesi, FE-08 sitasi, FE-09 error/cancel)
tidak punya fondasi. Setelah slice ini, chat menghasilkan jawaban asli dari
backend dan siap diuji QA-03 sebagian.

## Goals

1. Dua request dengan `client_message_id` sama pada sesi yang sama hanya
   menghasilkan satu baris `sender='user'` dan satu balasan bot; request kedua
   mengembalikan balasan yang sudah tersimpan, bukan memanggil Gemini lagi.
2. Aplikasi Android mengirim pesan nyata ke backend, membuat sesi lazily bila
   belum ada, dan menampilkan balasan nyata (bukan mock) sebagai default.
3. Kegagalan jaringan/`401`/`5xx` muncul sebagai state error yang memakai
   `ApiError`, tanpa menghapus token kecuali `401` (perilaku interceptor yang
   sudah ada).

## Non-goals

- Daftar/buka/hapus sesi dari backend (FE-10..FE-12).
- UI sitasi dan model `references`/`materialsUsed` di layer UI (FE-08).
- Pembatalan request, retry otomatis, dan penghapusan delay buatan di layar
  (FE-09) — walau jalur mock yang memakai `delay` ikut hilang karena diganti.
- Streaming/SSE (keputusan #2: non-streaming untuk pilot).
- Sitasi tersimpan di riwayat (keputusan #3: hanya balasan baru).

## Anti-goals

- Menyimpan balasan bot dua kali saat replay.
- Menambah kolom/tabel baru di luar yang dibutuhkan idempotency.
- Mengubah kontrak response `POST /api/chat` yang sudah dibekukan (PRD §6);
  status yang ada (400/401/404/502/503) dan bentuk response tidak berubah.
- Menaruh logika jaringan di `ChatViewModel` (harus di repository + mapper).

## Constraints

- Backend non-streaming, `readTimeout` 60 detik di `ApiClient`, `POST /api/chat`
  butuh `session_id` yang valid (404 bila tidak ada).
- Kontrak response: `{ reply, source, sessionTitle, materialsUsed?, references }`,
  `source ∈ {material, fallback}`, `references` selalu array.
- Migrasi idempoten (`ALTER TABLE ... IF NOT EXISTS`), dijalankan dengan
  `npm run migrate` berkali-kali tanpa efek samping.
- Manual DI lewat `AppContainer` (tanpa Hilt/Koin); `ChatViewModel` saat ini
  dibuat dengan `viewModel()` tanpa factory.
- Semua perubahan lewat branch + PR; `main` dijaga `.githooks/pre-push`.
- Autentikasi git/gh sudah aktif untuk akun `fajarph`.

## Pendekatan yang dipertimbangkan

### BE-07 — idempotency

| # | Pendekatan | Trade-off |
|---|---|---|
| 1 | **Satu kolom, dua baris**: `chat_messages.client_message_id` nullable, partial unique index per `sender`; user dan bot memakai nilai yang sama | Migrasi kecil, tanpa tabel baru, replay mudah dibaca. Kekurangan: `source`/`references` tidak tersimpan untuk replay |
| 2 | Tabel `chat_requests(client_message_id, session_id, user_message_id, bot_message_id, status)` | Paling eksplisit soal status in-flight, tapi menambah tabel + join + dua tempat update state |
| 3 | Cek-lalu-insert + `pg_advisory_xact_lock` | Tanpa index unik, rawan balapan dan lebih sulit diuji |

**Dipilih: 1.** Cukup untuk AC (satu baris user, bot tidak dobel) dan paling
sedikit permukaan baru.

### FE-06 — chat nyata

| # | Pendekatan | Trade-off |
|---|---|---|
| 1 | **Repository baru + kontrak lebih kaya**: `ChatApi` + DTO + mapper, `ChatRepository` mengembalikan hasil terstruktur (`ChatOutcome`), mock tetap ada untuk preview | Sekali kerja, FE-07/08 tinggal menambah field; diff lebih besar di ViewModel |
| 2 | Pertahankan `Flow<String>` | Diff paling kecil, tapi `sessionId`, `sessionTitle`, sitasi, dan error harus dititipkan ke ViewModel → FE-07/08 rework |
| 3 | Tambah layer UseCase | Belum ada presedennya di app ini; overkill untuk tiga pemanggil |

**Dipilih: 1.**

## Design

### BE-07 — backend

**Migrasi** (`src/config/migrate.js`, setelah blok `chat_messages`):

```sql
ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS client_message_id VARCHAR(64);
CREATE UNIQUE INDEX IF NOT EXISTS uq_chat_messages_client_user
  ON chat_messages (session_id, client_message_id)
  WHERE client_message_id IS NOT NULL AND sender = 'user';
CREATE UNIQUE INDEX IF NOT EXISTS uq_chat_messages_client_bot
  ON chat_messages (session_id, client_message_id)
  WHERE client_message_id IS NOT NULL AND sender = 'bot';
```

Dua partial index (bukan satu unik gabungan) supaya baris user dan bot boleh
memakai nilai yang sama.

**Controller** (`chatController.sendMessage`):

1. Body: `{ session_id, message, topicId?, client_message_id? }`.
   Validasi `client_message_id`: opsional, string, 1..64 karakter setelah trim;
   selain itu `400`.
2. Insert pesan user:
   `INSERT INTO chat_messages (session_id, sender, message, client_message_id)
   VALUES ($1,'user',$2,$3) ON CONFLICT DO NOTHING RETURNING id`.
3. Bila **tidak ada** baris kembali → baris user sudah ada (replay). Ambil baris
   bot dengan `(session_id, client_message_id, sender='bot')`:
   - Ada → `200` dengan isi baris bot yang tersimpan (`reply` = `message` baris
     itu, `source: 'fallback'`, `references: []`, `sessionTitle` = judul sesi
     sekarang). Gemini tidak dipanggil. Sitasi tidak tersedia untuk replay —
     known limitation sesuai keputusan #3.
   - Belum ada → percobaan sebelumnya gagal sebelum menyimpan balasan (PRD §6:
     pesan user tetap ada walau AI gagal). Jalankan pipeline seperti biasa
     memakai baris user yang sudah ada, lalu simpan baris bot dengan
     `client_message_id` yang sama.
4. Bila baris user baru dibuat → jalankan pipeline sekarang (title, history,
   `generateAnswer`), lalu simpan baris bot dengan `client_message_id` yang sama.
5. Penyimpanan baris bot memakai `ON CONFLICT DO NOTHING RETURNING id`. Bila
   konflik (request kembar berjalan bersamaan), baca baris bot yang menang dan
   kembalikan itu sebagai response — jadi response selalu sama isinya dengan
   yang tersimpan.
6. Tanpa `client_message_id` → perilaku lama persis (tanpa idempotency).

Konsekuensi yang diterima: dua request kembar yang benar-benar bersamaan bisa
memanggil Gemini dua kali (boros, tapi hanya satu baris bot yang tersimpan dan
tidak ada data ganda). Tidak ada status HTTP baru.

**Yang tidak diubah:** `generateAnswer`, retrieval, format response, route,
dan semantik `502/503` (pesan user tetap tersimpan, retry dengan id sama akan
melanjutkan pipeline).

### FE-06 — Android

**File baru** di `data/remote/`:

- `ChatApi.kt` — `@POST("api/chats/new") suspend fun createSession(): SessionEnvelope`,
  `@POST("api/chat") suspend fun send(@Body body: ChatRequestDto): ChatResponseDto`.
- `dto/ChatDto.kt` — `ChatRequestDto(sessionId, message, topicId?, clientMessageId?)`
  (nama field `@SerialName` sesuai kontrak: `session_id`, `client_message_id`),
  `ChatResponseDto(reply, source, sessionTitle, materialsUsed?, references?)`,
  `ReferenceDto(materialTitle, displayLabel, slideNumbers?)`,
  `SessionEnvelope(session: SessionDto)`, `SessionDto(id, title)`.
  Semua `@Serializable`, `ignoreUnknownKeys` sudah aktif di `ApiJson`.

**Domain (minimal, tanpa sitasi UI):**

```kotlin
data class ChatReply(
    val reply: String,
    val source: String?,          // "material" | "fallback"
    val sessionTitle: String?,
)

sealed interface ChatOutcome {
    /** [sessionId] ikut dikembalikan saat gagal, supaya sesi yang sudah dibuat tidak jadi yatim. */
    data class Success(val sessionId: Long, val reply: ChatReply) : ChatOutcome
    data class Failure(val error: ApiError, val sessionId: Long?) : ChatOutcome
}
```

**Kontrak repository** (menggantikan `reply(prompt): Flow<String>`):

```kotlin
interface ChatRepository {
    /** Sesi dibuat lazily bila [sessionId] null; id hasilnya dikembalikan di outcome. */
    suspend fun send(sessionId: Long?, prompt: String, clientMessageId: String): ChatOutcome
}
```

- `RemoteChatRepository(chatApi)` — `apiCall { }` (sudah ada) untuk membuat sesi
  lalu mengirim pesan; `clientMessageId` = UUID yang dibuat **sekali per
  bubble user** dan dipakai ulang saat retry (itu inti BE-07 dari sisi klien).
- `MockChatRepository` — implementasi baru dari interface yang sama (tanpa
  `delay` buatan; dipakai untuk preview/test, bukan default).

**Wiring:** `AppContainer` menambah `private val apiClient` (sudah ada) +
`val chatRepository: ChatRepository = RemoteChatRepository(apiClient.chat)`.
`ChatViewModel` mendapat `factory(container)` seperti `AuthViewModel`, dan
`NetbotApp` memakai `viewModel(factory = ChatViewModel.factory(container))`.

**ViewModel:** state tetap `ChatUiState`, ditambah `sessionId: Long?`; `send()`
menyimpan `clientMessageId` per pesan user agar `retry()` memakai id yang sama,
dan `sessionId` hasil `ChatOutcome` disimpan supaya retry tidak membuat sesi
kedua. Tidak ada field `error` baru dan tidak ada perubahan UI di slice ini:
kegagalan tetap tampil lewat flag `failed` per pesan + `ChatErrorCard` yang
sudah ada (pesan spesifik per jenis error menyusul di FE-09). `isThinking`
dipakai apa adanya (indikator jujur, sesuai keputusan #2).

## Keputusan yang diambil setelah builder check

Enam pertanyaan muncul saat dokumen ini diuji oleh "builder" independen. Semua
diselesaikan di sini; tidak ada yang perlu ditanyakan balik ke pemilik produk.

1. **Request yang menyimpan user row lalu gagal sebelum bot row.** Bukan `409`
   permanen: replay tanpa bot row menjalankan ulang pipeline memakai user row
   yang ada. Ini konsisten dengan PRD §6 ("pesan user tetap ada walau AI gagal")
   dan C5 (kartu retry). Replay dengan bot row tersimpan mengembalikan isi yang
   tersimpan tanpa memanggil Gemini.
2. **Sesi lazily yang dibuat tapi `send` gagal.** `ChatOutcome.Failure` membawa
   `sessionId`, dan ViewModel menyimpannya, sehingga retry memakai sesi yang
   sama (bukan membuat sesi yatim kedua). `POST /api/chats/new` sendiri tidak
   dibuat idempoten di slice ini.
3. **Status `409` tidak dipakai.** Karena (1) menyelesaikan kasus "sedang
   diproses" dan "gagal" dengan cara yang sama, tidak perlu varian `ApiError`
   baru maupun perubahan `apiCall` yang dipakai bersama auth.
4. **`error` tidak ditambahkan ke state.** Pesan spesifik per jenis error masuk
   FE-09; slice ini memakai `failed` + `ChatErrorCard` yang sudah ada.
5. **Tidak ada framework test baru.** Backend belum punya script test dan
   Android belum punya source set unit test; menambah jest/supertest atau
   JVM-test setup adalah perubahan tersendiri. Verifikasi slice ini:
   `npm run migrate` dua kali, lalu skrip curl berurutan dengan
   `client_message_id` sama (dua request, cek `SELECT count(*)` = 1 user + 1 bot),
   plus uji manual aplikasi di HP/emulator. Perintah dan hasilnya ditulis di PR.
6. **`client_message_id` sama dengan teks berbeda** mengembalikan balasan yang
   tersimpan (replay tidak memvalidasi teks). Dicatat sebagai known limitation;
   klien hanya memakai ulang id untuk retry pesan yang sama.

## Yang diserahkan ke builder

- Nama paket/nama kelas DTO dan posisi file persisnya.
- Bentuk `ChatViewModel.factory` mengikuti pola `AuthViewModel.factory`.
- Apakah `MockChatRepository` dipertahankan sebagai implementasi penuh atau
  disederhanakan (asalkan masih bisa dipakai preview).
- Detail skrip verifikasi idempotency (curl/Node) dan di mana disimpan.

## Risiko

| Risiko | Mitigasi |
|---|---|
| Dua request kembar bersamaan memanggil Gemini dua kali | Hanya satu baris bot yang tersimpan; response memakai baris yang menang. Boros, tidak merusak data |
| Replay kehilangan sitasi | Diterima (keputusan #3); ditulis sebagai known limitation di handoff |
| Replay dengan id sama tapi teks berbeda | Mengembalikan balasan lama; klien hanya memakai ulang id untuk retry |
| Sesi lazily yatim bila `send` gagal | `sessionId` ikut di `ChatOutcome.Failure` dan disimpan ViewModel |
| `sessionId` hilang saat proses mati | FE-07 menyimpan `sessionId`; slice ini hanya di memori ViewModel |
| Perangkat tidak bisa menjangkau backend | `adb reverse tcp:5000 tcp:5000` + `-PAPI_BASE_URL=http://127.0.0.1:5000` |
