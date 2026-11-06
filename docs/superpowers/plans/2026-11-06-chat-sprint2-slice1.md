# Sprint 2 Slice 1 (BE-07 + FE-06) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `POST /api/chat` menjadi idempoten lewat `client_message_id`, dan aplikasi Android mengirim/menerima chat nyata dari backend (mock bukan default).

**Architecture:** Backend menambah satu kolom nullable + dua partial unique index pada `chat_messages`; controller memakai `ON CONFLICT DO NOTHING`, lalu replay dari baris bot tersimpan atau menjalankan ulang pipeline bila percobaan sebelumnya gagal. Android menambah layer Retrofit (`ChatApi` + DTO), `RemoteChatRepository`, dan `ChatViewModel` yang menyimpan `sessionId` serta memakai ulang `clientMessageId` saat retry.

**Tech Stack:** Node.js/Express + PostgreSQL (Neon), Kotlin + Jetpack Compose, Retrofit + kotlinx.serialization, manual DI (`AppContainer`).

**Spec:** `docs/superpowers/specs/2026-11-06-chat-sprint2-design.md`

## Global Constraints

- Kontrak response `POST /api/chat` tidak berubah: `{ reply, source, sessionTitle, materialsUsed?, references }`; `source ∈ {material, fallback}`; `references` selalu array. Tidak ada status HTTP baru.
- `client_message_id`: opsional, string, 1..64 karakter setelah trim; di luar itu `400`.
- Migrasi idempoten: `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` + `CREATE UNIQUE INDEX IF NOT EXISTS`; `npm run migrate` harus sukses dua kali.
- Backend non-streaming; `ApiClient` sudah memakai `readTimeout` 60 detik.
- Android: tanpa framework DI baru, tanpa dependency baru; pakai `ApiResult`/`apiCall`/`ApiError` yang sudah ada.
- Tidak menambah framework test (keputusan design §Keputusan 5). Verifikasi = perintah dengan hasil yang bisa dibaca.
- Semua perubahan lewat branch + PR; `main` dijaga `.githooks/pre-push`. Bahasa komentar/dokumen: Indonesia, mengikuti gaya repo.
- Path build Android: semua perintah Gradle dijalankan dari `frontend/`; perintah backend dari `backend/backend/`.

## Review Focus

1. Retry setelah `502/503` memakai `client_message_id` yang sama harus **melanjutkan** (membuat balasan), bukan menduplikasi pesan user dan bukan menolak permanen.
2. `client_message_id` milik sesi/user lain, atau sesi yang bukan milik user, harus tetap `404` — jalur idempotency tidak boleh melewati pengecekan kepemilikan.
3. Dua request kembar bersamaan: hanya satu baris bot tersimpan; response kedua sama isinya dengan yang tersimpan.
4. `newChat()` setelah pesan gagal harus mengosongkan `sessionId`, supaya pesan berikutnya tidak nyasar ke sesi lama.
5. Perangkat tanpa jaringan: muncul bubble gagal (`failed`) dan token **tidak** dihapus; hanya `401` yang membersihkan sesi.

---

### Task 1: Rapikan dokumen yang menggantung (PR terpisah)

**Files:**
- Modify: `README.md` (sudah ada perubahan lokal: tambah baris `docs/USER-DIAGRAM.md`)
- Modify: `docs/SETUP.md` (sudah ada perubahan lokal: bagian 8 skill agent)
- Create (sudah ada, belum ter-track): `docs/USER-DIAGRAM.md`, `docs/diagrams/`
- Create: `docs/superpowers/specs/2026-11-06-chat-sprint2-design.md`, `docs/superpowers/plans/2026-11-06-chat-sprint2-slice1.md`

**Interfaces:**
- Consumes: tidak ada.
- Produces: branch `main` bersih; PR docs ter-merge sebelum branch fitur dibuat.

- [ ] **Step 1: Buat branch dan periksa isi yang akan di-commit**

```powershell
git switch -c docs/sprint2-notes
git status --short
git diff --stat
```

Expected: hanya file dokumen di atas yang muncul.

- [ ] **Step 2: Commit**

```powershell
git add README.md docs/SETUP.md docs/USER-DIAGRAM.md docs/diagrams docs/superpowers
git commit -m "docs: catatan setup skill, user diagram, design dan plan Sprint 2"
```

