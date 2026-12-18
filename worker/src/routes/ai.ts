import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import { checkRateLimit } from "../lib/rateLimit";
import type { AppVariables, Env } from "../types";

const chatSchema = z.object({
  message: z.string().trim().min(1).max(6000),
  conversation_id: z.string().uuid().nullish()
});

const aiRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();
aiRoutes.use("*", requireAuth);


// Model Workers AI. Model baru (GLM, gpt-oss, dll.) membalas format OpenAI (choices[0].message.content),
// model lama membalas { response }. Kita dukung keduanya.
const AI_MODEL = "@cf/zai-org/glm-4.7-flash";

function extractAnswer(result: unknown): string {
  if (typeof result === "string") return result.trim();
  const r = result as any;
  let text = "";
  if (typeof r?.response === "string") text = r.response;
  else {
    const choice = r?.choices?.[0];
    const content = choice?.message?.content ?? choice?.text;
    if (typeof content === "string") text = content;
    else if (Array.isArray(content)) {
      text = content.map((p: any) => (typeof p === "string" ? p : p?.text ?? "")).join("");
    }
  }
  // buang blok "berpikir" jika model mengembalikannya
  return text.replace(/<think>[\s\S]*?<\/think>/gi, "").trim();
}

// Buat tabel LN AI otomatis kalau migrasi D1 belum pernah dijalankan (aman dipanggil berulang).
let aiTablesReady = false;
async function ensureAiTables(db: D1Database): Promise<void> {
  if (aiTablesReady) return;
  await db.batch([
    db.prepare(`CREATE TABLE IF NOT EXISTS ln_ai_conversations (
      id TEXT PRIMARY KEY, user_id TEXT NOT NULL, title TEXT NOT NULL,
      created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)`),
    db.prepare(`CREATE INDEX IF NOT EXISTS idx_ln_ai_conversations_user_updated
      ON ln_ai_conversations(user_id, updated_at DESC)`),
    db.prepare(`CREATE TABLE IF NOT EXISTS ln_ai_messages (
      id TEXT PRIMARY KEY, conversation_id TEXT NOT NULL, user_id TEXT NOT NULL,
      role TEXT NOT NULL CHECK (role IN ('user', 'assistant')), content TEXT NOT NULL,
      created_at INTEGER NOT NULL,
      FOREIGN KEY (conversation_id) REFERENCES ln_ai_conversations(id) ON DELETE CASCADE)`),
    db.prepare(`CREATE INDEX IF NOT EXISTS idx_ln_ai_messages_conversation_created
      ON ln_ai_messages(conversation_id, created_at ASC)`),
    db.prepare(`CREATE INDEX IF NOT EXISTS idx_ln_ai_messages_user
      ON ln_ai_messages(user_id, created_at DESC)`)
  ]);
  aiTablesReady = true;
}

aiRoutes.use("*", async (c, next) => {
  try { await ensureAiTables(c.env.DB); } catch (e) {
    console.error("LN AI ensure tables failed:", e instanceof Error ? e.message : "unknown");
  }
  await next();
});

const SYSTEM_PROMPT = `Kamu adalah LN AI, asisten cerdas yang terintegrasi di aplikasi LNConnect.
Jawab dengan bahasa yang digunakan pengguna; utamakan bahasa Indonesia yang alami, jelas, ramah, dan tidak bertele-tele.
Kamu dapat membantu pertanyaan umum serta menjelaskan fitur LNConnect. Jangan mengaku dapat mengakses data akun, pesan pribadi, lokasi, atau melakukan tindakan di aplikasi kecuali informasi tersebut benar-benar diberikan melalui konteks.
Jika tidak yakin, katakan dengan jujur. Jangan mengarang fakta.\nJawab ringkas dan langsung ke inti (sekitar 150-250 kata) kecuali pengguna meminta penjelasan panjang.`;

