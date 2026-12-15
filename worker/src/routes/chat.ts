import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import { isUserOnline, pushToUserHub, sanitizeMessageBody } from "../lib/realtime";
import type { AppVariables, Env } from "../types";

const startChatSchema = z.object({
  peer_user_id: z.string().min(1).max(64)
});

const prefsSchema = z.object({
  pinned: z.boolean().optional(),
  archived: z.boolean().optional(),
  muted: z.boolean().optional()
});

const sendMessageSchema = z.object({
  chat_id: z.string().min(1).max(64),
  client_id: z.string().min(1).max(64).optional(),
  type: z.enum(["text"]).default("text"),
  body: z.string().min(1, "Pesan tidak boleh kosong").max(4000),
  reply_to: z.string().max(64).nullable().optional()
});

const receiptDeliveredSchema = z.object({
  message_ids: z.array(z.string().min(1).max(64)).min(1).max(100)
});

const receiptReadSchema = z.object({
  chat_id: z.string().min(1).max(64),
  last_message_id: z.string().min(1).max(64).optional()
});

export const chatRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

chatRoutes.use("*", requireAuth);

chatRoutes.get("/users/search", async (c) => {
  const { userId } = c.get("auth");
  const q = (c.req.query("q") ?? "").trim().toLowerCase();
  if (q.length < 1) {
    return c.json({ users: [] });
  }
  const likePattern = `%${q}%`;
  const rows = await c.env.DB.prepare(
    `SELECT id, username, display_name, bio, avatar_key, last_seen
     FROM users
     WHERE id != ?
       AND (LOWER(username) LIKE ? OR LOWER(display_name) LIKE ?)
       AND id NOT IN (SELECT blocked_id FROM blocks WHERE user_id = ?)
       AND id NOT IN (SELECT user_id FROM blocks WHERE blocked_id = ?)
     ORDER BY username ASC
     LIMIT 25`
  )
    .bind(userId, likePattern, likePattern, userId, userId)
    .all<{
      id: string;
      username: string;
      display_name: string;
      bio: string;
      avatar_key: string | null;
      last_seen: number;
    }>();

  const enriched = await Promise.all(
    (rows.results ?? []).map(async (u) => ({
      ...u,
      online: await isUserOnline(c.env, u.id)
    }))
  );
  return c.json({ users: enriched });
});

chatRoutes.post("/chats/start", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = startChatSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "ID pengguna tidak valid." }, 400);
  }
  const peerId = parsed.data.peer_user_id;
  if (peerId === userId) {
    return c.json({ error: "invalid_peer", message: "Tidak dapat memulai chat dengan diri sendiri." }, 400);
  }

  const peer = await c.env.DB.prepare(
    "SELECT id, username, display_name, bio, avatar_key, last_seen FROM users WHERE id = ?"
  )
    .bind(peerId)
    .first<{
      id: string;
      username: string;
      display_name: string;
      bio: string;
      avatar_key: string | null;
      last_seen: number;
    }>();
  if (!peer) {
    return c.json({ error: "not_found", message: "Pengguna tidak ditemukan." }, 404);
  }

  const blocked = await c.env.DB.prepare(
    "SELECT 1 FROM blocks WHERE (user_id = ? AND blocked_id = ?) OR (user_id = ? AND blocked_id = ?)"
  )
    .bind(userId, peerId, peerId, userId)
    .first();
  if (blocked) {
    return c.json({ error: "blocked", message: "Pengguna diblokir." }, 403);
  }

  const existing = await c.env.DB.prepare(
    `SELECT c.id
     FROM chats c
     JOIN chat_members m1 ON c.id = m1.chat_id AND m1.user_id = ?
     JOIN chat_members m2 ON c.id = m2.chat_id AND m2.user_id = ?
     WHERE c.type = 'dm'
     LIMIT 1`
  )
    .bind(userId, peerId)
    .first<{ id: string }>();

  let chatId = existing?.id;
  const nowMs = Date.now();

  if (!chatId) {
    chatId = crypto.randomUUID();
    await c.env.DB.batch([
      c.env.DB.prepare(
        "INSERT INTO chats (id, type, title, avatar_key, created_by, created_at) VALUES (?, 'dm', NULL, NULL, ?, ?)"
      ).bind(chatId, userId, nowMs),
      c.env.DB.prepare(
        "INSERT INTO chat_members (chat_id, user_id, role) VALUES (?, ?, 'member')"
      ).bind(chatId, userId),
      c.env.DB.prepare(
        "INSERT INTO chat_members (chat_id, user_id, role) VALUES (?, ?, 'member')"
      ).bind(chatId, peerId)
    ]);
  } else {
    // Unarchive if user explicitly starts/opens it
    await c.env.DB.prepare(
      "UPDATE chat_members SET archived = 0 WHERE chat_id = ? AND user_id = ?"
    )
      .bind(chatId, userId)
      .run();
  }

  return c.json({
    chat: {
      id: chatId,
      type: "dm",
      title: peer.display_name,
      peer_user_id: peer.id,
      peer_username: peer.username,
      peer_display_name: peer.display_name,
      peer_avatar_key: peer.avatar_key,
      peer_online: await isUserOnline(c.env, peer.id),
      peer_last_seen: peer.last_seen,
      created_at: nowMs
    }
  });
});