- [ ] **Step 3: Push dan buat PR**

```powershell
git push -u origin docs/sprint2-notes
gh pr create --title "docs: catatan setup skill, user diagram, design dan plan Sprint 2" --body "Dokumen pendukung Sprint 2. Tidak ada perubahan kode."
```

- [ ] **Step 4: Merge PR dan kembali ke main**

```powershell
gh pr merge --squash --delete-branch
git switch main
git pull
```

Expected: `git status --short` kosong; `git log --oneline -1` menampilkan commit docs.

---

### Task 2: Migrasi `client_message_id` + partial unique index

**Files:**
- Modify: `backend/backend/src/config/migrate.js` (setelah blok `CREATE TABLE IF NOT EXISTS chat_messages`, sekitar baris 54-62)

**Interfaces:**
- Consumes: tidak ada.
- Produces: kolom `chat_messages.client_message_id VARCHAR(64)` nullable; index `uq_chat_messages_client_user` dan `uq_chat_messages_client_bot`.

- [ ] **Step 1: Buat branch backend**

```powershell
git switch -c sprint2/be-07-idempotency
```

Expected: branch baru dari `main` yang sudah bersih setelah Task 1.

- [ ] **Step 2: Tambahkan migrasi**

Sisipkan tepat setelah blok `chat_messages` (sebelum komentar `// Index untuk performa query`):

```sql
ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS client_message_id VARCHAR(64);
CREATE UNIQUE INDEX IF NOT EXISTS uq_chat_messages_client_user
  ON chat_messages (session_id, client_message_id)
  WHERE client_message_id IS NOT NULL AND sender = 'user';
CREATE UNIQUE INDEX IF NOT EXISTS uq_chat_messages_client_bot
  ON chat_messages (session_id, client_message_id)
  WHERE client_message_id IS NOT NULL AND sender = 'bot';
```

- [ ] **Step 3: Jalankan migrasi dua kali**

```powershell
cd backend/backend
npm run migrate
npm run migrate
```

Expected: dua-duanya sukses tanpa error `column/index already exists`.

- [ ] **Step 4: Verifikasi kolom dan index ada**

```powershell
node -e 'const p=require("./src/config/database");(async()=>{const c=await p.query("select column_name,character_maximum_length from information_schema.columns where table_name=$1 and column_name=$2",["chat_messages","client_message_id"]);const i=await p.query("select indexname from pg_indexes where tablename=$1 and indexname like $2 order by 1",["chat_messages","uq_chat_messages_client%"]);console.log(c.rows,i.rows);await p.end()})()'
```

Expected: satu baris kolom dengan `character_maximum_length: 64`, dan dua index.

- [ ] **Step 5: Commit**

```powershell
git add src/config/migrate.js
git commit -m "feat(backend): kolom client_message_id + partial unique index (BE-07)"
```

---

### Task 3: Skrip verifikasi idempotency (gagal dulu)

**Files:**
- Create: `backend/backend/scripts/verify-chat-idempotency.js`

**Interfaces:**
- Consumes: branch `sprint2/be-07-idempotency` (dari Task 2), server lokal di `http://127.0.0.1:5000`, akun uji `qaui@example.com` / `rahasia123` dan `qa.ui@example.com` / `rahasia123`, serta `pool` dari `../src/config/database`.
- Produces: skrip yang exit code 0 hanya bila semua pemeriksaan lulus; dipakai lagi di Task 4.

- [ ] **Step 1: Tulis skrip**

Perilaku yang harus diperiksa, berurutan, dan mencetak `PASS`/`FAIL` per baris.
**Setiap pemeriksaan tetap dijalankan walau ada yang gagal**, dan skrip baru
berhenti di akhir dengan ringkasan `PASS n/m` (supaya bisa dipakai sebagai
"merah" di Task 3 dan "hijau" di Task 4):

1. `POST /api/auth/login` (`qaui@example.com`) → simpan token.
2. `POST /api/chats/new` → `sessionId`.
3. `POST /api/chat` dua kali dengan `client_message_id: "verify-1"` dan `message` sama.
   - Kedua response `200` dan `reply` identik.
   - `SELECT count(*) FROM chat_messages WHERE session_id=$1 AND client_message_id='verify-1'` → `{user:1, bot:1}`.
