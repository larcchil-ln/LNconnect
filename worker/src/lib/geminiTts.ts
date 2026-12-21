import type { Env } from "../types";

/** Model TTS Gemini bawaan. Bisa diganti lewat variabel GEMINI_TTS_MODEL (mis. "gemini-2.5-pro-preview-tts"). */
export const GEMINI_TTS_DEFAULT_MODEL = "gemini-3.8-flash-lite-tts";

export type GeminiTtsResult =
  | { ok: true; wav: ArrayBuffer }
  | { ok: false; status: number; detail: string };

function b64ToBytes(b64: string): Uint8Array {
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

/** Bungkus PCM 16-bit little-endian mono menjadi file WAV agar bisa diputar pemutar biasa. */
export function pcm16ToWav(pcm: Uint8Array, sampleRate = 24000, channels = 1): Uint8Array {
  const header = new ArrayBuffer(44);
  const v = new DataView(header);
  const tag = (offset: number, s: string) => {
    for (let i = 0; i < s.length; i++) v.setUint8(offset + i, s.charCodeAt(i));
  };
  tag(0, "RIFF");
  v.setUint32(4, 36 + pcm.length, true);
  tag(8, "WAVE");
  tag(12, "fmt ");
  v.setUint32(16, 16, true);
  v.setUint16(20, 1, true);
  v.setUint16(22, channels, true);
  v.setUint32(24, sampleRate, true);
  v.setUint32(28, sampleRate * channels * 2, true);
  v.setUint16(32, channels * 2, true);
  v.setUint16(34, 16, true);
  tag(36, "data");
  v.setUint32(40, pcm.length, true);
  const out = new Uint8Array(44 + pcm.length);
  out.set(new Uint8Array(header), 0);
  out.set(pcm, 44);
  return out;
}

/** Cari data audio base64 di JSON balasan (bentuknya berbeda antar versi API Gemini). */
function findAudio(node: unknown, depth = 0): { data: string; mime: string } | null {
  if (!node || typeof node !== "object" || depth > 8) return null;
  const o = node as Record<string, unknown>;
  const mime =
    typeof o.mimeType === "string" ? o.mimeType : typeof o.mime_type === "string" ? o.mime_type : "";
  if (typeof o.data === "string" && o.data.length > 200 && (mime === "" || mime.startsWith("audio/"))) {
    return { data: o.data, mime };
  }
  for (const child of Array.isArray(node) ? node : Object.values(o)) {
    const found = findAudio(child, depth + 1);
    if (found) return found;
  }
  return null;
}

/** Model cadangan, dicoba berurutan bila model utama gagal (kuota habis, model dimatikan, dll). */
const GEMINI_TTS_FALLBACKS = [GEMINI_TTS_DEFAULT_MODEL, "gemini-3.8-flash-tts", "gemini-2.5-flash-preview-tts"];

export async function geminiTts(env: Env, text: string, voiceName: string): Promise<GeminiTtsResult> {
  const preferred = (env.GEMINI_TTS_MODEL ?? "").trim().replace(/[^A-Za-z0-9._-]/g, "");
  const models = [...new Set([preferred, ...GEMINI_TTS_FALLBACKS].filter(Boolean))];
  const deadline = Date.now() + 30000;
  const errors: string[] = [];
  let status = 502;
  for (const model of models) {
    const left = deadline - Date.now();
    if (left < 3000) break;
    const r = await geminiTtsWith(env, model, text, voiceName, Math.min(left, 15000));
    if (r.ok) return r;
    status = r.status;
    errors.push(`${model} ${r.status} ${r.detail.slice(0, 80)}`);
    // Key salah / belum diisi: ganti model tidak akan menolong.
    if (r.status === 401 || r.status === 403 || !env.GEMINI_API_KEY?.trim()) break;
  }
  return { ok: false, status, detail: errors.join(" | ") };
}

/** Minta suara dari satu model Gemini TTS. Audio dikembalikan sebagai WAV (24 kHz, mono, 16-bit). */
async function geminiTtsWith(env: Env, model: string, text: string, voiceName: string, timeoutMs: number): Promise<GeminiTtsResult> {
  const key = env.GEMINI_API_KEY?.trim();
  if (!key) return { ok: false, status: 503, detail: "GEMINI_API_KEY belum diisi" };
  const voice = voiceName.replace(/[^A-Za-z]/g, "") || "Kore";
  // Model seri 2.x memakai generateContent; model baru (3.x) memakai Interactions API.
  const legacy = /^gemini-2\./.test(model);
  const url = legacy
    ? `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`
    : "https://generativelanguage.googleapis.com/v1beta/interactions";
  const body = legacy
    ? {
        contents: [{ parts: [{ text }] }],
        generationConfig: {
          responseModalities: ["AUDIO"],
          speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName: voice } } }
        }
      }
    : {
        model,
        input: [{ type: "user_input", content: [{ type: "text", text }] }],
        response_format: { type: "audio" },
        generation_config: { speech_config: [{ voice }] }
      };
  try {
    const res = await fetch(url, {
      method: "POST",
      headers: { "x-goog-api-key": key, "Content-Type": "application/json" },
      body: JSON.stringify(body),
      signal: AbortSignal.timeout(timeoutMs)
    });
    if (!res.ok) {
      const detail = (await res.text().catch(() => "")).slice(0, 300);
      return { ok: false, status: res.status, detail };
    }
    const json: unknown = await res.json().catch(() => null);
    const audio = findAudio(json);
    if (!audio) return { ok: false, status: 502, detail: "Balasan Gemini tidak berisi audio" };
    const bytes = b64ToBytes(audio.data);
    const isWav =
      bytes.length > 12 && bytes[0] === 0x52 && bytes[1] === 0x49 && bytes[2] === 0x46 && bytes[3] === 0x46;
    if (isWav) return { ok: true, wav: bytes.buffer as ArrayBuffer };
    const rate = Number(/rate=(\d{4,6})/.exec(audio.mime)?.[1] ?? 24000);
    return { ok: true, wav: pcm16ToWav(bytes, rate).buffer as ArrayBuffer };
  } catch (error) {
    return { ok: false, status: 502, detail: error instanceof Error ? error.message.slice(0, 200) : "unknown" };
  }
}
