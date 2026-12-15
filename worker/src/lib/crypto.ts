const encoder = new TextEncoder();
const decoder = new TextDecoder();

// 128 curated clear lowercase words for 12-word recovery codes
const RECOVERY_WORDS = [
  "alam", "aman", "angin", "awan", "badai", "baja", "bakti", "balai",
  "bangun", "barat", "baru", "batu", "bawa", "bayu", "bening", "berani",
  "besi", "bintang", "biru", "buah", "budi", "bukit", "bulan", "bunga",
  "cahaya", "cakap", "candi", "cepat", "cerah", "cinta", "cipta", "damai",
  "danau", "darat", "daun", "daya", "debu", "deras", "desa", "dingin",
  "dunia", "elang", "emas", "embun", "erat", "fajar", "gading", "gagah",
  "gajah", "galang", "garam", "garis", "gelap", "gema", "gerak", "gita",
  "gunung", "hangat", "harap", "harta", "hati", "hawa", "hebat", "hijau",
  "hilang", "hujan", "hutan", "ikatan", "ilmu", "indah", "ingat", "intan",
  "jaga", "jalan", "jamur", "jarak", "jaring", "jauh", "jernih", "jiwa",
  "juang", "jurang", "kabar", "kaca", "kaki", "kalbu", "karya", "kasih",
  "kawan", "kayu", "kecil", "kelana", "kembang", "kenang", "kerang", "keras",
  "kilat", "kipas", "kirana", "kolam", "kota", "kuat", "kunci", "kuning",
  "lagu", "laju", "lampu", "langit", "langkah", "lapang", "laut", "layar",
  "lebah", "lembah", "lentera", "lestari", "lidah", "lilin", "lintas", "lipat",
  "lugas", "luhur", "lurus", "madu", "maju", "malam", "mandi", "manis"
];

export function toBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

export function fromBase64Url(str: string): Uint8Array {
  const padded = str.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (str.length % 4)) % 4);
  const binary = atob(padded);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    out[i] = binary.charCodeAt(i);
  }
  return out;
}

export function randomHex(byteCount: number): string {
  const bytes = new Uint8Array(byteCount);
  crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

export function timingSafeEqual(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

async function derivePbkdf2Bits(
  secretBytes: Uint8Array,
  saltBytes: Uint8Array,
  iterations: number
): Promise<Uint8Array> {
  const key = await crypto.subtle.importKey(
    "raw",
    secretBytes,
    { name: "PBKDF2" },
    false,
    ["deriveBits"]
  );
  const bits = await crypto.subtle.deriveBits(
    {
      name: "PBKDF2",
      hash: "SHA-256",
      salt: saltBytes,
      iterations
    },
    key,
    256
  );
  return new Uint8Array(bits);
}

/**
 * PBKDF2-SHA256 >= 210,000 iterations.
 * Falls back cleanly to 3 x 70,000 chained rounds if workerd caps single-call iterations at 100,000.
 */
export async function hashPassword(
  password: string,
  existingSaltHex?: string
): Promise<{ hash: string; salt: string }> {
  const salt = existingSaltHex ?? randomHex(16);
  const saltBytes = encoder.encode(salt);
  const passBytes = encoder.encode(password);

  try {
    const derived = await derivePbkdf2Bits(passBytes, saltBytes, 210_000);
    return { hash: `pbkdf2_210k:${toBase64Url(derived)}`, salt };
  } catch {
    let current = passBytes;
    for (let round = 0; round < 3; round++) {
      current = await derivePbkdf2Bits(current, saltBytes, 70_000);
    }
    return { hash: `pbkdf2_3x70k:${toBase64Url(current)}`, salt };
  }
}

export async function verifyPassword(
  password: string,
  storedHash: string,
  storedSalt: string
): Promise<boolean> {
  const saltBytes = encoder.encode(storedSalt);
  const passBytes = encoder.encode(password);

  if (storedHash.startsWith("pbkdf2_210k:")) {
    const expected = fromBase64Url(storedHash.slice("pbkdf2_210k:".length));
    const derived = await derivePbkdf2Bits(passBytes, saltBytes, 210_000);
    return timingSafeEqual(derived, expected);
  }
  if (storedHash.startsWith("pbkdf2_3x70k:")) {
    const expected = fromBase64Url(storedHash.slice("pbkdf2_3x70k:".length));
    let current = passBytes;
    for (let round = 0; round < 3; round++) {
      current = await derivePbkdf2Bits(current, saltBytes, 70_000);
    }
    return timingSafeEqual(current, expected);
  }
  return false;
}

export function generateRecoveryPhrase(): string[] {
  const random = new Uint8Array(12);
  crypto.getRandomValues(random);
  return Array.from(random, (byte) => RECOVERY_WORDS[byte % RECOVERY_WORDS.length]);
}

export async function sha256Base64Url(input: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(input));
  return toBase64Url(new Uint8Array(digest));
}

export interface JwtPayload {
  sub: string;
  sid: string;
  typ: "access" | "refresh";
  iat: number;
  exp: number;
}

export async function signJwt(
  payload: Omit<JwtPayload, "iat" | "exp">,
  ttlSec: number,
  secret: string
): Promise<string> {
  if (!secret || secret.length < 16) {
    throw new Error("JWT_SECRET belum dikonfigurasi pada Worker secrets.");
  }
  const now = Math.floor(Date.now() / 1000);
  const fullPayload: JwtPayload = {
    ...payload,
    iat: now,
    exp: now + ttlSec
  };

  const headerPart = toBase64Url(encoder.encode(JSON.stringify({ alg: "HS256", typ: "JWT" })));
  const payloadPart = toBase64Url(encoder.encode(JSON.stringify(fullPayload)));
  const signingInput = `${headerPart}.${payloadPart}`;

  const key = await crypto.subtle.importKey(
    "raw",
    encoder.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign("HMAC", key, encoder.encode(signingInput));
  return `${signingInput}.${toBase64Url(new Uint8Array(signature))}`;
}

export async function verifyJwt(token: string, secret: string): Promise<JwtPayload | null> {
  if (!secret || secret.length < 16) return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;

  const [headerPart, payloadPart, sigPart] = parts;
  const signingInput = `${headerPart}.${payloadPart}`;

  const key = await crypto.subtle.importKey(
    "raw",
    encoder.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["verify"]
  );

  let sigBytes: Uint8Array;
  try {
    sigBytes = fromBase64Url(sigPart);
  } catch {
    return null;
  }

  const valid = await crypto.subtle.verify("HMAC", key, sigBytes, encoder.encode(signingInput));
  if (!valid) return null;

  try {
    const parsed = JSON.parse(decoder.decode(fromBase64Url(payloadPart))) as JwtPayload;
    const now = Math.floor(Date.now() / 1000);
    if (!parsed.sub || !parsed.sid || parsed.exp <= now) return null;
    return parsed;
  } catch {
    return null;
  }
}
