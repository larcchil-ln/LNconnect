# Enkripsi End-to-End (E2EE) di LNConnect

Pesan, media, dan keterangan media dienkripsi di HP pengirim dan hanya bisa dibuka di HP anggota chat.
Server (Cloudflare Worker, D1, R2) hanya menyimpan ciphertext.

## Cara kerja

- Tiap perangkat membuat pasangan kunci X25519 saat pertama kali login. Kunci **privat** disimpan terbungkus
  kunci Android Keystore dan tidak pernah dikirim. Kunci **publik** didaftarkan lewat `PUT /api/e2ee/device`.
- Tiap pesan memakai kunci acak 256-bit (AES-256-GCM). Kunci itu dibungkus terpisah untuk **setiap perangkat**
  anggota chat, termasuk perangkat pengirim sendiri (X25519 ephemeral + X25519 statis pengirim + HKDF-SHA256).
  Hasilnya satu amplop `e2ee1:{...}` yang disimpan server di kolom `messages.body`.
- AAD mengikat ciphertext ke `chat_id`, `message_id`, dan `sender_id`: server tidak bisa memindahkan pesan
  ke chat lain atau mengatasnamakan pengirim lain.
- Karena DH statis pengirim ikut dalam penurunan kunci, sesama anggota grup tidak bisa memalsukan pesan
  atas nama anggota lain.
- Media: berkas dienkripsi (AES-GCM streaming, segmen 1 MiB) sebelum diunggah sebagai `application/x-lnc-e2ee`.
  Kunci berkas dan seluruh metadata media (mime, ukuran, nama berkas, waveform) ada **di dalam amplop pesan**.
  `MediaCache` mendekripsi saat unduh, jadi Coil/ExoPlayer tidak perlu diubah.
- Pin kunci (trust-on-first-use): bila `device_id` yang sama tiba-tiba punya kunci publik berbeda, pesan
  ditolak dan pengiriman dibatalkan. `E2eeManager.safetyNumber()` menghasilkan 60 digit untuk dibandingkan
  secara langsung antar pengguna (belum ada layar UI-nya).

## File yang berubah

| Area | File |
|---|---|
| Worker | `routes/e2ee.ts` (baru), `lib/e2ee.ts` (baru), `routes/chat.ts`, `routes/media.ts`, `lib/scheduledHelper.ts`, `types.ts`, `index.ts`, `wrangler.toml`, `schema.sql`, `migrations/0003_e2ee.sql` |
| Android | `data/crypto/E2eeCrypto.kt`, `E2eeKeyStore.kt`, `E2eeManager.kt` (baru), `data/api/E2eeApi.kt` (baru), `data/repo/ChatRepository.kt`, `data/media/MediaCache.kt`, `di/AppModule.kt`, `ChatModels.kt` |
| Test | `E2eeCryptoTest.kt` |

## Urutan rilis (penting)

1. Terapkan migrasi D1 `0003_e2ee.sql` dan deploy Worker dengan `E2EE_REQUIRED = "0"` (masa transisi: server masih menerima pesan lama).
2. Rilis aplikasi versi E2EE. Setiap perangkat mendaftarkan kunci saat login/aplikasi dibuka.
3. Setelah (hampir) semua pengguna memperbarui aplikasi, ubah `E2EE_REQUIRED = "1"` dan deploy ulang.
   Sejak itu server menolak pesan teks biasa (termasuk edit dan pesan terjadwal).

Chat 1:1 dengan lawan bicara yang belum punya kunci **tidak** diturunkan ke teks biasa; pesan gagal terkirim.
Pada grup, anggota yang belum punya kunci dilewati (mereka memang belum bisa membaca).

## Perilaku yang berubah

- **Perangkat baru tidak bisa membaca riwayat lama.** Pesan lama hanya dibungkus untuk perangkat yang terdaftar saat itu.
  Perangkat baru melihat pemberitahuan "dikirim sebelum perangkat ini terdaftar".
- **Meneruskan pesan** kini dilakukan aplikasi (kirim pesan baru yang dienkripsi ulang), bukan server.
  Media hanya bisa diteruskan jika sudah pernah diunduh/dibuka di perangkat ini.
- **Pesan terjadwal** dienkripsi saat dijadwalkan untuk perangkat yang ada saat itu.
- **Pencarian di server** tidak lagi berguna untuk pesan baru (server tidak melihat isinya). Pencarian lokal tetap jalan.
- **Notifikasi push** menampilkan "🔒 Pesan terenkripsi" (server tidak tahu isi pesan).
- **Logout** menghapus kunci perangkat beserta database pesan lokal.
- **Tanya LN AI dari chat** tetap mengirim teks pesan yang dipilih pengguna ke server AI. Itu pilihan eksplisit pengguna, tapi pesan itu keluar dari E2EE.

## Batasan yang perlu jujur diketahui

- **Tidak ada forward secrecy.** Kunci perangkat statis. Jika kunci privat sebuah HP bocor *dan* ciphertext lama masih
  ada di server, pesan lama untuk HP itu bisa dibuka. Langkah lanjutan: Double Ratchet / rotasi kunci.
- **Metadata tetap terlihat server:** siapa berbicara dengan siapa, kapan, ukuran, jenis pesan (teks/foto/video/...),
  anggota grup, reaksi emoji, status baca/terkirim, dan jumlah perangkat.
- **TOFU:** server yang berbohong saat *pertama kali* kunci seseorang diambil bisa menyisipkan kunci palsu.
  Bandingkan angka keamanan untuk menutup celah ini.
- **Database lokal Room tidak terenkripsi** (sama seperti sebelumnya). Pertimbangkan SQLCipher.
- **Tidak dicakup:** status 24 jam, foto profil, wallpaper, dan sinyal panggilan. Media panggilan WebRTC sudah
  terenkripsi DTLS-SRTP antar peserta, tetapi pertukaran SDP lewat server belum diautentikasi.
- Kode ini belum dikompilasi dan dijalankan di lingkungan tempat ia ditulis. Jalankan `./gradlew testDebugUnitTest`
  (termasuk `E2eeCryptoTest`) dan uji dua perangkat sungguhan sebelum rilis.
