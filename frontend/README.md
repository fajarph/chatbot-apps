# Chatbot AI Mobile

Aplikasi chat AI untuk Android, dibangun dengan Kotlin + Jetpack Compose (Material 3).

## Status

- Struktur proyek, tema, dan alur chat sudah berjalan.
- Auth, chat streaming dengan lampiran file/gambar, riwayat, pencarian, materi RPS,
  edit profil, dan notifikasi memakai backend sungguhan (`Retrofit` + token
  terenkripsi di DataStore); reconnect otomatis saat backend/ngrok pulih.
- Notifikasi memakai backend sungguhan: daftar, badge belum dibaca, dan tandai dibaca.
- Tampilan masih memakai palet sementara; token visual final menunggu akses ke file Figma.

## Menjalankan

Panduan setup lengkap untuk backend dan Android ada di
[`../docs/SETUP.md`](../docs/SETUP.md).

1. Buka folder ini di Android Studio (Ladybug atau lebih baru).
2. Pastikan **Gradle JDK** diset ke JDK 21:
   `Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK`.
   `gradle.properties` sudah menunjuk ke `C:/Users/fajar/.jdks/temurin-21`; hapus baris
   `org.gradle.java.home` jika JDK tersebut tidak ada di mesin lain.
3. Sync, lalu Run `app` ke emulator/device (minSdk 24).

Build dari terminal:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:installDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Struktur

```
app/src/main/java/com/chatbotai/mobile/
├── MainActivity.kt
├── data/
│   ├── ChatRepository.kt        # kontrak sumber balasan
│   ├── MockChatRepository.kt    # implementasi sementara (streaming palsu)
│   ├── MockData.kt              # seluruh konten demo
│   └── model/                   # ChatMessage, Conversation, Material, dll.
└── ui/
    ├── NetbotApp.kt             # NavHost dan wiring antar layar
    ├── AppViewModel.kt          # state global (masih mock)
    ├── navigation/Routes.kt
    ├── splash/, onboarding/, auth/, chat/, history/, search/,
    ├── materials/, profile/, settings/, notifications/
    ├── components/              # komponen bersama (top bar, composer, dsb.)
    ├── icons/
    └── theme/
```

## Integrasi backend

Backend (`../backend/backend`) sudah menyediakan API nyata. Kontrak lengkap,
pemetaan model, dan rencana kerjanya ada di `../PRD.md`.

**URL backend untuk HP fisik (domain ngrok tetap):**

```powershell
.\gradlew.bat :app:installDebug -PAPI_BASE_URL=https://direction-stylishly-jubilant.ngrok-free.dev
```

Atau jalankan semua dari root repo: `.\scripts\run-dev.ps1` (backend + ngrok +
install APK). Backend listen di port `5001`, jadi tunnel harus
`ngrok http 5001 --url https://direction-stylishly-jubilant.ngrok-free.dev`.

Kalau backend sudah di-deploy ke Render, arahkan build ke URL service Render tanpa
ngrok: ganti `releaseApiBaseUrl` di `app/build.gradle.kts`, atau timpa saat build
dengan `-PAPI_BASE_URL=https://chatbot-jaringan-api.onrender.com` (sesuaikan nama
service). Detail deploy ada di
[`../docs/DEPLOY-RENDER.md`](../docs/DEPLOY-RENDER.md).


Ringkasan yang relevan untuk adapter:

- `POST /api/auth/login` dan `POST /api/auth/register` mengembalikan `token` JWT
  (berlaku 7 hari) yang harus dikirim sebagai `Authorization: Bearer <token>`.
- `POST /api/chats/new` membuat sesi, `POST /api/chat` mengirim
  `{ session_id, message }` dan mengembalikan balasan **sekaligus** (bukan SSE),
  bersama `sessionTitle`, `source`, dan `references`.
- `GET /api/chats` dan `GET /api/chats/:id` mengisi riwayat.

`ChatRepository.reply(prompt): Flow<String>` saat ini tidak bisa membawa `source` dan
`references`; ubah kontraknya saat membuat adapter nyata. Aplikasi juga belum punya
izin `INTERNET`, dependency HTTP, atau penyimpanan token — semuanya masih harus
ditambahkan sebelum `MockChatRepository()` bisa diganti.
