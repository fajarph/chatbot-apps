# Database Neon + DBeaver

Panduan memakai **Neon** (PostgreSQL cloud) sebagai database backend, dan **DBeaver**
sebagai klien SQL. Panduan PostgreSQL lokal tetap ada di
[`SETUP.md`](SETUP.md) bagian 2 — keduanya sama-sama didukung karena kode hanya
membaca variabel `DB_*`.

> Panduan ini ditulis dan diverifikasi pada 4 November 2026 dengan Neon CLI 8.18.0,
> PostgreSQL 18 di Neon, dan DBeaver yang terpasang di Windows.

## 1. Kapan memakai yang mana

| Kebutuhan | Neon | PostgreSQL lokal |
|---|---|---|
| Development harian tanpa internet | — | ✔ |
| Database staging/production | ✔ | — |
| Database per pull request (branching) | ✔ | — |
| Latensi query paling rendah saat ngoding | — (butuh jaringan) | ✔ |
| Tanpa instalasi server database | ✔ | — |

Keduanya memakai env yang sama (`DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`,
`DB_PASSWORD`), jadi berpindah hanya perlu mengubah `.env` lalu `npm run migrate`.

## 2. Prasyarat

- Akun Neon dan akses ke organisasi tempat project dibuat.
- Node.js (dipakai untuk memasang CLI lewat npm).
- Akses keluar ke port `5432` (beberapa jaringan kampus memblokirnya).

## 3. Pasang CLI dan login

```powershell
neon --version
# bila belum ada:
npm i -g neon
```

Login lewat browser. Langkah ini harus dilakukan manusia, bukan skrip otomatis:

```powershell
neon login
```

Cek identitas dan organisasi yang tersedia:

```powershell
neon me
neon orgs list
```

Catat `ID` organisasi (formatnya `org-...`). Jika organisasi yang Anda tuju tidak
muncul, berarti akun yang login berbeda — `neon logout` lalu login ulang.

## 4. Buat project dan database

```powershell
neon projects create --org-id <org-id> --name chatbot-apps --region-id aws-ap-southeast-1 --no-secrets
```

`--no-secrets` mencegah kredensial tercetak ke terminal/log. Region lain yang
tersedia bisa dilihat dengan `neon projects create --help` atau dashboard Neon.

Hubungkan folder repo ke project tersebut (jalankan dari root repo):

```powershell
neon link --project-id <project-id>
```

Perintah ini menulis dua artefak lokal (keduanya di-ignore git):

- `.neon` — metadata project/branch.
- `.env.local` — berisi `DATABASE_URL`, `DATABASE_URL_UNPOOLED`, `NEON_BRANCH`.

Buat database aplikasi:

```powershell
neon databases create --name chatbot_jaringan
neon databases list
```

Nama database harus sama dengan `DB_NAME` di `.env`.

## 5. Ambil kredensial dan isi `.env`

```powershell
# koneksi langsung (untuk migrasi & klien SQL)
neon connection-string --database-name chatbot_jaringan

# koneksi pooler (untuk runtime serverless)
neon connection-string --database-name chatbot_jaringan --pooled
```

Connection string berbentuk:

```text
postgresql://<user>:<password>@<host>:5432/<database>?sslmode=require
```

Petakan komponennya ke `backend/backend/.env`:

| Komponen connection string | Variabel `.env` |
|---|---|
| `<host>` | `DB_HOST` |
| `5432` | `DB_PORT` |
| `<database>` | `DB_NAME` |
| `<user>` (biasanya `neondb_owner`) | `DB_USER` |
| `<password>` | `DB_PASSWORD` |

Catatan penting:

- Aplikasi **tidak** membaca `.env.local` hasil `neon link`; aplikasi membaca
  `backend/backend/.env`.
- Jangan pernah commit `.env` atau `.env.local`. Keduanya sudah di-ignore.
- Jangan tempel password ke chat, issue, atau log.

## 6. Jalankan migrasi

```powershell
cd backend/backend
npm run migrate
```

Keluaran yang diharapkan:

```text
✅ Terhubung ke database PostgreSQL
🔄 Menjalankan migrasi database...
✅ Migrasi database selesai!
```

Migrasi membuat tabel: `users`, `chat_sessions`, `chat_messages`, `materials`,
`material_chunks`, `rps_documents`, `rps_topics`. Migrasi **tidak** membuat
database — database harus dibuat lebih dulu (langkah 4).

