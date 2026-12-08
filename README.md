<div align="center">

<img src="docs/img/banner.svg" alt="Miku Bot Launcher" width="100%"/>

# 🎤 Miku Bot Launcher

<img src="docs/img/logo.png" alt="Logo" width="96"/>

### Jalankan bot WhatsApp (Baileys) langsung dari satu APK — tanpa ngetik perintah di Termux 🚀

![Platform](https://img.shields.io/badge/Platform-Android%207%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Node](https://img.shields.io/badge/Node.js-Baileys-339933?style=for-the-badge&logo=nodedotjs&logoColor=white)
![Build](https://img.shields.io/badge/Build-GitHub%20Actions-2088FF?style=for-the-badge&logo=githubactions&logoColor=white)
![License](https://img.shields.io/badge/License-GPLv3-blue?style=for-the-badge)

*Konsepnya seperti launcher Minecraft Java (PojavLauncher): **unduh → atur → main**.* 🎮

</div>

---

## 📖 Daftar Isi

- [✨ Fitur Utama](#-fitur-utama)
- [🧠 Cara Kerja](#-cara-kerja)
- [📲 Layar Aplikasi](#-layar-aplikasi)
- [🖼️ Pratinjau](#️-pratinjau)
- [🛠️ Build APK (GitHub Actions)](#️-build-apk-github-actions)
- [🚀 Cara Pakai](#-cara-pakai)
- [📦 Format Script Bot](#-format-script-bot)
- [🗂️ Membuat Repo Script Sendiri](#️-membuat-repo-script-sendiri)
- [⚙️ Editor Pengaturan Otomatis](#️-editor-pengaturan-otomatis)
- [🔁 Restart Otomatis & Deteksi File](#-restart-otomatis--deteksi-file)
- [🪟 Monitor Floating](#-monitor-floating)
- [🧱 Struktur Proyek](#-struktur-proyek)
- [❓ FAQ & Troubleshooting](#-faq--troubleshooting)
- [⚠️ Catatan Jujur](#️-catatan-jujur)
- [🙏 Kredit & Lisensi](#-kredit--lisensi)

---

## ✨ Fitur Utama

| | Fitur | Keterangan |
|---|---|---|
| ⬇️ | **Unduh script dari GitHub** | Daftar bot diambil dari `index.json` di repo, seperti sistem skin VTuber. Tambah bot baru cukup upload zip ke repo. |
| 🧩 | **Pasang otomatis** | Ekstrak ke HOME Termux, jalankan `install-cmd.txt`, lalu `npm i` — semua tanpa ngetik. |
| 📝 | **Editor pengaturan ramah pemula** | `settings.mjs` / `.json` jadi formulir: kolom teks, saklar, daftar nomor. Komentar & format file tetap utuh. |
| 💻 | **Konsol modern** | Log langsung, QR tetap utuh, input stdin, tombol salin. |
| 🔑 | **Kartu kode pairing** | Kode pairing terdeteksi otomatis dan tampil besar dengan tombol **Salin**. |
| 🔁 | **Restart otomatis** | Bot crash / berhenti? Dijalankan lagi dengan jeda bertahap 3 → 60 detik. |
| 👀 | **Deteksi perubahan file** | Simpan script / pengaturan → bot dimuat ulang sendiri. Tidak perlu stop lalu start manual. |
| 📁 | **Pengelola berkas + editor kode** | Jelajah folder bot, buat / ubah nama / hapus, edit file; gambar tampil sebagai pratinjau, file biner tidak dibuka sebagai teks. Ada scrollbar yang bisa diseret. |
| 🪟 | **Monitor floating** | Panel kecil di atas aplikasi lain: status, log terakhir, tombol start/stop/restart. |
| 🔋 | **Tahan di latar belakang** | Foreground service + wake lock + Wi-Fi lock, plus opsi jalan otomatis saat HP menyala. |
| 🎨 | **Tampilan liquid glass** | Gaya kaca ala iOS dari proyek VTUBER-FLOAT, latar bisa diganti dari galeri. |

---

## 🧠 Cara Kerja

```mermaid
flowchart LR
    A[🌐 Repo GitHub<br/>index.json + zip] -->|unduh| B[📦 Launcher]
    B -->|ekstrak ke<br/>~/miku-bots/id| C[🗂️ Folder bot]
    C --> D[🔧 install-cmd.txt]
    D --> E[📥 npm i]
    E --> F[▶️ run-cmd.txt]
    F --> G[🤖 Bot WhatsApp]
    G -->|log| H[💻 Konsol & Floating]
    C -.->|file berubah| F
    G -.->|crash| F
```

> 💡 **Kenapa di HOME Termux?** Di penyimpanan internal HP, `npm i` sering error (symlink & izin).
> Launcher selalu menyimpan bot di `/data/data/com.termux/files/home/miku-bots/<id>/` supaya instalasi berhasil.

Aplikasi ini adalah **fork Termux** (lingkungan Linux di dalam APK) yang dibungkus UI Jetpack Compose bergaya kaca. Bot dijalankan sebagai proses shell dengan lingkungan Termux yang benar (`PREFIX`, `HOME`, `PATH`).

---

## 📲 Layar Aplikasi

| Tab | Isi |
|---|---|
| 🏠 **Beranda** | Status bot, uptime, memori, jumlah restart, tombol Jalankan / Berhenti / Restart, kartu kode pairing, saklar cepat. |
| 📦 **Skrip** | Daftar bot terpasang & daftar dari repo GitHub, tombol Unduh / Perbarui / Hapus, tambah dari URL GitHub atau `.zip`. |
| 💻 **Konsol** | Log langsung, salin semua / 40 baris, ukuran huruf, input, tombol Terminal penuh. |
| 📁 **Berkas** | Pengelola file + editor kode sederhana. |
| 🎛️ **Setelan** | Formulir pengaturan bot, opsi launcher (auto-restart, auto-reload, mulai saat boot, ganti latar). |

---

## 🖼️ Pratinjau

<div align="center">

<img src="docs/img/preview-beranda.svg" alt="Beranda" width="30%"/> <img src="docs/img/preview-konsol.svg" alt="Konsol" width="30%"/> <img src="docs/img/preview-setelan.svg" alt="Setelan" width="30%"/>

*🏠 Beranda · 💻 Konsol · 🎛️ Setelan Bot*

</div>

> 🎨 Gambar di atas adalah **ilustrasi rancangan**, bukan screenshot asli. Tampilan asli memakai latar foto dengan efek kaca blur dan bisa sedikit berbeda.

---

## 🛠️ Build APK (GitHub Actions)

Kamu tidak perlu Android Studio — cukup HP dan akun GitHub. 📱

1. 📤 Upload **seluruh isi folder proyek** ini ke repo GitHub baru.
2. ▶️ Buka tab **Actions** → pilih **Build Miku Bot Launcher APK** → **Run workflow**.
3. ⏳ Tunggu build selesai (pertama kali agak lama karena mengunduh NDK & bootstrap Termux).
4. ⬇️ Unduh artifact **`MikuBotLauncher-apk`**.
5. 📲 Pasang APK:
   - `..._arm64-v8a.apk` → HP modern (disarankan, lebih kecil)
   - `..._universal.apk` → semua arsitektur

> ⚠️ **Wajib uninstall Termux asli dulu** (F-Droid / Play Store). Launcher ini memakai package `com.termux` karena binary bootstrap Termux menyimpan path itu — Android tidak mengizinkan dua app dengan package sama.
> Kalau Termux lamamu dari *GitHub debug build*, APK ini bisa menimpanya langsung.

---

## 🚀 Cara Pakai

### 1️⃣ Buka aplikasi
Pertama kali, Termux memasang bootstrap otomatis (beberapa saat). Tunggu sampai tombol **Jalankan** aktif.

### 2️⃣ Unduh bot
Tab **📦 Skrip** → pilih **MIKU-BOT** → **Unduh**.
Alamat repo bisa diganti lewat ikon ✏️ (isi URL `index.json` **atau** URL repo GitHub, mis. `https://github.com/USERNAME/MIKU-BOT-REPO`).

### 3️⃣ Atur bot
Tab **🎛️ Setelan → Pengaturan Bot**:
- 📞 **Nomor WhatsApp bot** — awali kode negara, tanpa `+` (contoh `6281234567890`)
- 👑 **Nomor owner** — satu nomor per baris, akhiran `@s.whatsapp.net` otomatis
- 🏷️ Nama bot, prefix, pesan balasan, dll.

Tekan **Simpan** ✅

### 4️⃣ Jalankan
Tab **🏠 Beranda → Jalankan** ▶️
Pertama kali launcher akan menjalankan `install-cmd.txt` lalu `npm i` (butuh internet, bisa beberapa menit ☕).

### 5️⃣ Hubungkan WhatsApp
- 🔑 **Metode pairing:** kode muncul sebagai kartu besar di Beranda → **Salin kode** → WhatsApp › *Perangkat tertaut* › *Tautkan dengan nomor telepon*.
- 📷 **Metode QR:** QR tampil di tab **Konsol**. Pakai tombol **A−** bila terlalu lebar.

### 6️⃣ Edit script kapan saja ✏️
Buka tab **📁 Berkas**, ubah file, **Simpan** → bot restart otomatis. Tanpa stop & start manual.

---

## 📦 Format Script Bot

Script bot = **file `.zip`** di repo GitHub. Folder induk di dalam zip boleh ada (launcher otomatis mencari folder yang berisi `package.json` / `run-cmd.txt` / `install-cmd.txt`).

```text
nama-bot.zip
└── NAMA-BOT/
    ├── install-cmd.txt    ← perintah pasang paket sistem (pkg)
    ├── run-cmd.txt        ← perintah menjalankan bot
    ├── package.json       ← dipasang otomatis dengan `npm i`
    ├── settings.mjs       ← pengaturan (jadi formulir di app)
    ├── launcher.json      ← (opsional) label ramah & daftar file pengaturan
    └── index.mjs …
```

### 🔧 `install-cmd.txt`
Perintah shell untuk menyiapkan lingkungan Termux. Dijalankan **sekali** (diulang otomatis kalau isinya berubah).

```bash
yes | pkg update && yes | pkg upgrade && yes | pkg install nodejs ffmpeg imagemagick
```

### ▶️ `run-cmd.txt`
Perintah untuk menjalankan bot.

```bash
npm start
```

> Tidak ada `run-cmd.txt`? Launcher memakai `npm start` bila `package.json` punya script `start`, atau mencoba `index.mjs`, `index.js`, `main.js`, dst.

### 📥 `npm i`
Otomatis dijalankan bila ada `package.json` dan `node_modules` belum ada / `package.json` berubah.

### 🏷️ `launcher.json` *(opsional)*
Memberi nama ramah untuk tiap kolom pengaturan.

```json
{
  "name": "MIKU-BOT",
  "configFiles": ["settings.mjs"],
  "labels": {
    "phoneNumber": { "title": "Nomor WhatsApp bot", "hint": "Awali kode negara, tanpa +" },
    "owner": { "title": "Nomor owner" },
    "balasan.error": { "title": "Pesan error" }
  }
}
```

---

## 🗂️ Membuat Repo Script Sendiri

Repo contoh ada di folder **`MIKU-BOT-REPO`**. Struktur minimal:

```text
MIKU-BOT-REPO/
├── index.json
└── scripts/
    └── miku-bot.zip
```

### 📜 `index.json`

```json
{
  "scripts": [
    {
      "id": "miku-bot",
      "name": "MIKU-BOT",
      "version": "1.0.0",
      "author": "Cimon",
      "description": "Bot WhatsApp Baileys (comeback).",
      "zip": "scripts/miku-bot.zip"
    }
  ]
}
```

| Kolom | Wajib | Keterangan |
|---|:---:|---|
| `id` | ✅ | Huruf, angka, `-` dan `_` (maks 64). Jadi nama folder di HP. |
| `name` | ➖ | Nama tampilan. |
| `version` | ➖ | **Ubah ini** supaya aplikasi menampilkan tombol **Perbarui**. |
| `author`, `description` | ➖ | Info di kartu bot. |
| `zip` | ✅ | Path relatif ke `index.json`, atau URL lengkap `https://…`. |

### ➕ Menambah bot lain
1. 📁 Taruh zip baru di `scripts/`.
2. 📝 Tambah entri di `index.json`.
3. 🔄 Buka app → **Skrip** → tombol segarkan. Selesai!

### 🔗 Pasang langsung dari URL
Di tab **Skrip → Tambah dari URL**, tempel salah satu:
- `https://github.com/user/repo` (branch `master`, lalu `main`)
- `https://github.com/user/repo/tree/nama-branch`
- link langsung `.zip`

### 🔄 Perbarui tanpa kehilangan data
Saat **Perbarui**, kode ditimpa tapi file berikut **dipertahankan**:

`node_modules` · `settings.mjs` / `settings.js` / `settings.json` · `config.json` / `config.js` · `.env` · `jadibot-session` · `session(s)` · `auth*` · `temp` · `database`

---

## ⚙️ Editor Pengaturan Otomatis

Launcher membaca `settings.mjs`, `.js`, dan `.json` lalu membuat formulir:

| Tipe di file | Tampilan di app |
|---|---|
| `"teks"` | 📝 Kolom teks (otomatis multi-baris bila panjang) |
| `123` | 🔢 Kolom angka dengan validasi |
| `true / false` | 🔘 Saklar |
| `["a", "b"]` | 📋 Daftar dengan tombol tambah / hapus |
| `{ … }` bersarang | 🗃️ Dikelompokkan per judul (mis. *Pesan balasan bot*) |
| Ekspresi kode | 🔒 Hanya-baca, edit lewat **Mode kode** |

Contoh dari `settings.mjs` MIKU-BOT:

```js
global.phoneNumber = "6281266272944"; // Pairing
global.owner = ["6288216335309@s.whatsapp.net"];
global.botName = "MIKU-BOT";
global.balasan = { forOwner: "Hanya untuk owner tercinta😘!", error: "Error bro❗" };
```

✔️ Hanya **nilai** yang diganti — komentar, urutan, dan format file tidak berubah.
✔️ File yang tidak bisa dibaca sebagai formulir otomatis dibuka di **editor kode**.
✔️ Tombol **Mode kode / Mode formulir** untuk berpindah kapan saja.

---

## 🔁 Restart Otomatis & Deteksi File

| Situasi | Perilaku |
|---|---|
| 💥 Bot crash / berhenti | Mulai ulang otomatis dengan jeda 3 → 6 → 12 → … → maks 60 detik (reset bila bot hidup > 1 menit). |
| ✏️ Kamu simpan file script / pengaturan | Bot dimuat ulang ±1–3 detik kemudian. |
| 🛑 Kamu tekan **Berhenti** | Proses & semua anak proses dimatikan (SIGTERM → SIGKILL), tidak restart. |

File yang **dipantau**: `.mjs .js .cjs .ts`, serta `settings*.json`, `config*.json`, dan `.env`
File yang **diabaikan** (supaya tidak restart terus-menerus): `node_modules`, `temp`, `database`, `backup`, `logs`, `.git`, folder berisi `session` / `auth`, dan `package-lock.json`.

Kedua fitur bisa dimatikan di **Setelan → Launcher**.

---

## 🪟 Monitor Floating

Aktifkan dari Beranda (saklar **Monitor floating**). Izinkan *Tampil di atas aplikasi lain* saat diminta.

- 🟢 Titik status: abu = berhenti · kuning = menyiapkan / menunggu · hijau = berjalan · merah = menghentikan
- ▶️ / ⏹ Start & stop · 🔄 Restart · ⤢ Buka app · ➖ Ciutkan jadi bulatan **M** · ✖ Tutup
- 📜 9 baris log terakhir + uptime, memori, jumlah restart
- 👆 Seret untuk memindah — panel selalu ditahan di dalam layar
- ↔️ Ubah ukuran dengan pegangan di pojok kanan-bawah; ukuran diingat
- 🔵 Posisi panel dan posisi bulatan **M** diingat terpisah

---

## 🧱 Struktur Proyek

```text
MIKU-BOT-LAUNCHER/
├── app/                          📱 Modul aplikasi (fork Termux + launcher)
│   └── src/main/java/com/termux/
│       ├── app/                  ☁️ Kode Termux asli (Java)
│       └── miku/                 💙 Kode Miku Bot Launcher (Kotlin)
│           ├── Core.kt             ↳ model, pengaturan, log buffer, status
│           ├── Repo.kt             ↳ klien repo GitHub, unduh, ekstrak, instal
│           ├── Runner.kt           ↳ proses shell, setup, BotService, auto-restart
│           ├── ConfigEditor.kt     ↳ parser settings.mjs/.json + model formulir
│           ├── Floating.kt         ↳ monitor floating
│           ├── LauncherActivity.kt ↳ Activity utama + dock
│           ├── Screens*.kt         ↳ Beranda, Skrip, Konsol, Berkas, Setelan
│           ├── Ui.kt               ↳ ikon & komponen kaca
│           └── Background.kt       ↳ latar + efek kaca (dari VTUBER-FLOAT)
├── termux-shared/                🔧 Modul Termux
├── terminal-emulator/            🔧 Modul Termux
├── terminal-view/                🔧 Modul Termux
├── .github/workflows/build-apk.yml   🤖 Build otomatis
└── README.md
```

---

## ❓ FAQ & Troubleshooting

<details>
<summary>🔴 <b>Aplikasi gagal terpasang ("bentrok" / "tidak bisa diperbarui")</b></summary>

Termux asli masih terpasang dengan tanda tangan berbeda. **Uninstall Termux** dulu, lalu pasang APK ini. Salin data penting dari `~/` Termux lama sebelum menghapus.
</details>

<details>
<summary>🟠 <b><code>npm i</code> gagal / error</b></summary>

- Pastikan internet stabil dan tidak memakai VPN yang memblokir npm.
- Lihat pesan error di tab **Konsol**, lalu coba **Siapkan ulang** di Beranda (memaksa `install-cmd.txt` dan `npm i` diulang).
- Pastikan bot berada di `~/miku-bots/…` (otomatis jika dipasang lewat launcher).
</details>

<details>
<summary>🟡 <b>Bot mati sendiri saat layar dimatikan</b></summary>

Tekan tombol **Anti dimatikan sistem** (Beranda / Setelan) dan pilih *Jangan batasi* untuk app ini. Di beberapa HP (Xiaomi, Oppo, Vivo, Samsung) aktifkan juga *Autostart* dan kunci app di *Recent apps*.
</details>

<details>
<summary>🟢 <b>Kode pairing tidak muncul sebagai kartu</b></summary>

Kartu mendeteksi baris yang memuat kata <i>pairing / kode / code</i> diikuti 8 karakter huruf-angka. Jika script mencetak format lain, kode tetap terlihat di tab **Konsol** dan bisa disalin dengan **Salin 40 baris**.
</details>

<details>
<summary>🔵 <b>QR terlihat berantakan</b></summary>

Kecilkan huruf konsol dengan **A−** sampai QR muat satu baris penuh, lalu pindai dari HP lain.
</details>

<details>
<summary>⚪ <b>Bisakah menjalankan lebih dari satu bot sekaligus?</b></summary>

Saat ini satu bot aktif pada satu waktu. Kamu bisa memasang banyak bot dan berpindah lewat tombol **Pilih** di tab Skrip.
</details>

<details>
<summary>🟣 <b>Mau memakai terminal biasa?</b></summary>

Tombol **Terminal** (Beranda / Konsol / Setelan) membuka layar Termux asli dengan keyboard tambahan, salin-tempel, dan sesi interaktif penuh.
</details>

---

## ⚠️ Catatan Jujur

- 🧪 **Kode Kotlin launcher belum pernah dikompilasi / diuji di HP** saat dibuat (tidak ada toolchain Android di lingkungan pembuatnya). Satu-satunya bagian yang diuji adalah logika parser `settings.mjs`. Jika build GitHub Actions gagal, kirim log Actions untuk diperbaiki.
- 🎯 `targetSdk = 28` (sama seperti Termux) agar binary dapat dieksekusi dari folder data app. Karena itu APK ini **tidak untuk Google Play** — hanya sideload.
- 🔒 Package `com.termux` bersifat tetap; tidak bisa berdampingan dengan Termux asli.
- ✍️ Editor kode masih sederhana (tanpa pewarnaan sintaks / nomor baris).
- 📡 Pertama kali menjalankan bot butuh internet untuk `pkg` dan `npm`.
- 🧍 Hanya satu bot berjalan pada satu waktu.

---

## 🙏 Kredit & Lisensi

- 🐧 **[Termux](https://github.com/termux/termux-app)** — emulator terminal & lingkungan Linux (GPLv3).
- 🎭 **VTUBER-FLOAT** — gaya liquid glass, latar, dan konsep floating window.
- 🤖 **[Baileys](https://github.com/WhiskeySockets/Baileys)** — library WhatsApp Web untuk Node.js.
- 💙 **MIKU-BOT** oleh *Cimon* — © MieKue ‖ A.ID Community.

Proyek ini turunan Termux sehingga mengikuti lisensi **GNU GPL v3**.

<div align="center">

---

Dibuat dengan 💙 untuk komunitas bot WhatsApp Indonesia 🇮🇩
**Praktis · Cepat · Tanpa ribet** ✨

</div>