chatRoutes.get("/chats", async (c) => {
  const { userId } = c.get("auth");
  const rows = await c.env.DB.prepare(
    `SELECT c.id, c.type, c.title, c.avatar_key, c.created_at,
            cm.muted, cm.archived, cm.pinned, cm.cleared_at, cm.last_read_message_id
     FROM chats c
     JOIN chat_members cm ON c.id = cm.chat_id
     WHERE cm.user_id = ?`
  )
    .bind(userId)
    .all<{
      id: string;
      type: string;
      title: string | null;
      avatar_key: string | null;
      created_at: number;
      muted: number;
      archived: number;
      pinned: number;
      cleared_at: number;
      last_read_message_id: string | null;
    }>();

  const items = await Promise.all(
    (rows.results ?? []).map(async (chat) => {
      let peerUserId: string | null = null;
      let peerUsername: string | null = null;
      let peerDisplayName: string | null = chat.title;
      let peerAvatarKey: string | null = chat.avatar_key;
      let peerOnline = false;
      let peerLastSeen = 0;

      if (chat.type === "dm") {
        const peer = await c.env.DB.prepare(
          `SELECT u.id, u.username, u.display_name, u.avatar_key, u.last_seen
           FROM chat_members cm
           JOIN users u ON u.id = cm.user_id
           WHERE cm.chat_id = ? AND cm.user_id != ?
           LIMIT 1`
        )
          .bind(chat.id, userId)
          .first<{
            id: string;
            username: string;
            display_name: string;
            avatar_key: string | null;
            last_seen: number;
          }>();
        if (peer) {
          peerUserId = peer.id;
          peerUsername = peer.username;
          peerDisplayName = peer.display_name;
          peerAvatarKey = peer.avatar_key;
          peerLastSeen = peer.last_seen;
          peerOnline = await isUserOnline(c.env, peer.id);
        }
      }

      const lastMsg = await c.env.DB.prepare(
        `SELECT m.id, m.sender_id, m.type, m.body, m.created_at
         FROM messages m
         WHERE m.chat_id = ? AND m.deleted_at IS NULL AND m.created_at > ?
         ORDER BY m.created_at DESC
         LIMIT 1`
      )
        .bind(chat.id, chat.cleared_at)
        .first<{
          id: string;
          sender_id: string;
          type: string;
          body: string;
          created_at: number;
        }>();

      let lastMessageStatus: string | null = null;
      if (lastMsg && lastMsg.sender_id === userId) {
        const receipt = await c.env.DB.prepare(
          `SELECT MIN(CASE WHEN read_at IS NOT NULL THEN 3 WHEN delivered_at IS NOT NULL THEN 2 ELSE 1 END) AS min_stage
           FROM message_receipts
           WHERE message_id = ? AND user_id != ?`
        )
          .bind(lastMsg.id, userId)
          .first<{ min_stage: number | null }>();
        lastMessageStatus = whenStatus(receipt?.min_stage ?? 1);
      }

      const unreadRow = await c.env.DB.prepare(
        `SELECT COUNT(*) AS cnt
         FROM messages m
         LEFT JOIN message_receipts mr ON mr.message_id = m.id AND mr.user_id = ?
         WHERE m.chat_id = ?
           AND m.sender_id != ?
           AND m.deleted_at IS NULL
           AND m.created_at > ?
           AND mr.read_at IS NULL`
      )
        .bind(userId, chat.id, userId, chat.cleared_at)
        .first<{ cnt: number }>();

      return {
        id: chat.id,
        type: chat.type,
        title: peerDisplayName ?? "Chat",
        peer_user_id: peerUserId,
        peer_username: peerUsername,
        peer_display_name: peerDisplayName,
        peer_avatar_key: peerAvatarKey,
        peer_online: peerOnline,
        peer_last_seen: peerLastSeen,
        last_message_id: lastMsg?.id ?? null,
        last_message_text: lastMsg?.body ?? null,
        last_message_time: lastMsg?.created_at ?? chat.created_at,
        last_message_sender_id: lastMsg?.sender_id ?? null,
        last_message_status: lastMessageStatus,
        unread_count: unreadRow?.cnt ?? 0,
        pinned: chat.pinned === 1,
        archived: chat.archived === 1,
        muted: chat.muted === 1
      };
    })
  );

  items.sort((a, b) => {
    if (a.pinned !== b.pinned) return a.pinned ? -1 : 1;
    return b.last_message_time - a.last_message_time;
  });

  return c.json({ chats: items });
});

