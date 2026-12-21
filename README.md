# LNConnect

**Aplikasi chat, panggilan, dan asisten AI dalam satu aplikasi Android.**

LNConnect adalah aplikasi pesan instan untuk Android yang dibangun native dengan Kotlin dan Jetpack Compose. Pengguna bisa mengobrol secara realtime, berbagi foto, video, dan pesan suara, membuat grup, membagikan status 24 jam, melakukan panggilan suara dan video, serta bertanya langsung kepada **LN AI**, asisten cerdas yang terintegrasi di dalam aplikasi.

---

## Daftar Isi

- [Fitur Utama](#fitur-utama)
- [LN AI](#ln-ai)
- [Tangkapan Layar](#tangkapan-layar)
- [Teknologi](#teknologi)
- [Cara Kerja Singkat](#cara-kerja-singkat)
- [Privasi dan Keamanan](#privasi-dan-keamanan)
- [Kontribusi dan Pelaporan Masalah](#kontribusi-dan-pelaporan-masalah)

---

## Fitur Utama

### Chat Realtime
- Pesan terkirim seketika, lengkap dengan indikator online, sedang mengetik, terkirim, dan dibaca.
- Tetap bisa dipakai saat sinyal buruk: pesan yang ditulis offline dikirim otomatis begitu koneksi kembali.
- Pencarian pesan, sematkan (pin), arsipkan, dan bisukan percakapan.
- Draf pesan tersimpan otomatis.

### Berbagi Media dan Pesan Kaya
- Kirim foto, video, dokumen, dan ambil gambar langsung dari kamera di dalam aplikasi.
- Pesan suara dengan gelombang suara interaktif dan pilihan kecepatan putar.
- Media sekali lihat, reaksi emoji, balas, teruskan, edit, hapus, dan pesan berbintang.
- Pesan sementara yang hilang otomatis dan pesan terjadwal.
- Pratinjau tautan sebelum dikirim.

### Grup dan Status 24 Jam
- Buat grup, atur nama dan foto grup, tambah atau keluarkan anggota, dan tentukan admin.
- Bagikan status teks, foto, atau video yang hilang otomatis setelah 24 jam, lengkap dengan daftar penonton.

### Panggilan Suara dan Video
- Panggilan suara dan video berkualitas tinggi.
- Pilihan keluaran audio: earpiece, speaker, atau Bluetooth.
- Notifikasi layar penuh untuk panggilan masuk dan mode Picture-in-Picture.

### Notifikasi, Profil, dan Pengaturan
- Notifikasi dengan balas cepat dan tandai dibaca langsung dari notifikasi.
- Profil lengkap: nama, bio, dan foto.
- Tema gelap dan terang, serta pilihan warna aksen.

### Privasi dan Kendali Akun
- Atur siapa yang bisa melihat status online dan terakhir dilihat.
- Aktifkan atau matikan laporan dibaca.
- Atur siapa yang boleh meneleponmu.
- Daftar pengguna yang diblokir.
- Daftar perangkat yang sedang login, dengan opsi mencabut login dari jarak jauh.
- Hapus akun secara permanen beserta datanya.

---

## LN AI

LN AI adalah asisten pintar bawaan LNConnect. Ia memahami bahasa Indonesia sehari-hari, termasuk singkatan dan bahasa gaul, dan menjawab dengan ringkas dan ramah.

| Kemampuan | Penjelasan |
|---|---|
| **Tanya jawab** | Jawaban muncul bertahap secara langsung, dengan format yang rapi dan mudah dipindai. |
| **Mode suara** | Berbicara dengan LN AI lewat suara dan dengarkan jawabannya. |
| **Membuat gambar** | Deskripsikan gambar yang diinginkan, lalu kirim hasilnya ke chat temanmu. |
| **Mengedit foto** | Lampirkan foto dan minta diubah gayanya atau latarnya. |
| **Membuat file** | Hasilkan dokumen seperti PDF, Word, Excel, dan presentasi, lalu simpan atau bagikan. |
| **Mode belajar** | Penjelasan bertahap dari dokumen yang dilampirkan, lengkap dengan animasi interaktif. |
| **Info terbaru** | Cuaca, berita, dan film yang sedang tayang di bioskop atau platform streaming, tampil sebagai kartu visual. |
| **Tanya LN AI dari chat** | Tekan sebuah pesan di percakapan dan minta LN AI menjelaskan atau membantu membalasnya. |

> LN AI bisa keliru. Periksa kembali informasi yang penting, terutama soal kesehatan, hukum, dan keuangan.

---

## Tangkapan Layar

<!--
Tambahkan tangkapan layar aplikasi di folder docs/screenshots/ lalu hapus tanda komentar pada tabel di bawah.

Sebelum mengunggah, pastikan gambar tidak memuat nama, nomor telepon, foto orang lain, atau isi percakapan pribadi.

| Beranda | Chat | LN AI | Kartu Film |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/beranda.png" width="200"> | <img src="docs/screenshots/chat.png" width="200"> | <img src="docs/screenshots/ln-ai.png" width="200"> | <img src="docs/screenshots/ln-ai-film.png" width="200"> |
-->

*Tangkapan layar akan segera ditambahkan.*

---

## Teknologi

**Aplikasi Android**
- Kotlin, Jetpack Compose, dan Material 3
- Penyimpanan lokal Room agar aplikasi tetap bisa dibuka tanpa koneksi
- WorkManager untuk pengiriman pesan di latar belakang
- WebRTC untuk panggilan suara dan video
- Firebase Cloud Messaging untuk notifikasi

**Server (Cloudflare)**
- Cloudflare Workers dengan framework Hono (TypeScript)
- D1 (database), R2 (penyimpanan media), KV, dan Durable Objects (koneksi realtime)

Versi minimum Android: 8.0 (API 26).

---

## Cara Kerja Singkat

```mermaid
flowchart LR
    A[Aplikasi Android] -- HTTPS / WebSocket --> B[Server Cloudflare Workers]
    B --> C[(Database D1)]
    B --> D[(Penyimpanan Media R2)]
    B --> E[Layanan AI]
    A -- Notifikasi --> F[Firebase Cloud Messaging]
    B --> F
```

Aplikasi berkomunikasi dengan server melalui koneksi terenkripsi. Server menyimpan pesan, mengatur koneksi realtime, dan meneruskan permintaan ke LN AI.

---

## Privasi dan Keamanan

Beberapa prinsip yang dipakai dalam pengembangan LNConnect:

- **Koneksi terenkripsi.** Semua komunikasi antara aplikasi dan server memakai HTTPS.
- **Enkripsi end-to-end.** Pesan dan media dienkripsi di perangkat pengirim dan hanya bisa dibuka di perangkat anggota chat; server hanya menyimpan ciphertext. Detail dan batasannya ada di [docs/E2EE.md](docs/E2EE.md).
- **Kata sandi tidak disimpan apa adanya.** Autentikasi memakai token sesi, dan sesi bisa dicabut dari daftar perangkat aktif.
- **Kendali ada di pengguna.** Pengguna bisa memblokir akun, mengatur siapa yang bisa melihat statusnya, dan menghapus akun beserta datanya.
- **Kunci dan kredensial tidak ada di repositori.** Kunci layanan pihak ketiga disimpan sebagai *secret* di platform hosting dan tidak pernah ditulis di kode sumber.
- **Pembatasan penggunaan.** Permintaan yang berlebihan dibatasi untuk mencegah penyalahgunaan.
- **Isi dari sumber luar diperlakukan sebagai data.** Hasil pencarian dan teks dari pihak luar tidak dianggap sebagai perintah oleh LN AI.

Menemukan celah keamanan? Mohon **jangan** membuka laporan publik. Hubungi pemilik repositori secara pribadi lewat profil GitHub, dan berikan waktu yang wajar untuk perbaikan sebelum dipublikasikan.

---

## Kontribusi dan Pelaporan Masalah

Saran dan laporan bug sangat diterima. Buka *Issue* dengan menyertakan versi aplikasi, tipe perangkat, langkah mengulang masalah, dan tangkapan layar jika perlu. Hapus data pribadi dari tangkapan layar sebelum mengunggah.

---

© Pemilik proyek LNConnect. Hubungi pemilik repositori untuk izin penggunaan ulang kode atau aset.
