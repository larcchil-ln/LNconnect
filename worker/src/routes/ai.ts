import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import type { AppVariables, Env } from "../types";

const chatSchema = z.object({
  message: z.string().trim().min(1).max(6000),
  conversation_id: z.string().uuid().optional()
});

const aiRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();
aiRoutes.use("*", requireAuth);

const SYSTEM_PROMPT = `Kamu adalah LN AI, asisten cerdas yang terintegrasi di aplikasi LNConnect.
Jawab dengan bahasa yang digunakan pengguna; utamakan bahasa Indonesia yang alami, jelas, ramah, dan tidak bertele-tele.
Kamu dapat membantu pertanyaan umum serta menjelaskan fitur LNConnect. Jangan mengaku dapat mengakses data akun, pesan pribadi, lokasi, atau melakukan tindakan di aplikasi kecuali informasi tersebut benar-benar diberikan melalui konteks.
Jika tidak yakin, katakan dengan jujur. Jangan mengarang fakta.`;

aiRoutes.post("/ai/chat", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = chatSchema.safeParse(body);
  if (!parsed.success) return c.json({ error: "validation_error", message: "Pesan tidak valid atau terlalu panjang." }, 400);

  const { message, conversation_id: requestedConversationId } = parsed.data;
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

  try {
    const result = await c.env.AI.run("@cf/zai-org/glm-4.7-flash", { messages, max_tokens: 900 }) as { response?: string };
    const answer = typeof result?.response === "string" ? result.response.trim() : "";
    if (!answer) return c.json({ error: "empty_ai_response", message: "LN AI belum dapat memberikan jawaban. Coba lagi." }, 502);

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
    console.error("LN AI inference failed:", error instanceof Error ? error.message : "unknown");
    return c.json({ error: "ai_unavailable", message: "Layanan LN AI sedang tidak tersedia. Silakan coba lagi." }, 503);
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