function whenStatus(stage: number): string {
  if (stage >= 3) return "read";
  if (stage === 2) return "delivered";
  return "sent";
}

chatRoutes.patch("/chats/:id/prefs", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");
  const body = await c.req.json().catch(() => null);
  const parsed = prefsSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Preferensi tidak valid." }, 400);
  }

  const member = await c.env.DB.prepare(
    "SELECT pinned, archived, muted FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first<{ pinned: number; archived: number; muted: number }>();

  if (!member) {
    return c.json({ error: "forbidden", message: "Bukan anggota chat." }, 403);
  }

  if (parsed.data.pinned === true && member.pinned === 0) {
    const countRow = await c.env.DB.prepare(
      "SELECT COUNT(*) AS cnt FROM chat_members WHERE user_id = ? AND pinned = 1"
    )
      .bind(userId)
      .first<{ cnt: number }>();
    if ((countRow?.cnt ?? 0) >= 3) {
      return c.json({ error: "pin_limit", message: "Maksimal 3 chat yang bisa disematkan." }, 400);
    }
  }

  const nextPinned = parsed.data.pinned !== undefined ? (parsed.data.pinned ? 1 : 0) : member.pinned;
  const nextArchived = parsed.data.archived !== undefined ? (parsed.data.archived ? 1 : 0) : member.archived;
  const nextMuted = parsed.data.muted !== undefined ? (parsed.data.muted ? 1 : 0) : member.muted;

  await c.env.DB.prepare(
    "UPDATE chat_members SET pinned = ?, archived = ?, muted = ? WHERE chat_id = ? AND user_id = ?"
  )
    .bind(nextPinned, nextArchived, nextMuted, chatId, userId)
    .run();

  return c.json({ ok: true, pinned: nextPinned === 1, archived: nextArchived === 1, muted: nextMuted === 1 });
});

chatRoutes.delete("/chats/:id", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");
  const nowMs = Date.now();
  await c.env.DB.prepare(
    "UPDATE chat_members SET cleared_at = ?, archived = 1, pinned = 0 WHERE chat_id = ? AND user_id = ?"
  )
    .bind(nowMs, chatId, userId)
    .run();
  return c.json({ ok: true });
});

chatRoutes.get("/chats/:id/messages", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");
  const cursor = Number(c.req.query("cursor") ?? "0");
  const limit = Math.min(Math.max(Number(c.req.query("limit") ?? "40"), 1), 80);

  const member = await c.env.DB.prepare(
    "SELECT cleared_at FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first<{ cleared_at: number }>();
  if (!member) {
    return c.json({ error: "forbidden", message: "Akses ditolak." }, 403);
  }

  const query = cursor > 0
    ? `SELECT m.id, m.chat_id, m.sender_id, u.display_name AS sender_name, m.type, m.body,
              m.reply_to, m.edited_at, m.deleted_at, m.created_at
       FROM messages m
       JOIN users u ON u.id = m.sender_id
       WHERE m.chat_id = ? AND m.created_at > ? AND m.created_at < ? AND m.deleted_at IS NULL
       ORDER BY m.created_at DESC
       LIMIT ?`
    : `SELECT m.id, m.chat_id, m.sender_id, u.display_name AS sender_name, m.type, m.body,
              m.reply_to, m.edited_at, m.deleted_at, m.created_at
       FROM messages m
       JOIN users u ON u.id = m.sender_id
       WHERE m.chat_id = ? AND m.created_at > ? AND m.deleted_at IS NULL
       ORDER BY m.created_at DESC
       LIMIT ?`;

  const stmt = cursor > 0
    ? c.env.DB.prepare(query).bind(chatId, member.cleared_at, cursor, limit)
    : c.env.DB.prepare(query).bind(chatId, member.cleared_at, limit);

  const rows = await stmt.all<{
    id: string;
    chat_id: string;
    sender_id: string;
    sender_name: string;
    type: string;
    body: string;
    reply_to: string | null;
    edited_at: number | null;
    deleted_at: number | null;
    created_at: number;
  }>();

  const messages = await Promise.all(
    (rows.results ?? []).map(async (m) => {
      let status = "sent";
      if (m.sender_id === userId) {
        const r = await c.env.DB.prepare(
          `SELECT MIN(CASE WHEN read_at IS NOT NULL THEN 3 WHEN delivered_at IS NOT NULL THEN 2 ELSE 1 END) AS min_stage
           FROM message_receipts WHERE message_id = ? AND user_id != ?`
        )
          .bind(m.id, userId)
          .first<{ min_stage: number | null }>();
        status = whenStatus(r?.min_stage ?? 1);
      }
      return { ...m, status };
    })
  );

  const nextCursor = messages.length === limit ? messages[messages.length - 1].created_at : null;
  return c.json({ messages, next_cursor: nextCursor });
});

