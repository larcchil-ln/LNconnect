export interface Env {
  DB: D1Database;
  MEDIA_BUCKET: R2Bucket;
  RATE_LIMIT_KV: KVNamespace;
  USER_HUB: DurableObjectNamespace;
  CALL_ROOM: DurableObjectNamespace;
  AI: Ai;
  JWT_SECRET: string;
  ALLOWED_ORIGINS?: string;
  /** API key Tavily (opsional) untuk data real-time berita/info umum di LN AI. */
  TAVILY_API_KEY?: string;
  /** API key / token TMDB (secret, opsional) untuk kartu film bioskop dengan poster di LN AI. */
  TMDB_API_KEY?: string;
  /** API key ElevenLabs (secret) untuk suara LN AI mode Leo. */
  ELEVENLABS_API_KEY?: string;
  /** ID suara ElevenLabs (opsional). Kosong = suara bawaan di ai.ts. */
  ELEVENLABS_VOICE_ID?: string;
  /** ID model TTS ElevenLabs (opsional). Kosong = Flash v2.5 bawaan di ai.ts. */
  ELEVENLABS_MODEL_ID?: string;
  /** API key Google AI Studio (secret, opsional). Ada = LN AI memakai Gemini lebih dulu, Workers AI jadi cadangan. */
  GEMINI_API_KEY?: string;
  /** ID model Gemini (opsional). Kosong = GEMINI_DEFAULT_MODEL di ai.ts. Lihat daftar model gratis di Google AI Studio. */
  GEMINI_MODEL?: string;
  /** ID model Gemini untuk membuat gambar (opsional). Kosong = gemini-2.5-flash-image di ai.ts. */
  GEMINI_IMAGE_MODEL?: string;
  /** API key Groq (secret, opsional). Ada = jadi cadangan kedua setelah Gemini, dan utama untuk koreksi dokumen. */
  GROQ_API_KEY?: string;
  /** ID model Groq (opsional). Kosong = openai/gpt-oss-120b di ai.ts. */
  GROQ_MODEL?: string;
  TURN_KEY_ID?: string;
  TURN_API_TOKEN?: string;
  FCM_SERVICE_ACCOUNT_JSON?: string;
}

export interface AuthContext {
  userId: string;
  sessionId: string;
}

export interface AppVariables {
  auth: AuthContext;
}