4. Tiga request bersamaan (`Promise.all`) dengan `client_message_id: "verify-2"`:
   - hanya satu baris `user` dan satu baris `bot` untuk id itu.
5. Hapus baris bot `verify-1`, lalu kirim ulang id `verify-1` → membuat baris bot baru (`200`), `count(*)` bot kembali 1 (membuktikan jalur "percobaan sebelumnya gagal").
6. `client_message_id` 65 karakter → `400`.
7. Login sebagai `qa.ui@example.com`, lalu kirim `POST /api/chat` dengan `session_id` milik user pertama → `404`.
8. Reset: `DELETE FROM chat_messages WHERE session_id=$1 AND client_message_id IN ('verify-1','verify-2')` dan hapus sesinya lewat `DELETE /api/chats/:id`.

Gunakan `fetch` bawaan Node 18+; jangan menambah dependency. Cetak ringkasan `PASS n/m`; `process.exitCode = 1` bila ada yang gagal.

- [ ] **Step 2: Jalankan — harus GAGAL di pemeriksaan 3**

```powershell
cd backend/backend
npm run dev   # terminal lain, biarkan berjalan
node scripts/verify-chat-idempotency.js
```

Expected: FAIL pada pemeriksaan 3 (`user:2` karena controller belum idempoten), exit code 1.

- [ ] **Step 3: Commit**

```powershell
git add scripts/verify-chat-idempotency.js
git commit -m "test(backend): skrip verifikasi idempotency chat (merah)"
```

---

### Task 4: Controller idempoten

**Files:**
- Modify: `backend/backend/src/controllers/chatController.js` (`sendMessage`, baris 81-189)

**Interfaces:**
- Consumes: branch `sprint2/be-07-idempotency` (Task 2 dan Task 3); kolom dan index dari Task 2; perilaku `generateAnswer(aiQuestion, history, sessionId)` dan `GeminiError` yang sudah ada.
- Produces: `sendMessage` menerima `client_message_id` opsional; tetap mengembalikan bentuk response yang sama.

- [ ] **Step 1: Validasi body**

Setelah validasi `session_id`/`message` yang ada, tambahkan: bila `client_message_id` tidak null/undefined, `String(client_message_id).trim()` harus 1..64 karakter; kalau tidak → `400 { message: 'client_message_id tidak valid' }`. Simpan sebagai `clientMessageId` (`null` bila tidak dikirim).

- [ ] **Step 2: Insert user row yang tahan duplikat**

Ganti `INSERT INTO chat_messages (session_id, sender, message) VALUES (...)` untuk pesan user dengan:

```sql
INSERT INTO chat_messages (session_id, sender, message, client_message_id)
VALUES ($1, 'user', $2, $3)
ON CONFLICT DO NOTHING
RETURNING id
```

Simpan hasilnya: `insertedUser = result.rows[0] ?? null`.

- [ ] **Step 3: Cabang replay**

Bila `clientMessageId` terisi dan `insertedUser` null:

- Query baris bot: `SELECT message FROM chat_messages WHERE session_id=$1 AND client_message_id=$2 AND sender='bot' ORDER BY id LIMIT 1`.
- Ada → `return res.json({ reply: row.message, source: 'fallback', sessionTitle: <judul sesi dari sessionCheck>, references: [] })` **tanpa** memanggil `generateAnswer`.
- Tidak ada → lanjut ke pipeline (Step 4) memakai `session` yang sudah dibaca; **jangan** insert user row lagi.

Bila `clientMessageId` kosong → perilaku lama (selalu lanjut pipeline).

- [ ] **Step 4: Simpan baris bot yang tahan konflik**

Ganti insert bot di akhir dengan:

```sql
INSERT INTO chat_messages (session_id, sender, message, client_message_id)
VALUES ($1, 'bot', $2, $3)
ON CONFLICT DO NOTHING
RETURNING id
```

Bila tidak ada baris kembali (request kembar menang), baca baris bot tersimpan dengan query yang sama seperti Step 3 dan pakai `message`-nya sebagai `reply` pada response. `source`, `materialsUsed`, dan `references` tetap dari hasil generate request ini (tidak disimpan per baris — known limitation).