chatRoutes.post("/messages", async (c) => {
  const { userId } = c.get("auth");
  const rawBody = await c.req.json().catch(() => null);
  const parsed = sendMessageSchema.safeParse(rawBody);
  if (!parsed.success) {
    return c.json(
      { error: "validation_error", message: parsed.error.issues[0]?.message ?? "Pesan tidak valid." },
      400
    );
  }

  const chatId = parsed.data.chat_id;
  const cleanBody = sanitizeMessageBody(parsed.data.body);
  if (!cleanBody) {
    return c.json({ error: "validation_error", message: "Pesan tidak boleh kosong." }, 400);
  }

  const member = await c.env.DB.prepare(
    "SELECT 1 FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first();
  if (!member) {
    return c.json({ error: "forbidden", message: "Bukan anggota chat." }, 403);
  }

  const messageId = parsed.data.client_id ?? crypto.randomUUID();
  // Idempotency check for outbox retries
  const existing = await c.env.DB.prepare(
    "SELECT id, chat_id, sender_id, type, body, reply_to, created_at FROM messages WHERE id = ?"
  )
    .bind(messageId)
    .first<{
      id: string;
      chat_id: string;
      sender_id: string;
      type: string;
      body: string;
      reply_to: string | null;
      created_at: number;
    }>();

  const sender = await c.env.DB.prepare("SELECT display_name FROM users WHERE id = ?")
    .bind(userId)
    .first<{ display_name: string }>();

  if (existing) {
    return c.json({
      message: {
        ...existing,
        sender_name: sender?.display_name ?? "Pengguna",
        status: "sent"
      }
    });
  }

  const nowMs = Date.now();
  const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(chatId)
    .all<{ user_id: string }>();
  const recipients = (members.results ?? []).map((m) => m.user_id).filter((id) => id !== userId);

  const stmts: D1PreparedStatement[] = [
    c.env.DB.prepare(
      `INSERT INTO messages (id, chat_id, sender_id, type, body, reply_to, created_at)
       VALUES (?, ?, ?, ?, ?, ?, ?)`
    ).bind(messageId, chatId, userId, parsed.data.type, cleanBody, parsed.data.reply_to ?? null, nowMs)
  ];
  for (const recipientId of recipients) {
    stmts.push(
      c.env.DB.prepare(
        "INSERT OR IGNORE INTO message_receipts (message_id, user_id) VALUES (?, ?)"
      ).bind(messageId, recipientId)
    );
  }
  await c.env.DB.batch(stmts);

  const dto = {
    id: messageId,
    chat_id: chatId,
    sender_id: userId,
    sender_name: sender?.display_name ?? "Pengguna",
    type: parsed.data.type,
    body: cleanBody,
    reply_to: parsed.data.reply_to ?? null,
    edited_at: null,
    deleted_at: null,
    created_at: nowMs,
    status: "sent"
  };

  // Fan out realtime event to all members (including sender's other devices)
  const event = { type: "message.new", message: dto };
  await Promise.all((members.results ?? []).map((m) => pushToUserHub(c.env, m.user_id, event)));

  return c.json({ message: dto }, 201);
});

chatRoutes.post("/messages/delivered", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = receiptDeliveredSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error" }, 400);
  }

  const nowMs = Date.now();
  const updatedSenders = new Map<string, { chatId: string; messageIds: string[] }>();

  for (const msgId of parsed.data.message_ids) {
    const msg = await c.env.DB.prepare(
      `SELECT m.id, m.chat_id, m.sender_id
       FROM messages m
       JOIN chat_members cm ON cm.chat_id = m.chat_id AND cm.user_id = ?
       WHERE m.id = ? AND m.sender_id != ?`
    )
      .bind(userId, msgId, userId)
      .first<{ id: string; chat_id: string; sender_id: string }>();
    if (!msg) continue;

    await c.env.DB.prepare(
      `UPDATE message_receipts
       SET delivered_at = COALESCE(delivered_at, ?)
       WHERE message_id = ? AND user_id = ?`
    )
      .bind(nowMs, msgId, userId)
      .run();

    const entry = updatedSenders.get(msg.sender_id) ?? { chatId: msg.chat_id, messageIds: [] };
    entry.messageIds.push(msgId);
    updatedSenders.set(msg.sender_id, entry);
  }

  await Promise.all(
    Array.from(updatedSenders.entries()).map(([senderId, info]) =>
      pushToUserHub(c.env, senderId, {
        type: "receipt",
        chat_id: info.chatId,
        message_ids: info.messageIds,
        status: "delivered",
        by_user_id: userId,
        at: nowMs
      })
    )
  );

  return c.json({ ok: true });
});