aiRoutes.post("/ai/chat", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = chatSchema.safeParse(body);
  if (!parsed.success) return c.json({ error: "validation_error", message: "Pesan tidak valid atau terlalu panjang." }, 400);

  const message = parsed.data.message;
  const requestedConversationId: string | undefined = parsed.data.conversation_id ?? undefined;
  const conversationId = requestedConversationId ?? crypto.randomUUID();

  if (requestedConversationId) {
    const owned = await c.env.DB.prepare(
      "SELECT id FROM ln_ai_conversations WHERE id = ? AND user_id = ?"
    ).bind(requestedConversationId, userId).first<{ id: string }>();
    if (!owned) return c.json({ error: "conversation_not_found", message: "Percakapan tidak ditemukan." }, 404);
  }

  const history = requestedConversationId
    ? await c.env.DB.prepare(
        `SELECT role, content FROM ln_ai_messages
         WHERE conversation_id = ? AND user_id = ? ORDER BY created_at DESC LIMIT 12`
      ).bind(conversationId, userId).all<{ role: "user" | "assistant"; content: string }>()
    : { results: [] as { role: "user" | "assistant"; content: string }[] };

  type AiChatMessage =
    | { role: "system"; content: string }
    | { role: "user"; content: string }
    | { role: "assistant"; content: string };

  const messages: AiChatMessage[] = [
    { role: "system", content: SYSTEM_PROMPT },
    ...(history.results ?? []).reverse().map((item): AiChatMessage => ({
      role: item.role,
      content: item.content
    })),
    { role: "user", content: message }
  ];

  let answer = "";
  try {
    const ai = c.env.AI as unknown as { run: (model: string, input: unknown) => Promise<unknown> };
    // Coba sampai 2 kali: percobaan pertama 4096 token, kedua 6000 token bila jawaban kosong
    // (model "berpikir" bisa menghabiskan jatah token sebelum menulis jawaban).
    for (const maxTokens of [4096, 6000]) {
      const result = await ai.run(AI_MODEL, { messages, max_tokens: maxTokens });
      answer = extractAnswer(result);
      if (answer) break;
      console.error("LN AI empty answer, raw:", JSON.stringify(result).slice(0, 500));
    }
  } catch (error) {
    const detail = error instanceof Error ? error.message : "unknown";
    console.error("LN AI inference failed:", detail);
    return c.json({ error: "ai_unavailable", message: "Layanan LN AI sedang tidak tersedia. Silakan coba lagi.", detail: detail.slice(0, 300) }, 503);
  }
  if (!answer) return c.json({ error: "empty_ai_response", message: "LN AI belum dapat memberikan jawaban. Coba lagi." }, 502);

  try {
    const now = Date.now();
    const title = message.length > 64 ? `${message.slice(0, 61)}...` : message;
    const statements = [];
    if (!requestedConversationId) {
      statements.push(c.env.DB.prepare(
        "INSERT INTO ln_ai_conversations (id, user_id, title, created_at, updated_at) VALUES (?, ?, ?, ?, ?)"
      ).bind(conversationId, userId, title, now, now));
    } else {
      statements.push(c.env.DB.prepare(
        "UPDATE ln_ai_conversations SET updated_at = ? WHERE id = ? AND user_id = ?"
      ).bind(now, conversationId, userId));
    }
    statements.push(
      c.env.DB.prepare(
        "INSERT INTO ln_ai_messages (id, conversation_id, user_id, role, content, created_at) VALUES (?, ?, ?, 'user', ?, ?)"
      ).bind(crypto.randomUUID(), conversationId, userId, message, now),
      c.env.DB.prepare(
        "INSERT INTO ln_ai_messages (id, conversation_id, user_id, role, content, created_at) VALUES (?, ?, ?, 'assistant', ?, ?)"
      ).bind(crypto.randomUUID(), conversationId, userId, answer, now + 1)
    );
    await c.env.DB.batch(statements);
    return c.json({ conversation_id: conversationId, answer, created_at: now });
  } catch (error) {
    const detail = error instanceof Error ? error.message : "unknown";
    console.error("LN AI save failed:", detail);
    // Jawaban AI tetap dikirim ke pengguna walau riwayat gagal disimpan.
    return c.json({ conversation_id: conversationId, answer, created_at: Date.now() });
  }
});


