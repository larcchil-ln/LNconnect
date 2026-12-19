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
