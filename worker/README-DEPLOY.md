# Panduan Deploy Backend Cloudflare LNConnect

Ikuti langkah berurutan berikut untuk menyiapkan dan mendeploy backend **LNConnect** di akun Cloudflare milikmu.

## Prasyarat
- Akun Cloudflare (Workers Paid disarankan untuk Durable Objects & Cron)
- Node.js 20+ dan `npm`

## Langkah 1 — Masuk & Instal Dependensi
```bash
cd worker
npm install
npx wrangler login
```

## Langkah 2 — Buat Database D1
```bash
npx wrangler d1 create lnconnect-db
```
Salin nilai `database_id` dari output terminal, lalu tempel ke `worker/wrangler.toml` pada `database_id = "..."`.

Jalankan skema SQL ke D1 (remote):
```bash
npx wrangler d1 execute lnconnect-db --remote --file=./schema.sql
```

## Langkah 3 — Buat Bucket R2 (Privat)
```bash
npx wrangler r2 bucket create lnconnect-media
```
> Jangan aktifkan akses publik R2. Semua file dikirim melalui Worker dengan pengecekan otorisasi anggota chat.

## Langkah 4 — Buat KV Namespace (Rate Limit)
```bash
npx wrangler kv namespace create RATE_LIMIT_KV
```
Salin nilai `id` dari output terminal, lalu tempel ke `worker/wrangler.toml` pada `id = "..."`.

## Langkah 5 — Set Secret Wajib
Buat secret acak yang kuat (minimal 32 karakter) untuk penandatanganan JWT:
```bash
npx wrangler secret put JWT_SECRET
```
*(Opsional untuk fase selanjutnya)*:
- Fase 5 (WebRTC TURN): `npx wrangler secret put TURN_KEY_ID` dan `TURN_API_TOKEN`
- Fase 6 (FCM Push): `npx wrangler secret put FCM_SERVICE_ACCOUNT_JSON`
- LN AI data real-time berita/info umum (Tavily): `npx wrangler secret put TAVILY_API_KEY` (opsional; cuaca via Open-Meteo tidak butuh key)
- LN AI memakai Gemini (Google AI Studio) lebih dulu, Workers AI jadi cadangan: `npx wrangler secret put GEMINI_API_KEY`. Opsional pilih model: tambah variabel `GEMINI_MODEL` (Settings → Variables) berisi ID model dari Google AI Studio. Tanpa key, LN AI tetap jalan memakai Workers AI.
- LN AI mode suara Leo (ElevenLabs): `npx wrangler secret put ELEVENLABS_API_KEY`. Opsional ganti suara: tambah variabel `ELEVENLABS_VOICE_ID` (Settings → Variables) berisi voice ID dari ElevenLabs. Tanpa key, mode suara tetap jalan memakai suara bawaan HP.

## Langkah 6 — Deploy Worker
```bash
npx wrangler deploy
```
Catat URL Worker yang muncul (contoh: `https://lnconnect-api.<subdomain>.workers.dev`).

## Langkah 7 — Uji Cepat
```bash
curl https://lnconnect-api.<subdomain>.workers.dev/api/health
```
Pastikan respons JSON berisi `{"ok":true,"service":"lnconnect-api","version":"1.6.0"}`.

## Enkripsi end-to-end (E2EE)

1. Terapkan migrasi `migrations/0003_e2ee.sql` (`npx wrangler d1 migrations apply DB --remote`). Database baru: `schema.sql` sudah memuat tabel `e2ee_devices`.
2. Deploy Worker dengan `E2EE_REQUIRED = "0"` (di `wrangler.toml`) selama masa transisi.
3. Setelah pengguna memperbarui aplikasi, ubah menjadi `"1"` dan deploy ulang agar server menolak pesan non-terenkripsi.

Lihat `docs/E2EE.md` untuk rancangan dan batasannya.