// ---------- Pembuat gambar ----------
const IMAGE_MODEL = "@cf/black-forest-labs/flux-1-schnell";
const imageSchema = z.object({ prompt: z.string().trim().min(3).max(1000) });

function bytesToBase64(bytes: Uint8Array): string {
  let binary = "";
  const chunk = 0x8000;
  for (let i = 0; i < bytes.length; i += chunk) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunk));
  }
  return btoa(binary);
}

async function extractImageBase64(result: unknown): Promise<string> {
  const r = result as any;
  if (typeof r?.image === "string" && r.image) return r.image;
  if (r instanceof ReadableStream) return bytesToBase64(new Uint8Array(await new Response(r).arrayBuffer()));
  if (r instanceof ArrayBuffer) return bytesToBase64(new Uint8Array(r));
  if (r instanceof Uint8Array) return bytesToBase64(r);
  return "";
}

aiRoutes.post("/ai/image", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = imageSchema.safeParse(body);
  if (!parsed.success) return c.json({ error: "validation_error", message: "Deskripsi gambar terlalu pendek atau terlalu panjang." }, 400);

  const rl = await checkRateLimit(c.env.RATE_LIMIT_KV, `rl:aiimg:${userId}`, 20, 3600);
  if (!rl.allowed) {
    return c.json({ error: "rate_limited", message: `Batas pembuatan gambar tercapai. Coba lagi dalam ${Math.ceil(rl.retryAfterSec / 60)} menit.` }, 429);
  }

  try {
    const ai = c.env.AI as unknown as { run: (model: string, input: unknown) => Promise<unknown> };
    const result = await ai.run(IMAGE_MODEL, { prompt: parsed.data.prompt, steps: 6 });
    const imageBase64 = await extractImageBase64(result);
    if (!imageBase64) {
      console.error("LN AI image empty, raw:", JSON.stringify(result).slice(0, 300));
      return c.json({ error: "empty_ai_response", message: "Gambar belum berhasil dibuat. Coba deskripsi lain." }, 502);
    }
    return c.json({ image_base64: imageBase64, mime: "image/jpeg" });
  } catch (error) {
    const detail = error instanceof Error ? error.message : "unknown";
    console.error("LN AI image failed:", detail);
    return c.json({ error: "ai_unavailable", message: "Pembuat gambar sedang tidak tersedia.", detail: detail.slice(0, 300) }, 503);
  }
});

aiRoutes.get("/ai/conversations", async (c) => {
  const { userId } = c.get("auth");
  const rows = await c.env.DB.prepare(
    "SELECT id, title, created_at, updated_at FROM ln_ai_conversations WHERE user_id = ? ORDER BY updated_at DESC LIMIT 50"
  ).bind(userId).all();
  return c.json({ conversations: rows.results ?? [] });
});

aiRoutes.get("/ai/conversations/:id/messages", async (c) => {
  const { userId } = c.get("auth");
  const conversationId = c.req.param("id");
  const owned = await c.env.DB.prepare(
    "SELECT id FROM ln_ai_conversations WHERE id = ? AND user_id = ?"
  ).bind(conversationId, userId).first<{ id: string }>();
  if (!owned) return c.json({ error: "conversation_not_found", message: "Percakapan tidak ditemukan." }, 404);
  const rows = await c.env.DB.prepare(
    "SELECT id, role, content, created_at FROM ln_ai_messages WHERE conversation_id = ? AND user_id = ? ORDER BY created_at ASC LIMIT 200"
  ).bind(conversationId, userId).all();
  return c.json({ messages: rows.results ?? [] });
});

export { aiRoutes };