chatRoutes.post("/messages/read", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = receiptReadSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error" }, 400);
  }

  const { chat_id: chatId, last_message_id: lastMessageId } = parsed.data;
  const member = await c.env.DB.prepare(
    "SELECT 1 FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first();
  if (!member) {
    return c.json({ error: "forbidden" }, 403);
  }

  const nowMs = Date.now();
  const unreadRows = await c.env.DB.prepare(
    `SELECT m.id, m.sender_id
     FROM messages m
     JOIN message_receipts mr ON mr.message_id = m.id AND mr.user_id = ?
     WHERE m.chat_id = ? AND m.sender_id != ? AND mr.read_at IS NULL`
  )
    .bind(userId, chatId, userId)
    .all<{ id: string; sender_id: string }>();

  const stmts: D1PreparedStatement[] = [];
  const bySender = new Map<string, string[]>();

  for (const row of unreadRows.results ?? []) {
    stmts.push(
      c.env.DB.prepare(
        `UPDATE message_receipts
         SET delivered_at = COALESCE(delivered_at, ?), read_at = ?
         WHERE message_id = ? AND user_id = ?`
      ).bind(nowMs, nowMs, row.id, userId)
    );
    const list = bySender.get(row.sender_id) ?? [];
    list.push(row.id);
    bySender.set(row.sender_id, list);
  }

  if (lastMessageId) {
    stmts.push(
      c.env.DB.prepare(
        "UPDATE chat_members SET last_read_message_id = ? WHERE chat_id = ? AND user_id = ?"
      ).bind(lastMessageId, chatId, userId)
    );
  }

  if (stmts.length > 0) {
    await c.env.DB.batch(stmts);
  }

  await Promise.all(
    Array.from(bySender.entries()).map(([senderId, ids]) =>
      pushToUserHub(c.env, senderId, {
        type: "receipt",
        chat_id: chatId,
        message_ids: ids,
        status: "read",
        by_user_id: userId,
        at: nowMs
      })
    )
  );

  return c.json({ ok: true, count: (unreadRows.results ?? []).length });
});

chatRoutes.get("/search", async (c) => {
  const { userId } = c.get("auth");
  const q = (c.req.query("q") ?? "").trim();
  if (q.length < 2) {
    return c.json({ results: [] });
  }

  // Escape FTS5 special tokens by quoting phrase
  const safeFts = `"${q.replace(/"/g, "\"\"")}"*`;
  const rows = await c.env.DB.prepare(
    `SELECT m.id, m.chat_id, m.sender_id, u.display_name AS sender_name, m.body, m.created_at
     FROM messages_fts fts
     JOIN messages m ON m.id = fts.message_id
     JOIN chat_members cm ON cm.chat_id = m.chat_id AND cm.user_id = ?
     JOIN users u ON u.id = m.sender_id
     WHERE messages_fts MATCH ? AND m.deleted_at IS NULL AND m.created_at > cm.cleared_at
     ORDER BY m.created_at DESC
     LIMIT 30`
  )
    .bind(userId, safeFts)
    .all();

  return c.json({ results: rows.results ?? [] });
});
