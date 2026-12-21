import type { Env } from "../types";

/** Awalan amplop terenkripsi di kolom messages.body. Server memperlakukan isinya sebagai teks buram. */
export const E2EE_PREFIX = "e2ee1:";

export function isE2eeBody(body: string | null | undefined): boolean {
  return !!body && body.startsWith(E2EE_PREFIX);
}

/** Jika true, server menolak pesan teks biasa (hanya amplop terenkripsi yang diterima). */
export function isE2eeRequired(env: Env): boolean {
  return env.E2EE_REQUIRED === "1";
}

/** Amplop terenkripsi besar karena memuat kunci terbungkus untuk tiap perangkat penerima. */
export const MAX_ENVELOPE_CHARS = 120_000;