- [ ] **Step 5: Jalankan skrip verifikasi — harus PASS**

```powershell
node scripts/verify-chat-idempotency.js
```

Expected: `PASS 8/8`, exit code 0.

- [ ] **Step 6: Cek regresi jalur lama (tanpa `client_message_id`)**

Kirim satu pesan tanpa field itu lewat skrip/curl, lalu pastikan `200` dan dua baris baru (user + bot) muncul.

- [ ] **Step 7: Commit**

```powershell
git add src/controllers/chatController.js
git commit -m "feat(backend): idempotency client_message_id pada POST /api/chat (BE-07)"
```

- [ ] **Step 8: Push, buat PR, merge**

```powershell
git push -u origin sprint2/be-07-idempotency
gh pr create --title "feat(backend): idempotency client_message_id (BE-07)" --body "Migrasi + partial unique index; replay mengembalikan balasan tersimpan, percobaan gagal dilanjutkan. Verifikasi: npm run migrate 2x, node scripts/verify-chat-idempotency.js (PASS 8/8)."
gh pr merge --squash --delete-branch
git switch main
git pull
```

Expected: PR `MERGED`, kembali ke `main` yang memuat commit BE-07.

---

### Task 5: DTO + `ChatApi` + wiring `ApiClient`

**Files:**
- Create: `frontend/app/src/main/java/com/chatbotai/mobile/data/remote/ChatApi.kt`
- Modify: `frontend/app/src/main/java/com/chatbotai/mobile/data/remote/ApiClient.kt:53-54` (tambah `val chat`)

**Interfaces:**
- Consumes: `ApiJson` (`ignoreUnknownKeys`, `explicitNulls=false`).
- Produces:
  - `interface ChatApi { suspend fun createSession(): SessionEnvelopeDto; suspend fun send(body: ChatRequestDto): ChatResponseDto }`
  - `ChatRequestDto(sessionId: Long, message: String, clientMessageId: String)` dengan `@SerialName("session_id")`, `@SerialName("client_message_id")`
  - `ChatResponseDto(reply: String, source: String? = null, sessionTitle: String? = null, materialsUsed: List<String>? = null, references: List<ReferenceDto>? = null)`
  - `ReferenceDto(materialTitle: String? = null, displayLabel: String? = null, slideNumbers: List<Int>? = null)`
  - `SessionEnvelopeDto(session: SessionDto)`, `SessionDto(id: Long, title: String? = null)`

- [ ] **Step 1: Buat branch frontend**

```powershell
git switch -c sprint2/fe-06-remote-chat
```

Expected: branch baru dari `main` yang sudah memuat BE-07.

- [ ] **Step 2: Tulis `ChatApi.kt`**

Ikuti gaya `AuthApi.kt` (satu file berisi interface + DTO `@Serializable`). Path endpoint: `@POST("api/chats/new")` dan `@POST("api/chat")`. Jangan menambah DTO untuk endpoint yang belum dipakai (list/detail/delete sesi).

- [ ] **Step 3: Daftarkan di `ApiClient`**

Tambahkan setelah `val auth`: `val chat: ChatApi = retrofit.create(ChatApi::class.java)`.

- [ ] **Step 4: Compile**

