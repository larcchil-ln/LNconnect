export interface Env {
  DB: D1Database;
  MEDIA_BUCKET: R2Bucket;
  RATE_LIMIT_KV: KVNamespace;
  USER_HUB: DurableObjectNamespace;
  CALL_ROOM: DurableObjectNamespace;
  AI: Ai;
  JWT_SECRET: string;
  /** "1" = server menolak pesan non-terenkripsi (E2EE wajib). Kosong/"0" = masa transisi. */
  E2EE_REQUIRED?: string;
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
  /** "gemini" = suara utama LN AI memakai Gemini TTS. Kosong = ElevenLabs (bila key-nya ada). */
  TTS_PROVIDER?: string;
  /** Model Gemini TTS (opsional). Kosong = bawaan di geminiTts.ts. */
  GEMINI_TTS_MODEL?: string;
  /** ID model Gemini untuk membuat gambar (opsional). Kosong = gemini-2.5-flash-image di ai.ts. */
  GEMINI_IMAGE_MODEL?: string;
  /** API key Groq (secret, opsional). Ada = jadi cadangan kedua setelah Gemini, dan utama untuk koreksi dokumen. */
  GROQ_API_KEY?: string;
  /** ID model Groq (opsional). Kosong = openai/gpt-oss-120b di ai.ts. */
  GROQ_MODEL?: string;
  /** API key Mistral (secret, opsional). Jadi cadangan setelah Gemini dan Groq. */
  MISTRAL_API_KEY?: string;
  /** ID model Mistral (opsional). Kosong = mistral-small-latest di ai.ts. */
  MISTRAL_MODEL?: string;
  /** API key NVIDIA NIM dari build.nvidia.com (secret, opsional). */
  NVIDIA_API_KEY?: string;
  /** ID model NVIDIA (opsional). Kosong = meta/llama-3.3-70b-instruct di ai.ts. */
  NVIDIA_MODEL?: string;
  /** API key OpenRouter (secret, opsional). */
  OPENROUTER_API_KEY?: string;
  /** ID model OpenRouter (opsional). Kosong = openrouter/free (router model gratis) di ai.ts. */
  OPENROUTER_MODEL?: string;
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