## 7. Menghubungkan DBeaver

1. **Database → New Database Connection → PostgreSQL → Next.**
2. Isi tab **Main**:
   - **Host**: endpoint **direct** dari `neon connection-string` (tanpa `-pooler`).
   - **Port**: `5432`.
   - **Database**: `chatbot_jaringan`.
   - **Username**: dari connection string (biasanya `neondb_owner`).
   - **Password**: dari connection string.
3. Buka tab **SSL**:
   - Centang **Use SSL**.
   - **SSL mode**: `require`.
4. **Test Connection** → **Finish**.

Jangan memakai host `-pooler` di DBeaver untuk DDL atau migrasi. Pooler berjalan
pada mode transaction sehingga operasi yang butuh sesi panjang (misalnya DDL
berantai, `SET`, atau advisory lock) bisa gagal atau berperilaku berbeda.

## 8. Direct vs pooler

| Host | Dipakai untuk | Catatan |
|---|---|---|
| `ep-xxx.<region>.aws.neon.tech` | `npm run migrate`, DBeaver, tooling | Satu koneksi = satu sesi penuh |
| `ep-xxx-pooler.<region>.aws.neon.tech` | Runtime API, terutama serverless (Vercel) | Banyak koneksi short-lived, hemat koneksi |

Untuk development lokal, direct sudah cukup. Untuk deployment serverless, gunakan
pooler agar tidak menghabiskan batas koneksi.

## 9. SSL

`backend/backend/src/config/database.js` selalu mengaktifkan SSL. Neon mewajibkan
SSL, jadi kombinasi ini aman dan tidak perlu konfigurasi tambahan.

Bila nanti tersedia env `DB_SSL` (tiket BE-05), nilainya **harus tetap `true`**
saat memakai Neon. `DB_SSL=false` hanya untuk PostgreSQL lokal yang SSL-nya mati.

## 10. Branch database per pull request (opsional)

Neon mendukung branch database, sehingga satu PR bisa punya salinan skema sendiri:

```powershell
neon branches create --name <nama-branch>
neon branches list
neon connection-string <nama-branch> --database-name chatbot_jaringan
```

Setiap branch punya connection string sendiri; jalankan `npm run migrate` terhadap
branch tersebut bila perlu. Hapus branch setelah PR selesai agar tidak menumpuk.
Ini opsional — untuk MVP, satu database `main` sudah cukup.

## 11. Troubleshooting

| Gejala | Penyebab umum | Solusi |
|---|---|---|
| `password authentication failed` | Password disalin sebagian, atau karakter khusus tidak di-escape | Ambil ulang lewat `neon connection-string`, salin utuh |
| `too many connections` | Terlalu banyak koneksi langsung (mis. serverless tanpa pooler) | Pakai host `-pooler` untuk runtime |
| `terminating connection due to administrator command` | Compute Neon autosuspend saat idle | Ulangi request; koneksi pertama setelah idle memang lebih lambat |
| `The server does not support SSL connections` | Menunjuk PostgreSQL lokal tanpa SSL, bukan Neon | Cek `DB_HOST`; lihat [`SETUP.md`](SETUP.md) troubleshooting (a) |
| `database "chatbot_jaringan" does not exist` | Database belum dibuat di project Neon | `neon databases create --name chatbot_jaringan` |
| Migrasi jalan tetapi tabel tidak ada di DBeaver | DBeaver terhubung ke database/branch lain | Cek `Database` dan `Branch` pada koneksi |

## 12. Keamanan

- File `.neon`, `.env.local`, dan `.env` tidak boleh masuk git. Ketiganya sudah
  di-ignore.
- Untuk MCP/agent, pilih mode OAuth dan read-only, bukan API key:

  ```powershell
  neon mcp --agent opencode --oauth --read-only
  ```

  API key Neon berlaku untuk **seluruh akun dan semua organisasi**. Kalau pernah
  terlanjur dibuat atau bocor, cabut segera: `neon api-keys revoke <id>`.
- `.agents/` dan `skills-lock.json` hasil `neon init` juga di-ignore; buat ulang
  dengan `neon init` di mesin lain.

## 13. Referensi

- Dashboard Neon: <https://console.neon.tech>
- Dokumentasi Neon: <https://neon.com/docs>
- Panduan setup aplikasi: [`SETUP.md`](SETUP.md)
