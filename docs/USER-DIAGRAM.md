# Diagram Pengguna — SiRPS

Dokumen ini memetakan **aktor**, **use case**, dan **alur pengguna** aplikasi Chatbot AI
Jaringan Komputer. Isi diagram mengikuti kondisi kode per Sprint 1 (auth sudah
end-to-end; chat/riwayat/materi di mobile masih mock) dan kontrak API di `PRD.md`.

Legenda status:

| Simbol | Arti |
|---|---|
| ✅ | Aktif end-to-end (UI + API) |
| 🟡 | Backend siap, UI mobile masih mock / belum terhubung |
| ⚪ | Di luar scope v1 (mock atau belum ada) |

---

## 1. Aktor

| Aktor | Tipe | Deskripsi |
|---|---|---|
| **Mahasiswa** | Primer | Pengguna utama: bertanya ke AI, membaca jawaban + sitasi, mengelola riwayat dan materi. |
| **Admin** | Primer | Pengelola RPS: mengunggah PDF RPS yang menjadi konteks seluruh jawaban. Tidak ada UI admin di mobile; akses lewat API/Postman. |
| **Penyedia LLM (Gemini/DeepSeek)** | Sistem eksternal | Penyedia model bahasa untuk menghasilkan jawaban (RAG + fallback). Dipilih lewat env `AI_PROVIDER`; tidak digambar sebagai aktor pengguna. |
| **PostgreSQL** | Sistem pendukung | Menyimpan user, sesi, pesan, materi, chunk, dan topik RPS. |

Catatan: role admin **tidak bisa dibuat lewat API**; harus diubah manual di database
(`UPDATE users SET role = 'admin' ...`), lalu admin login ulang karena role melekat di JWT.

---

## 2. Use Case Diagram

![Use case SiRPS: aktor Mahasiswa dan Admin](diagrams/use-case-netbot.png)

Sumber: [`diagrams/use-case-netbot.dot`](diagrams/use-case-netbot.dot). Diagram hanya
menampilkan aktor pengguna; penyedia LLM (Gemini/DeepSeek) dan PostgreSQL adalah
sistem pendukung, bukan pengguna.

Legenda: elips biru = sudah berjalan atau backend sudah siap; elips abu putus-putus =
UI masih mock / scope P1; elips kuning = khusus admin (saat ini API-only). Status per
use case ada di bagian 5.

Keterangan relasi:

- `UC06 → UC07`: setiap pertanyaan yang berhasil selalu menghasilkan jawaban; sitasi
  hanya muncul bila respons `source = "material"`.
- `UC05 → UC06` (`extend`): sesi baru hanya dibuat bila belum ada sesi aktif
  (`POST /api/chats/new`).
- `UC11 → UC10` (`include`): membuka sesi lama selalu melewati daftar sesi.
- Setelah upload RPS, status dokumen dapat dicek terpisah lewat `GET /api/admin/rps/latest`;
  parsing topik berjalan *fire-and-forget*.

---

## 3. User Journey — Mahasiswa

![User journey mahasiswa](diagrams/alur-mahasiswa.png)

PNG untuk laporan: [`diagrams/alur-mahasiswa.png`](diagrams/alur-mahasiswa.png).

<details>
<summary>Sumber Mermaid</summary>

```mermaid
flowchart TD
    S([Buka aplikasi]) --> T{Token tersimpan?}

    T -- Tidak --> OB[Onboarding] --> AUTH[Login / Registrasi]
    AUTH -- sukses --> HOME[Layar Chat]
    AUTH -- gagal --> ERR1[Tampilkan error] --> AUTH

    T -- Ya --> ME[GET /api/auth/me]
    ME -- 200 --> HOME
    ME -- 401 --> HAPUS[Hapus token] --> AUTH
    ME -- offline / 5xx --> RETRY[Tampilkan retry<br/>token tidak dihapus] --> ME

    HOME --> Q[Ketik pertanyaan]
    Q --> SESI{Sesi aktif?}
    SESI -- Belum --> NEW[POST /api/chats/new] --> KIRIM
    SESI -- Sudah --> KIRIM[POST /api/chat]
    KIRIM --> LOAD[Indikator menyusun jawaban]
    LOAD --> RES{Respons}

    RES -- material --> CIT[Jawaban + sitasi slide]
    RES -- fallback --> GEN[Jawaban umum berbasis RPS]
    RES -- 401 --> HAPUS
    RES -- 502 / 503 / offline --> FAIL[Kartu error + tombol retry] --> KIRIM

    CIT --> HIST[Buka History]
    GEN --> HIST
    HIST --> LIST[GET /api/chats]
    LIST --> OPEN[Pilih sesi<br/>GET /api/chats/:id]
    OPEN --> DEL[Hapus sesi<br/>DELETE /api/chats/:id]

    HOME --> SET[Settings] --> OUT[Logout] --> HAPUS2[Hapus token] --> AUTH
```

</details>

Perilaku penting yang perlu dijaga di UI:

1. Pesan user disimpan backend **sebelum** AI dipanggil; kalau AI gagal, pesan tetap ada.
2. Judul sesi berubah otomatis dari pesan pertama (maks. 50 karakter).
3. Tidak ada streaming; timeout minimal 60 detik dan indikator harus jujur.
4. Retry saat ini berpotensi menduplikasi pesan user sampai `client_message_id`
   (B8) diterapkan.
5. Sitasi tidak persisten; membuka sesi lama hanya menampilkan teks.

---

## 4. User Journey — Admin

![User journey admin](diagrams/alur-admin.png)

PNG untuk laporan: [`diagrams/alur-admin.png`](diagrams/alur-admin.png).

<details>
<summary>Sumber Mermaid</summary>

```mermaid
flowchart LR
    A([Login admin]) --> B[Upload RPS PDF<br/>POST /api/admin/upload-rps]
    B --> C[Ekstraksi teks<br/>simpan rps_documents]
    C --> D[Parsing topik<br/>fire-and-forget]
    D --> E{Topik valid?}
    E -- Ya --> F[rps_topics diganti]
    E -- Tidak --> G[Data lama dipertahankan<br/>tanpa error ke client]
    F --> H[RPS jadi konteks semua chat]
    G --> H
    H --> I[Cek status<br/>GET /api/admin/rps/latest]
```

</details>

Batas kewenangan:

- Upload RPS: `admin` saja, field multipart `rpsFile`, hanya PDF, maks. 20 MB.
- Rechunk materi: `admin` saja sejak BE-03.
- Topik hasil parsing bisa kosong beberapa saat setelah upload; mobile tidak boleh
  menganggapnya error.

---

## 5. Use Case → Endpoint → Status

| ID | Use case | Aktor | Endpoint | Status |
|---|---|---|---|---|
| UC01 | Registrasi akun | Mahasiswa | `POST /api/auth/register` | ✅ |
| UC02 | Login | Mahasiswa, Admin | `POST /api/auth/login` | ✅ |
| UC03 | Logout | Mahasiswa, Admin | — (hapus token di client) | ✅ |
| UC04 | Validasi sesi saat buka app | Mahasiswa | `GET /api/auth/me` | ✅ |
| UC05 | Mulai sesi chat baru | Mahasiswa | `POST /api/chats/new` | 🟡 |
| UC06 | Kirim pertanyaan | Mahasiswa | `POST /api/chat` | 🟡 |
| UC07 | Lihat jawaban + sitasi slide | Mahasiswa | respons `POST /api/chat` (`references`) | 🟡 |
| UC08 | Hentikan jawaban berjalan | Mahasiswa | — (cancel request client) | 🟡 |
| UC09 | Ulangi jawaban gagal | Mahasiswa | `POST /api/chat` | 🟡 |
| UC10 | Lihat daftar sesi | Mahasiswa | `GET /api/chats` | 🟡 |
| UC11 | Buka sesi lama | Mahasiswa | `GET /api/chats/:id` | 🟡 |
| UC12 | Hapus sesi | Mahasiswa | `DELETE /api/chats/:id` | 🟡 |
| UC13 | Upload materi | Mahasiswa | `POST /api/materials/upload` | 🟡 |
| UC14 | Lihat daftar materi sesi | Mahasiswa | `GET /api/materials?conversationId=` | 🟡 |
| UC15 | Lihat detail materi | Mahasiswa | `GET /api/materials/:id` | 🟡 |
| UC16 | Hapus materi | Mahasiswa | `DELETE /api/materials/:id` | 🟡 |
| UC17 | Lihat profil | Mahasiswa | `GET /api/auth/me` | 🟡 |
| UC18 | Edit profil | Mahasiswa | — (belum ada `PATCH /api/auth/me`, B9) | ⚪ |
| UC19 | Pengaturan aplikasi | Mahasiswa | — (lokal) | ⚪ |
| UC20 | Upload RPS PDF | Admin | `POST /api/admin/upload-rps` | ✅ (API) |
| UC21 | Lihat RPS terbaru | Admin | `GET /api/admin/rps/latest` | ✅ (API) |
| UC22 | Rechunk materi | Admin | `POST /api/materials/rechunk` | ✅ (API) |

Status ✅ untuk UC20–UC22 berarti API berjalan; **belum ada UI admin** di aplikasi Android.

---

## 6. Catatan Pemeliharaan

- Label batas sistem di diagram memakai `SiRPS`; nama file `use-case-netbot.*` sengaja
  dipertahankan. Ganti label di semua diagram jika nama produk berubah lagi.
- Jika integrasi chat selesai (Sprint 2), ubah status 🟡 pada UC05–UC17 menjadi ✅.
- Jika `client_message_id` (B8) diterapkan, tambahkan catatan idempotency pada UC09.
- Diagram ini hanya dokumentasi; tidak ada kode yang dihasilkan dari sini.
- Ekspor ulang PNG: `pwsh docs/diagrams/render.ps1` (butuh internet, memakai Kroki).
  Hasil ada di `docs/diagrams/`.