```powershell
cd frontend
.\gradlew.bat :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit**

```powershell
git add app/src/main/java/com/chatbotai/mobile/data/remote/ChatApi.kt app/src/main/java/com/chatbotai/mobile/data/remote/ApiClient.kt
git commit -m "feat(android): ChatApi + DTO chat (FE-06)"
```

---

### Task 6: Repository chat nyata + container

**Files:**
- Create: `frontend/app/src/main/java/com/chatbotai/mobile/data/model/ChatOutcome.kt`
- Create: `frontend/app/src/main/java/com/chatbotai/mobile/data/RemoteChatRepository.kt`
- Modify: `frontend/app/src/main/java/com/chatbotai/mobile/data/ChatRepository.kt` (ganti isi interface)
- Modify: `frontend/app/src/main/java/com/chatbotai/mobile/data/MockChatRepository.kt` (implementasi interface baru, tanpa `delay`)
- Modify: `frontend/app/src/main/java/com/chatbotai/mobile/NetbotApplication.kt` (`AppContainer`)
- Modify: `frontend/app/src/main/java/com/chatbotai/mobile/ui/chat/ChatViewModel.kt` (hanya call site, agar compile; perilaku penuh di Task 7)

**Interfaces:**
- Consumes: branch `sprint2/fe-06-remote-chat` (dari Task 5), `ChatApi` dari Task 5, `apiCall`/`ApiResult`/`ApiError` dari `data/remote/ApiError.kt`.
- Produces:
```kotlin
data class ChatReply(val reply: String, val source: String?, val sessionTitle: String?)
sealed interface ChatOutcome {
    data class Success(val sessionId: Long, val reply: ChatReply) : ChatOutcome
    data class Failure(val error: ApiError, val sessionId: Long?) : ChatOutcome
}
interface ChatRepository {
    suspend fun send(sessionId: Long?, prompt: String, clientMessageId: String): ChatOutcome
}
```
`AppContainer.chatRepository: ChatRepository` (default `RemoteChatRepository(apiClient.chat)`).

- [ ] **Step 1: Tulis model + interface**

`ChatOutcome.kt` berisi `ChatReply` dan `ChatOutcome` persis signature di atas. `ChatRepository.kt` menjadi satu fungsi `suspend fun send(...)` seperti di atas (hapus `reply(prompt): Flow<String>`).

- [ ] **Step 2: Tulis `RemoteChatRepository`**

Alur `send`:
1. `var id = sessionId`
2. Bila `id == null`: `apiCall { api.createSession() }`; `Failure` → `ChatOutcome.Failure(error, null)`; `Success` → `id = data.session.id`.
3. `apiCall { api.send(ChatRequestDto(id!!, prompt, clientMessageId)) }`; `Failure` → `ChatOutcome.Failure(error, id)`; `Success` → `ChatOutcome.Success(id, ChatReply(data.reply, data.source, data.sessionTitle))`.

- [ ] **Step 3: Tulis ulang `MockChatRepository`**

Implementasi `send`: petakan `prompt` ke teks contoh yang sudah ada (`answerFor`), tanpa `delay`; bila `prompt` mengandung `"offline"` → `ChatOutcome.Failure(ApiError.Network(IOException("NETBOT unreachable")), sessionId)`, selain itu `ChatOutcome.Success(sessionId ?: 1L, ChatReply(teks, "fallback", prompt.take(48)))`. Hapus `Flow`/`delay` yang tidak terpakai.

- [ ] **Step 4: Daftarkan di `AppContainer`**

Setelah `val authRepository = ...`: `val chatRepository: ChatRepository = RemoteChatRepository(apiClient.chat)`.

- [ ] **Step 5: Sesuaikan `ChatViewModel` agar compile**

Ganti pemanggilan `repository.reply(prompt).collect { }` dengan satu panggilan `repository.send(...)` dan set teks penuh dari `ChatOutcome.Success.reply.reply`; `Failure` → bubble `failed` seperti sekarang. Hapus buffer/`isStreaming` palsu dan `delay(1300)`. Detail penuh `sessionId`/`clientMessageId` dikerjakan di Task 7.

- [ ] **Step 6: Compile**

```powershell
cd frontend
.\gradlew.bat :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 7: Commit**

```powershell
git add app/src/main/java/com/chatbotai/mobile/data app/src/main/java/com/chatbotai/mobile/NetbotApplication.kt app/src/main/java/com/chatbotai/mobile/ui/chat/ChatViewModel.kt
git commit -m "feat(android): RemoteChatRepository + kontrak ChatOutcome (FE-06)"
```

---

### Task 7: `sessionId`, `clientMessageId`, factory, dan verifikasi di perangkat

**Files:**
- Modify: `frontend/app/src/main/java/com/chatbotai/mobile/ui/chat/ChatViewModel.kt`
- Modify: `frontend/app/src/main/java/com/chatbotai/mobile/ui/NetbotApp.kt:43-44,55` (pakai factory)

