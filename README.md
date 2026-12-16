# LNConnect — Android Native + Cloudflare Realtime Messaging & Calls

**LNConnect** adalah aplikasi Android native (Kotlin + Jetpack Compose + Material 3) untuk chat realtime, status 24 jam, dan voice/video call dengan backend 100% **Cloudflare** (Workers + Hono + D1 + R2 + Durable Objects + KV + Calls TURN), ditambah FCM HTTP v1 untuk push notification saat aplikasi di latar belakang.

## Fitur Lengkap (Fase 1–6 Selesai)
- **Design System & Alur Pembuka (Fase 1)**:
  - Dark-first (`#0B0B12`) + Light mode + System + Material You Dynamic Color opsional, 3 preset aksen gradien, font lokal **Plus Jakarta Sans** & **Inter**, GlassCard, dan animasi transisi mulus.
  - Native Splash (`SplashScreen API`), Compose Splash dengan shared-element transition, Onboarding 3 halaman + izin notifikasi, Auth (Masuk / Daftar / Pemulihan 12 Kata) dengan cek username live dan konfigurasi URL Worker.
- **Chat Realtime & Offline-First (Fase 2)**:
  - WebSocket realtime melalui Durable Object `UserHub`, status online & mengetik, centang terkirim/dibaca, Room cache + FTS4 pencarian lokal/server, Outbox WorkManager saat offline, pin/arsip/bisukan chat, dan draft otomatis.
- **Media, Voice Note & Fitur Chat Kaya (Fase 3)**:
  - Kirim foto, video, dokumen, kamera in-app (CameraX), voice note dengan waveform interaktif & kontrol kecepatan (`1x`/`1.5x`/`2x`), media sekali lihat (*View-Once*), reaksi emoji, edit/hapus pesan, balas/teruskan, pesan berbintang, pesan sementara (*Disappearing*), pesan terjadwal, serta wallpaper chat.
- **Grup & Status 24 Jam (Fase 4)**:
  - Buat & kelola grup (ubah judul/avatar, tambah/hapus anggota, atur peran admin), dan tab Status 24 jam (status teks gradien, foto, video, daftar penonton, otomatis kedaluwarsa).
- **Voice & Video Call WebRTC + TURN (Fase 5)**:
  - Panggilan suara & video WebRTC via `stream-webrtc-android` dengan signaling Durable Object `CallRoom` + Cloudflare Calls TURN (`TURN_KEY_ID` & `TURN_API_TOKEN`), audio routing (Earpiece/Speaker/Bluetooth), notifikasi layar penuh `CallForegroundService`, serta Picture-in-Picture (PiP) in-app & sistem Android.
- **Push Notification, Privasi, Keamanan & Sesi (Fase 6)**:
  - **FCM Push (`MessagingStyle` + Balas Cepat + Tandai Dibaca)** & bangunkan layar panggilan masuk via FCM HTTP v1 (`FCM_SERVICE_ACCOUNT_JSON` + `/api/push/register`).
  - **Profil & Pengaturan Lengkap**: Edit nama tampilan & bio, ganti avatar, kontrol pratinjau notifikasi, ganti URL Worker, ubah kata sandi.
  - **Privasi & Keamanan**: Kontrol *Terakhir Dilihat & Online*, *Laporan Dibaca (Centang Biru)*, *Siapa yang Bisa Menelepon*, daftar **Pengguna Diblokir** (plus blokir langsung dari ruang chat DM), daftar **Perangkat & Sesi Aktif** (cabut login jarak jauh), dan **Hapus Akun Permanen** (pembersihan D1 & objek R2).

## Konfigurasi Server (`API_BASE`)
1. Deploy Worker mengikuti panduan di [`worker/README-DEPLOY.md`](worker/README-DEPLOY.md).
2. URL Worker default dikonfigurasi di `gradle.properties`:
   ```properties
   LNCONNECT_API_BASE=https://lnconnect.larcchil.workers.dev
   ```
   Pengguna juga bisa mengubahnya kapan saja melalui layar Login (**Hubungkan ke Server**) atau **Profil → Server & Aplikasi**.

## Push Notification FCM (Opsional)
1. Letakkan `google-services.json` milik proyek Firebase Anda di `app/google-services.json` (build tetap berjalan normal tanpa file ini, namun registrasi token FCM aktif otomatis setelah file ditambahkan).
2. Tambahkan secret **`FCM_SERVICE_ACCOUNT_JSON`** (isi JSON Service Account Firebase) pada **Settings → Variables and Secrets** di Cloudflare Worker.

## Build & Uji Lokal
- Build debug APK: `./gradlew assembleDebug`
- Jalankan unit & Robolectric test: `./gradlew :app:testDebugUnitTest`
- Build release AAB/APK: siapkan keystore upload dan environment `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` lalu jalankan `./gradlew bundleRelease` atau `assembleRelease`.
