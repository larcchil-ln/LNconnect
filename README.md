# LNConnect — Android Native + Cloudflare Realtime Messaging & Calls

**LNConnect** adalah aplikasi Android native (Kotlin + Jetpack Compose + Material 3) untuk chat realtime, voice call, dan video call dengan backend 100% Cloudflare (Workers + Hono + D1 + R2 + Durable Objects + KV + Calls TURN).

## Status Pengerjaan Saat Ini: **Fase 1 — Fondasi & Opening**
- **Design System & Tema**: Dark-first (`#0B0B12`) + Light mode + System + Dynamic Color opsional, 3 preset aksen gradien (`#7C5CFF -> #00D4FF`), font lokal **Plus Jakarta Sans** & **Inter**, komponen GlassCard, GradientPillButton (morph loading/sukses), LNTextField (shake error & focus glow), PasswordStrengthMeter, dan custom ChatBubbleContainer.
- **Alur Pembuka (Opening)**:
  - Native Splash (`SplashScreen API` + `AnimatedVectorDrawable` tanpa kedipan putih).
  - Compose Splash dengan aurora gradient, self-drawing vector logo, stagger letter reveal, tagline, dan transisi shared-element ke Home.
  - Onboarding 3 halaman dengan ilustrasi Canvas parallax, indikator dot memanjang, progress ring, dan layar penjelasan izin notifikasi (`POST_NOTIFICATIONS`).
  - Auth (Masuk / Daftar / Pemulihan 12 Kata) dengan cek ketersediaan username live (debounce 400ms), pengukur kekuatan sandi, kode pemulihan 12 kata sekali tampil, rate-limit countdown, dan layar setup **"Hubungkan ke Server"**.
- **Keamanan & Lokal**: Token akses & refresh disimpan terenkripsi menggunakan **Android Keystore (AES-256-GCM)** + DataStore; Room database foundation; `android:allowBackup="false"`, HTTPS-only.
- **Backend Cloudflare (`/worker`)**: Hono API + skema lengkap D1 (`schema.sql`), PBKDF2-SHA256 (`>=210.000` iterasi), JWT HS256 (15 menit akses / 30 hari refresh yang bisa dicabut), rate limit KV, serta fondasi Durable Objects (`UserHub`, `CallRoom`).

## Konfigurasi Server (`API_BASE`)
1. Deploy Worker mengikuti panduan di [`worker/README-DEPLOY.md`](worker/README-DEPLOY.md).
2. Isi URL Worker di `gradle.properties`:
   ```properties
   LNCONNECT_API_BASE=https://lnconnect-api.<subdomain>.workers.dev
   ```
   *Atau* jalankan aplikasi langsung dan ketuk tombol **"Hubungkan ke Server"** di layar Login untuk mengisi dan menguji URL Worker secara langsung.

## Build & Uji Lokal
- Build debug APK: `./gradlew assembleDebug`
- Jalankan unit & Robolectric test: `./gradlew :app:testDebugUnitTest`
- Build release AAB/APK: siapkan keystore upload dan environment `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` lalu jalankan `./gradlew bundleRelease` atau `assembleRelease`.