**Interfaces:**
- Consumes: branch `sprint2/fe-06-remote-chat` (Task 5 dan Task 6); `ChatRepository.send(sessionId: Long?, prompt: String, clientMessageId: String): ChatOutcome`.
- Produces: `ChatUiState` bertambah `sessionId: Long? = null`; `companion object { fun factory(container: AppContainer): ViewModelProvider.Factory }`.

- [ ] **Step 1: State dan peta `clientMessageId`**

Tambahkan `sessionId: Long? = null` ke `ChatUiState`. Tambahkan `private val clientIds = mutableMapOf<String, String>()` di ViewModel (kunci = `ChatMessage.id` pesan user).

- [ ] **Step 2: `send()` membuat id sekali per pesan**

Saat menambah bubble user, buat `val clientId = UUID.randomUUID().toString()` dan simpan `clientIds[userMessageId] = clientId`, lalu panggil `requestReply(text, userMessageId)`. `requestReply` mengambil `clientIds[messageId] ?: return`, memanggil `repository.send(state.sessionId, prompt, clientId)`, menyimpan `sessionId` dari `Success` maupun `Failure`, dan menambahkan bubble assistant dengan teks hasil atau menandai gagal.

- [ ] **Step 3: `retry()` memakai id yang sama**

`retry()` tidak membuat bubble user baru; ia memanggil ulang `requestReply(lastUserMessage.text, lastUserMessage.id)` sehingga `clientMessageId` dan `sessionId` yang tersimpan dipakai ulang. Hapus bubble `failed` seperti sekarang.

- [ ] **Step 4: `newChat()` mereset sesi**

`newChat()` mengosongkan `sessionId` (state baru) dan `clientIds`.

- [ ] **Step 5: Factory + wiring**

Di `ChatViewModel` tambahkan companion seperti `AuthViewModel`:
```kotlin
companion object {
    fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { ChatViewModel(container.chatRepository) }
    }
}
```
Di `NetbotApp`, `chatViewModel` **tidak lagi** default `viewModel()`: ambil `container` yang sudah ada lalu `val chatViewModel: ChatViewModel = viewModel(factory = ChatViewModel.factory(container))`. Hapus parameter default lama agar tidak ada jalur mock di produksi.

- [ ] **Step 6: Compile**

```powershell
cd frontend
.\gradlew.bat :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 7: Uji di perangkat**

```powershell
adb reverse tcp:5000 tcp:5000
cd frontend
.\gradlew.bat :app:installDebug -PAPI_BASE_URL=http://127.0.0.1:5000
```

Lalu di aplikasi: login `qaui@example.com` → kirim dua pesan → balasan nyata dari backend (bukan teks contoh) dan judul sesi berubah. Cek `GET /api/chats` menampilkan satu sesi baru.

- [ ] **Step 8: Uji kasus Review Focus 4 dan 5**

- Mode pesawat saat mengirim → bubble gagal muncul; aktifkan jaringan, tekan retry → balasan masuk, dan sesi **tidak** berganda (`SELECT count(*) FROM chat_sessions WHERE user_id=...` tidak bertambah).
- Setelah pesan gagal, tekan "chat baru" lalu kirim pesan → masuk ke sesi baru (bukan sesi lama), dan `retry` tidak tersedia untuk pesan lama.

- [ ] **Step 9: Commit, push, PR, merge**

```powershell
git add app/src/main/java/com/chatbotai/mobile/ui
git commit -m "feat(android): sesi lazy, retry idempoten, chat nyata jadi default (FE-06)"
git push -u origin sprint2/fe-06-remote-chat
gh pr create --title "feat(android): RemoteChatRepository + sesi lazy (FE-06)" --body "Mock bukan default; sessionId disimpan di state; retry memakai clientMessageId yang sama. Uji: compileDebugKotlin + alur chat di HP via adb reverse."
gh pr merge --squash --delete-branch
git switch main
git pull
```

---

## Catatan handoff setelah slice ini

- Replay tidak menyimpan `source`/`references` (keputusan #3) — catat di `docs/HANDOFF.md`.
- `POST /api/chats/new` belum idempoten; sesi bisa yatim bila pembuatan berhasil tapi `send` gagal di luar kendali klien. Ditutup oleh FE-07 (persist `sessionId`).
- FE-08 memakai `ChatResponseDto.references` yang sudah tersedia; FE-09 menambah pesan error per jenis.
