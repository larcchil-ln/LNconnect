import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import { sendFcmDataToUsers } from "../lib/fcm";
import { parsePrivacyJson } from "../lib/privacy";
import { isE2eeBody, isE2eeRequired, MAX_ENVELOPE_CHARS } from "../lib/e2ee";
import { isUserOnline, pushToUserHub, sanitizeMessageBody } from "../lib/realtime";
import { flushDueScheduledMessages } from "../lib/scheduledHelper";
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
  type: z.enum(["text", "image", "video", "audio", "file"]).default("text"),
  body: z.string().max(MAX_ENVELOPE_CHARS).default(""),
  media_key: z.string().max(300).nullable().optional(),
  media_meta_json: z.string().max(2000).nullable().optional(),
  view_once: z.boolean().optional(),
  reply_to: z.string().max(64).nullable().optional()
});

const editMessageSchema = z.object({
  body: z.string().min(1).max(MAX_ENVELOPE_CHARS)
});

const reactSchema = z.object({
  emoji: z.string().trim().min(1).max(16)
});

const forwardSchema = z.object({
  message_id: z.string().min(1).max(64),
  target_chat_ids: z.array(z.string().min(1).max(64)).min(1).max(10)
});

const disappearingSchema = z.object({
  disappearing_sec: z.number().int().min(0).max(2592000)
});

const scheduledSchema = z.object({
  /** ID dibuat klien karena ikut diikat ke ciphertext (AAD) pesan terenkripsi. */
  id: z.string().regex(/^[A-Za-z0-9-]{16,64}$/).optional(),
  chat_id: z.string().min(1).max(64),
  body: z.string().min(1).max(MAX_ENVELOPE_CHARS),
  send_at: z.number().int()
});

const wallpaperSchema = z.object({
  wallpaper_key: z.string().max(300).nullable()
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
    `SELECT id, username, display_name, bio, avatar_key, last_seen, privacy_json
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
      privacy_json: string;
    }>();

  const enriched = await Promise.all(
    (rows.results ?? []).map(async (u) => {
      const priv = parsePrivacyJson(u.privacy_json);
      const hideLastSeen = priv.last_seen === "nobody";
      return {
        id: u.id,
        username: u.username,
        display_name: u.display_name,
        bio: u.bio,
        avatar_key: u.avatar_key,
        last_seen: hideLastSeen ? 0 : u.last_seen,
        online: hideLastSeen ? false : await isUserOnline(c.env, u.id)
      };
    })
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
    "SELECT id, username, display_name, bio, avatar_key, last_seen, privacy_json FROM users WHERE id = ?"
  )
    .bind(peerId)
    .first<{
      id: string;
      username: string;
      display_name: string;
      bio: string;
      avatar_key: string | null;
      last_seen: number;
      privacy_json: string;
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
    `SELECT c.id, c.wallpaper_key, c.disappearing_sec
     FROM chats c
     JOIN chat_members m1 ON c.id = m1.chat_id AND m1.user_id = ?
     JOIN chat_members m2 ON c.id = m2.chat_id AND m2.user_id = ?
     WHERE c.type = 'dm'
     LIMIT 1`
  )
    .bind(userId, peerId)
    .first<{ id: string; wallpaper_key: string | null; disappearing_sec: number }>();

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
    await c.env.DB.prepare(
      "UPDATE chat_members SET archived = 0 WHERE chat_id = ? AND user_id = ?"
    )
      .bind(chatId, userId)
      .run();
  }

  const peerPriv = parsePrivacyJson(peer.privacy_json);
  const hidePeerPresence = peerPriv.last_seen === "nobody";

  return c.json({
    chat: {
      id: chatId,
      type: "dm",
      title: peer.display_name,
      peer_user_id: peer.id,
      peer_username: peer.username,
      peer_display_name: peer.display_name,
      peer_avatar_key: peer.avatar_key,
      wallpaper_key: existing?.wallpaper_key ?? null,
      disappearing_sec: existing?.disappearing_sec ?? 0,
      member_count: 2,
      my_role: "member",
      peer_online: hidePeerPresence ? false : await isUserOnline(c.env, peer.id),
      peer_last_seen: hidePeerPresence ? 0 : peer.last_seen,
      created_at: nowMs
    }
  });
});

chatRoutes.get("/chats", async (c) => {
  const { userId } = c.get("auth");
  await flushDueScheduledMessages(c.env).catch(() => undefined);
  const nowMs = Date.now();

  const rows = await c.env.DB.prepare(
    `SELECT c.id, c.type, c.title, c.avatar_key, c.wallpaper_key, c.disappearing_sec, c.created_at,
            cm.role AS my_role, cm.muted, cm.archived, cm.pinned, cm.cleared_at, cm.last_read_message_id,
            (SELECT COUNT(*) FROM chat_members cm2 WHERE cm2.chat_id = c.id) AS member_count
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
      wallpaper_key: string | null;
      disappearing_sec: number;
      created_at: number;
      my_role: string;
      muted: number;
      archived: number;
      pinned: number;
      cleared_at: number;
      last_read_message_id: string | null;
      member_count: number;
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
          `SELECT u.id, u.username, u.display_name, u.avatar_key, u.last_seen, u.privacy_json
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
            privacy_json: string;
          }>();
        if (peer) {
          const priv = parsePrivacyJson(peer.privacy_json);
          const hideLastSeen = priv.last_seen === "nobody";
          peerUserId = peer.id;
          peerUsername = peer.username;
          peerDisplayName = peer.display_name;
          peerAvatarKey = peer.avatar_key;
          peerLastSeen = hideLastSeen ? 0 : peer.last_seen;
          peerOnline = hideLastSeen ? false : await isUserOnline(c.env, peer.id);
        }
      }

      const lastMsg = await c.env.DB.prepare(
        `SELECT m.id, m.sender_id, m.type, m.body, m.media_meta_json, m.created_at
         FROM messages m
         WHERE m.chat_id = ? AND m.deleted_at IS NULL AND m.created_at > ?
           AND (m.expires_at IS NULL OR m.expires_at > ?)
         ORDER BY m.created_at DESC
         LIMIT 1`
      )
        .bind(chat.id, chat.cleared_at, nowMs)
        .first<{
          id: string;
          sender_id: string;
          type: string;
          body: string;
          media_meta_json: string | null;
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
           AND m.type != 'call'
           AND m.deleted_at IS NULL
           AND m.created_at > ?
           AND (m.expires_at IS NULL OR m.expires_at > ?)
           AND mr.read_at IS NULL`
      )
        .bind(userId, chat.id, userId, chat.cleared_at, nowMs)
        .first<{ cnt: number }>();

      const pinRow = await c.env.DB.prepare(
        `SELECT p.message_id, m.body, m.type, m.media_meta_json
         FROM pins p
         JOIN messages m ON m.id = p.message_id
         WHERE p.chat_id = ? AND m.deleted_at IS NULL
         LIMIT 1`
      )
        .bind(chat.id)
        .first<{ message_id: string; body: string; type: string; media_meta_json: string | null }>();

      const lastText = lastMsg
        ? formatMediaPreview(lastMsg.type, lastMsg.body, lastMsg.media_meta_json)
        : null;

      return {
        id: chat.id,
        type: chat.type,
        title: peerDisplayName ?? "Chat",
        peer_user_id: peerUserId,
        peer_username: peerUsername,
        peer_display_name: peerDisplayName,
        peer_avatar_key: peerAvatarKey,
        wallpaper_key: chat.wallpaper_key,
        disappearing_sec: chat.disappearing_sec,
        member_count: chat.member_count,
        my_role: chat.my_role,
        pinned_message_id: pinRow?.message_id ?? null,
        pinned_message_body: pinRow ? formatMediaPreview(pinRow.type, pinRow.body, pinRow.media_meta_json) : null,
        peer_online: peerOnline,
        peer_last_seen: peerLastSeen,
        last_message_id: lastMsg?.id ?? null,
        last_message_text: lastText,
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

function formatMediaPreview(type: string, body: string, meta?: string | null): string {
  // Server tidak boleh membocorkan isi (apalagi ciphertext) ke pratinjau/notifikasi.
  // Aplikasi menampilkan teks asli dari pesan yang sudah didekripsi di perangkat.
  if (isE2eeBody(body)) {
    switch (type) {
      case "image":
        return "📷 Foto";
      case "video":
        return "🎥 Video";
      case "audio":
        return "🎵 Audio";
      case "file":
        return "📎 Dokumen";
      default:
        return "🔒 Pesan terenkripsi";
    }
  }
  if (body && body.trim().length > 0) return body;
  switch (type) {
    case "image":
      return /"is_?sticker"\s*:\s*true/i.test(meta ?? "") ? "😊 Stiker" : "📷 Foto";
    case "video":
      return "🎥 Video";
    case "audio":
      return /"waveform"\s*:\s*\[\s*\d/.test(meta ?? "") ? "🎤 Pesan suara" : "🎵 Audio";
    case "file":
      return "📎 Dokumen";
    default:
      return "";
  }
}

async function getMessageReactions(env: Env, messageId: string, viewerUserId: string) {
  const rows = await env.DB.prepare(
    "SELECT emoji, user_id FROM reactions WHERE message_id = ?"
  )
    .bind(messageId)
    .all<{ emoji: string; user_id: string }>();

  const map = new Map<string, { count: number; userIds: string[] }>();
  for (const r of rows.results ?? []) {
    const entry = map.get(r.emoji) ?? { count: 0, userIds: [] };
    entry.count++;
    entry.userIds.push(r.user_id);
    map.set(r.emoji, entry);
  }
  return Array.from(map.entries()).map(([emoji, info]) => ({
    emoji,
    count: info.count,
    by_me: info.userIds.includes(viewerUserId),
    user_ids: info.userIds
  }));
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

chatRoutes.patch("/chats/:id/wallpaper", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");
  const body = await c.req.json().catch(() => null);
  const parsed = wallpaperSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Wallpaper tidak valid." }, 400);
  }
  const member = await c.env.DB.prepare(
    "SELECT 1 FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first();
  if (!member) {
    return c.json({ error: "forbidden", message: "Bukan anggota chat." }, 403);
  }
  await c.env.DB.prepare("UPDATE chats SET wallpaper_key = ? WHERE id = ?")
    .bind(parsed.data.wallpaper_key, chatId)
    .run();
  return c.json({ ok: true, wallpaper_key: parsed.data.wallpaper_key });
});

chatRoutes.patch("/chats/:id/disappearing", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");
  const body = await c.req.json().catch(() => null);
  const parsed = disappearingSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Durasi tidak valid." }, 400);
  }

  const chat = await c.env.DB.prepare(
    `SELECT c.type, cm.role
     FROM chats c
     JOIN chat_members cm ON cm.chat_id = c.id AND cm.user_id = ?
     WHERE c.id = ?`
  )
    .bind(userId, chatId)
    .first<{ type: string; role: string }>();
  if (!chat) {
    return c.json({ error: "forbidden", message: "Bukan anggota chat." }, 403);
  }
  if (chat.type === "group" && chat.role !== "admin") {
    return c.json({ error: "forbidden", message: "Hanya admin grup yang dapat mengubah pesan sementara." }, 403);
  }

  await c.env.DB.prepare("UPDATE chats SET disappearing_sec = ? WHERE id = ?")
    .bind(parsed.data.disappearing_sec, chatId)
    .run();

  const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(chatId)
    .all<{ user_id: string }>();
  await Promise.all(
    (members.results ?? []).map((m) =>
      pushToUserHub(c.env, m.user_id, {
        type: "chat.disappearing",
        chat_id: chatId,
        disappearing_sec: parsed.data.disappearing_sec
      })
    )
  );

  return c.json({ ok: true, disappearing_sec: parsed.data.disappearing_sec });
});

chatRoutes.post("/chats/:id/clear", async (c) => {
  const { userId } = c.get("auth");
  await c.env.DB.prepare("UPDATE chat_members SET cleared_at = ? WHERE chat_id = ? AND user_id = ?")
    .bind(Date.now(), c.req.param("id"), userId)
    .run();
  return c.json({ ok: true });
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

  await flushDueScheduledMessages(c.env, chatId).catch(() => undefined);
  const nowMs = Date.now();

  const query = cursor > 0
    ? `SELECT m.id, m.chat_id, m.sender_id, u.display_name AS sender_name, m.type, m.body,
              m.media_key, m.media_meta_json, m.view_once, m.forwarded,
              m.reply_to, m.edited_at, m.deleted_at, m.expires_at, m.created_at,
              EXISTS(SELECT 1 FROM stars s WHERE s.user_id = ? AND s.message_id = m.id) AS is_starred,
              EXISTS(SELECT 1 FROM pins p WHERE p.chat_id = m.chat_id AND p.message_id = m.id) AS is_pinned
       FROM messages m
       JOIN users u ON u.id = m.sender_id
       WHERE m.chat_id = ? AND m.created_at > ? AND m.created_at < ?
         AND (m.expires_at IS NULL OR m.expires_at > ?)
       ORDER BY m.created_at DESC
       LIMIT ?`
    : `SELECT m.id, m.chat_id, m.sender_id, u.display_name AS sender_name, m.type, m.body,
              m.media_key, m.media_meta_json, m.view_once, m.forwarded,
              m.reply_to, m.edited_at, m.deleted_at, m.expires_at, m.created_at,
              EXISTS(SELECT 1 FROM stars s WHERE s.user_id = ? AND s.message_id = m.id) AS is_starred,
              EXISTS(SELECT 1 FROM pins p WHERE p.chat_id = m.chat_id AND p.message_id = m.id) AS is_pinned
       FROM messages m
       JOIN users u ON u.id = m.sender_id
       WHERE m.chat_id = ? AND m.created_at > ?
         AND (m.expires_at IS NULL OR m.expires_at > ?)
       ORDER BY m.created_at DESC
       LIMIT ?`;

  const stmt = cursor > 0
    ? c.env.DB.prepare(query).bind(userId, chatId, member.cleared_at, cursor, nowMs, limit)
    : c.env.DB.prepare(query).bind(userId, chatId, member.cleared_at, nowMs, limit);

  const rows = await stmt.all<{
    id: string;
    chat_id: string;
    sender_id: string;
    sender_name: string;
    type: string;
    body: string;
    media_key: string | null;
    media_meta_json: string | null;
    view_once: number;
    forwarded: number;
    reply_to: string | null;
    edited_at: number | null;
    deleted_at: number | null;
    expires_at: number | null;
    created_at: number;
    is_starred: number;
    is_pinned: number;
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
      const reactions = await getMessageReactions(c.env, m.id, userId);
      return {
        ...m,
        view_once: m.view_once === 1,
        forwarded: m.forwarded === 1,
        is_starred: m.is_starred === 1,
        is_pinned: m.is_pinned === 1,
        reactions,
        status
      };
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
  const mediaKey = parsed.data.media_key ?? null;
  if (!cleanBody && !mediaKey) {
    return c.json({ error: "validation_error", message: "Pesan atau media tidak boleh kosong." }, 400);
  }
  const encrypted = isE2eeBody(cleanBody);
  if (!encrypted && isE2eeRequired(c.env)) {
    return c.json(
      { error: "e2ee_required", message: "Perbarui aplikasi: pesan harus dienkripsi end-to-end." },
      400
    );
  }
  if (!encrypted && cleanBody.length > 4000) {
    return c.json({ error: "validation_error", message: "Pesan terlalu panjang." }, 400);
  }
  // Pada pesan terenkripsi, metadata media (ukuran, nama berkas, mime, dll.) ada DI DALAM amplop.
  // Server sengaja tidak menyimpan salinan metadata apa pun.
  const mediaMetaJson = encrypted ? null : parsed.data.media_meta_json ?? null;

  const chatInfo = await c.env.DB.prepare(
    `SELECT c.disappearing_sec
     FROM chats c
     JOIN chat_members cm ON cm.chat_id = c.id AND cm.user_id = ?
     WHERE c.id = ?`
  )
    .bind(userId, chatId)
    .first<{ disappearing_sec: number }>();
  if (!chatInfo) {
    return c.json({ error: "forbidden", message: "Bukan anggota chat." }, 403);
  }

  const messageId = parsed.data.client_id ?? crypto.randomUUID();
  const existing = await c.env.DB.prepare(
    "SELECT id, chat_id, sender_id, type, body, media_key, media_meta_json, view_once, forwarded, reply_to, expires_at, created_at FROM messages WHERE id = ?"
  )
    .bind(messageId)
    .first<{
      id: string;
      chat_id: string;
      sender_id: string;
      type: string;
      body: string;
      media_key: string | null;
      media_meta_json: string | null;
      view_once: number;
      forwarded: number;
      reply_to: string | null;
      expires_at: number | null;
      created_at: number;
    }>();

  const sender = await c.env.DB.prepare("SELECT display_name FROM users WHERE id = ?")
    .bind(userId)
    .first<{ display_name: string }>();

  if (existing) {
    return c.json({
      message: {
        ...existing,
        view_once: existing.view_once === 1,
        forwarded: existing.forwarded === 1,
        is_starred: false,
        is_pinned: false,
        reactions: [],
        sender_name: sender?.display_name ?? "Pengguna",
        status: "sent"
      }
    });
  }

  const nowMs = Date.now();
  const expiresAt = chatInfo.disappearing_sec > 0 ? nowMs + chatInfo.disappearing_sec * 1000 : null;
  const members = await c.env.DB.prepare("SELECT user_id, muted FROM chat_members WHERE chat_id = ?")
    .bind(chatId)
    .all<{ user_id: string; muted: number }>();
  const memberList = members.results ?? [];
  const recipients = memberList.filter((m) => m.user_id !== userId);
  const viewOnceInt = parsed.data.view_once ? 1 : 0;

  const stmts: D1PreparedStatement[] = [
    c.env.DB.prepare(
      `INSERT INTO messages (id, chat_id, sender_id, type, body, media_key, media_meta_json, view_once, reply_to, expires_at, created_at)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
    ).bind(
      messageId,
      chatId,
      userId,
      parsed.data.type,
      cleanBody,
      mediaKey,
      mediaMetaJson,
      viewOnceInt,
      parsed.data.reply_to ?? null,
      expiresAt,
      nowMs
    )
  ];
  for (const r of recipients) {
    stmts.push(
      c.env.DB.prepare(
        "INSERT OR IGNORE INTO message_receipts (message_id, user_id) VALUES (?, ?)"
      ).bind(messageId, r.user_id)
    );
  }
  // Pesan baru mengeluarkan chat dari arsip (pengirim & penerima), sama seperti perilaku di aplikasi.
  stmts.push(
    c.env.DB.prepare("UPDATE chat_members SET archived = 0 WHERE chat_id = ?").bind(chatId)
  );
  await c.env.DB.batch(stmts);

  const dto = {
    id: messageId,
    chat_id: chatId,
    sender_id: userId,
    sender_name: sender?.display_name ?? "Pengguna",
    type: parsed.data.type,
    body: cleanBody,
    media_key: mediaKey,
    media_meta_json: mediaMetaJson,
    view_once: parsed.data.view_once ?? false,
    forwarded: false,
    reply_to: parsed.data.reply_to ?? null,
    edited_at: null,
    deleted_at: null,
    expires_at: expiresAt,
    created_at: nowMs,
    status: "sent",
    reactions: [],
    is_starred: false,
    is_pinned: false
  };

  const event = { type: "message.new", message: dto };
  await Promise.all(memberList.map((m) => pushToUserHub(c.env, m.user_id, event)));

  const offlinePushIds: string[] = [];
  for (const r of recipients) {
    if (r.muted === 0) {
      offlinePushIds.push(r.user_id);
    }
  }
  if (offlinePushIds.length > 0) {
    const preview = formatMediaPreview(parsed.data.type, cleanBody, mediaMetaJson);
    await sendFcmDataToUsers(
      c.env,
      offlinePushIds,
      {
        type: "chat_message",
        chat_id: chatId,
        message_id: messageId,
        sender_id: userId,
        sender_name: sender?.display_name ?? "Pengguna",
        msg_type: parsed.data.type,
        body_preview: preview.slice(0, 140),
        created_at: nowMs
      },
      { highPriority: true, collapseKey: `chat_${chatId}` }
    );
  }

  return c.json({ message: dto }, 201);
});

chatRoutes.patch("/messages/:id", async (c) => {
  const { userId } = c.get("auth");
  const msgId = c.req.param("id");
  const body = await c.req.json().catch(() => null);
  const parsed = editMessageSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Isi pesan tidak valid." }, 400);
  }

  const msg = await c.env.DB.prepare(
    "SELECT id, chat_id, sender_id, type, body, created_at, deleted_at FROM messages WHERE id = ?"
  )
    .bind(msgId)
    .first<{
      id: string;
      chat_id: string;
      sender_id: string;
      type: string;
      body: string;
      created_at: number;
      deleted_at: number | null;
    }>();

  if (!msg || msg.deleted_at !== null) {
    return c.json({ error: "not_found", message: "Pesan tidak ditemukan." }, 404);
  }
  if (msg.sender_id !== userId) {
    return c.json({ error: "forbidden", message: "Hanya pengirim yang dapat mengedit pesan." }, 403);
  }
  if (msg.type !== "text") {
    return c.json({ error: "invalid_type", message: "Hanya pesan teks yang bisa diedit." }, 400);
  }
  const nowMs = Date.now();
  if (nowMs - msg.created_at > 15 * 60 * 1000) {
    return c.json({ error: "edit_window_expired", message: "Batas waktu edit 15 menit sudah lewat." }, 400);
  }

  const cleanBody = sanitizeMessageBody(parsed.data.body);
  if (!cleanBody) {
    return c.json({ error: "validation_error", message: "Pesan tidak boleh kosong." }, 400);
  }
  // Pesan terenkripsi tidak boleh "diturunkan" menjadi teks biasa lewat edit.
  if ((isE2eeBody(msg.body) || isE2eeRequired(c.env)) && !isE2eeBody(cleanBody)) {
    return c.json(
      { error: "e2ee_required", message: "Hasil edit harus dienkripsi end-to-end." },
      400
    );
  }
  if (!isE2eeBody(cleanBody) && cleanBody.length > 4000) {
    return c.json({ error: "validation_error", message: "Pesan terlalu panjang." }, 400);
  }

  await c.env.DB.prepare("UPDATE messages SET body = ?, edited_at = ? WHERE id = ?")
    .bind(cleanBody, nowMs, msgId)
    .run();

  const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(msg.chat_id)
    .all<{ user_id: string }>();
  await Promise.all(
    (members.results ?? []).map((m) =>
      pushToUserHub(c.env, m.user_id, {
        type: "message.edited",
        chat_id: msg.chat_id,
        message_id: msgId,
        body: cleanBody,
        edited_at: nowMs
      })
    )
  );

  return c.json({ ok: true, body: cleanBody, edited_at: nowMs });
});

chatRoutes.delete("/messages/:id", async (c) => {
  const { userId } = c.get("auth");
  const msgId = c.req.param("id");
  const scope = (c.req.query("scope") ?? "everyone").toLowerCase();

  const msg = await c.env.DB.prepare(
    `SELECT m.id, m.chat_id, m.sender_id, m.media_key, cm.role
     FROM messages m
     JOIN chat_members cm ON cm.chat_id = m.chat_id AND cm.user_id = ?
     WHERE m.id = ?`
  )
    .bind(userId, msgId)
    .first<{
      id: string;
      chat_id: string;
      sender_id: string;
      media_key: string | null;
      role: string;
    }>();

  if (!msg) {
    return c.json({ error: "not_found" }, 404);
  }

  if (scope === "me") {
    return c.json({ ok: true, scope: "me" });
  }

  if (msg.sender_id !== userId && msg.role !== "admin") {
    return c.json({ error: "forbidden", message: "Tidak memiliki izin menghapus untuk semua orang." }, 403);
  }

  const nowMs = Date.now();
  if (msg.media_key) {
    await c.env.MEDIA_BUCKET.delete(msg.media_key).catch(() => undefined);
  }
  await c.env.DB.prepare(
    "UPDATE messages SET deleted_at = ?, body = '', media_key = NULL WHERE id = ?"
  )
    .bind(nowMs, msgId)
    .run();
  await c.env.DB.prepare("DELETE FROM pins WHERE message_id = ?").bind(msgId).run();

  const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(msg.chat_id)
    .all<{ user_id: string }>();
  await Promise.all(
    (members.results ?? []).map((m) =>
      pushToUserHub(c.env, m.user_id, {
        type: "message.deleted",
        chat_id: msg.chat_id,
        message_id: msgId,
        deleted_at: nowMs
      })
    )
  );

  return c.json({ ok: true, scope: "everyone", deleted_at: nowMs });
});

chatRoutes.post("/messages/:id/react", async (c) => {
  const { userId } = c.get("auth");
  const msgId = c.req.param("id");
  const body = await c.req.json().catch(() => null);
  const parsed = reactSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error" }, 400);
  }

  const msg = await c.env.DB.prepare(
    `SELECT m.id, m.chat_id
     FROM messages m
     JOIN chat_members cm ON cm.chat_id = m.chat_id AND cm.user_id = ?
     WHERE m.id = ? AND m.deleted_at IS NULL`
  )
    .bind(userId, msgId)
    .first<{ id: string; chat_id: string }>();
  if (!msg) {
    return c.json({ error: "not_found" }, 404);
  }

  const existing = await c.env.DB.prepare(
    "SELECT emoji FROM reactions WHERE message_id = ? AND user_id = ?"
  )
    .bind(msgId, userId)
    .first<{ emoji: string }>();

  if (existing && existing.emoji === parsed.data.emoji) {
    await c.env.DB.prepare("DELETE FROM reactions WHERE message_id = ? AND user_id = ?")
      .bind(msgId, userId)
      .run();
  } else {
    await c.env.DB.prepare(
      "INSERT OR REPLACE INTO reactions (message_id, user_id, emoji) VALUES (?, ?, ?)"
    )
      .bind(msgId, userId, parsed.data.emoji)
      .run();
  }

  const reactions = await getMessageReactions(c.env, msgId, userId);
  const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(msg.chat_id)
    .all<{ user_id: string }>();

  await Promise.all(
    (members.results ?? []).map((m) =>
      pushToUserHub(c.env, m.user_id, {
        type: "message.reaction",
        chat_id: msg.chat_id,
        message_id: msgId,
        reactions: reactions.map((r) => ({
          emoji: r.emoji,
          count: r.count,
          user_ids: r.user_ids
        }))
      })
    )
  );

  return c.json({ ok: true, reactions });
});

chatRoutes.post("/messages/:id/pin", async (c) => {
  const { userId } = c.get("auth");
  const msgId = c.req.param("id");
  const msg = await c.env.DB.prepare(
    `SELECT m.id, m.chat_id, m.type, m.body, m.media_meta_json
     FROM messages m
     JOIN chat_members cm ON cm.chat_id = m.chat_id AND cm.user_id = ?
     WHERE m.id = ? AND m.deleted_at IS NULL`
  )
    .bind(userId, msgId)
    .first<{ id: string; chat_id: string; type: string; body: string; media_meta_json: string | null }>();
  if (!msg) {
    return c.json({ error: "not_found" }, 404);
  }

  await c.env.DB.batch([
    c.env.DB.prepare("DELETE FROM pins WHERE chat_id = ?").bind(msg.chat_id),
    c.env.DB.prepare("INSERT INTO pins (chat_id, message_id) VALUES (?, ?)").bind(msg.chat_id, msgId)
  ]);

  const preview = formatMediaPreview(msg.type, msg.body, msg.media_meta_json);
  const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(msg.chat_id)
    .all<{ user_id: string }>();
  await Promise.all(
    (members.results ?? []).map((m) =>
      pushToUserHub(c.env, m.user_id, {
        type: "chat.pin",
        chat_id: msg.chat_id,
        message_id: msgId,
        body: preview
      })
    )
  );
  return c.json({ ok: true });
});

chatRoutes.delete("/messages/:id/pin", async (c) => {
  const { userId } = c.get("auth");
  const msgId = c.req.param("id");
  const msg = await c.env.DB.prepare(
    `SELECT m.chat_id
     FROM messages m
     JOIN chat_members cm ON cm.chat_id = m.chat_id AND cm.user_id = ?
     WHERE m.id = ?`
  )
    .bind(userId, msgId)
    .first<{ chat_id: string }>();
  if (!msg) {
    return c.json({ error: "not_found" }, 404);
  }

  await c.env.DB.prepare("DELETE FROM pins WHERE chat_id = ? AND message_id = ?")
    .bind(msg.chat_id, msgId)
    .run();

  const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(msg.chat_id)
    .all<{ user_id: string }>();
  await Promise.all(
    (members.results ?? []).map((m) =>
      pushToUserHub(c.env, m.user_id, {
        type: "chat.pin",
        chat_id: msg.chat_id,
        message_id: null,
        body: null
      })
    )
  );
  return c.json({ ok: true });
});

chatRoutes.post("/messages/:id/star", async (c) => {
  const { userId } = c.get("auth");
  const msgId = c.req.param("id");
  const msg = await c.env.DB.prepare(
    `SELECT m.id
     FROM messages m
     JOIN chat_members cm ON cm.chat_id = m.chat_id AND cm.user_id = ?
     WHERE m.id = ? AND m.deleted_at IS NULL`
  )
    .bind(userId, msgId)
    .first();
  if (!msg) {
    return c.json({ error: "not_found" }, 404);
  }
  await c.env.DB.prepare("INSERT OR IGNORE INTO stars (user_id, message_id) VALUES (?, ?)")
    .bind(userId, msgId)
    .run();
  return c.json({ ok: true });
});

chatRoutes.delete("/messages/:id/star", async (c) => {
  const { userId } = c.get("auth");
  const msgId = c.req.param("id");
  await c.env.DB.prepare("DELETE FROM stars WHERE user_id = ? AND message_id = ?")
    .bind(userId, msgId)
    .run();
  return c.json({ ok: true });
});

chatRoutes.get("/stars", async (c) => {
  const { userId } = c.get("auth");
  const rows = await c.env.DB.prepare(
    `SELECT m.id, m.chat_id, m.sender_id, u.display_name AS sender_name,
            COALESCE(c.title, peer.display_name, 'Chat') AS chat_title,
            m.type, m.body, m.created_at
     FROM stars s
     JOIN messages m ON m.id = s.message_id
     JOIN users u ON u.id = m.sender_id
     JOIN chats c ON c.id = m.chat_id
     LEFT JOIN chat_members cm_peer ON cm_peer.chat_id = c.id AND c.type = 'dm' AND cm_peer.user_id != ?
     LEFT JOIN users peer ON peer.id = cm_peer.user_id
     WHERE s.user_id = ? AND m.deleted_at IS NULL
     ORDER BY m.created_at DESC
     LIMIT 60`
  )
    .bind(userId, userId)
    .all();
  return c.json({ stars: rows.results ?? [] });
});

chatRoutes.post("/messages/forward", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = forwardSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Tujuan teruskan tidak valid." }, 400);
  }

  const src = await c.env.DB.prepare(
    `SELECT m.id, m.type, m.body, m.media_key, m.media_meta_json, m.view_once
     FROM messages m
     JOIN chat_members cm ON cm.chat_id = m.chat_id AND cm.user_id = ?
     WHERE m.id = ? AND m.deleted_at IS NULL`
  )
    .bind(userId, parsed.data.message_id)
    .first<{
      id: string;
      type: string;
      body: string;
      media_key: string | null;
      media_meta_json: string | null;
      view_once: number;
    }>();

  if (!src) {
    return c.json({ error: "not_found", message: "Pesan sumber tidak ditemukan." }, 404);
  }
  if (src.view_once === 1) {
    return c.json({ error: "forbidden", message: "Media sekali lihat tidak dapat diteruskan." }, 400);
  }
  // Server tidak bisa membaca atau mengenkripsi ulang pesan E2EE untuk chat tujuan.
  // Aplikasi meneruskan pesan dengan mengirimnya sebagai pesan baru (lihat ChatRepository.forwardMessage).
  if (isE2eeBody(src.body)) {
    return c.json(
      {
        error: "e2ee_forward_client_side",
        message: "Pesan terenkripsi diteruskan lewat aplikasi, bukan server."
      },
      409
    );
  }

  const sender = await c.env.DB.prepare("SELECT display_name FROM users WHERE id = ?")
    .bind(userId)
    .first<{ display_name: string }>();

  const nowMs = Date.now();
  let forwardedCount = 0;

  for (const targetChatId of Array.from(new Set(parsed.data.target_chat_ids))) {
    const chatInfo = await c.env.DB.prepare(
      `SELECT c.disappearing_sec
       FROM chats c
       JOIN chat_members cm ON cm.chat_id = c.id AND cm.user_id = ?
       WHERE c.id = ?`
    )
      .bind(userId, targetChatId)
      .first<{ disappearing_sec: number }>();
    if (!chatInfo) continue;

    let copiedMediaKey: string | null = null;
    if (src.media_key) {
      const obj = await c.env.MEDIA_BUCKET.get(src.media_key);
      if (obj) {
        const ext = src.media_key.split(".").pop() ?? "bin";
        copiedMediaKey = `chats/${targetChatId}/${crypto.randomUUID()}.${ext}`;
        await c.env.MEDIA_BUCKET.put(copiedMediaKey, obj.body, {
          httpMetadata: obj.httpMetadata,
          customMetadata: {
            ...(obj.customMetadata ?? {}),
            ownerId: userId,
            chatId: targetChatId
          }
        });
      }
    }

    const msgId = crypto.randomUUID();
    const expiresAt = chatInfo.disappearing_sec > 0 ? nowMs + chatInfo.disappearing_sec * 1000 : null;
    const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
      .bind(targetChatId)
      .all<{ user_id: string }>();
    const recipients = (members.results ?? []).map((m) => m.user_id).filter((id) => id !== userId);

    const stmts: D1PreparedStatement[] = [
      c.env.DB.prepare(
        `INSERT INTO messages (id, chat_id, sender_id, type, body, media_key, media_meta_json, forwarded, expires_at, created_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?, ?)`
      ).bind(
        msgId,
        targetChatId,
        userId,
        src.type,
        src.body,
        copiedMediaKey,
        src.media_meta_json,
        expiresAt,
        nowMs
      )
    ];
    for (const rid of recipients) {
      stmts.push(
        c.env.DB.prepare("INSERT OR IGNORE INTO message_receipts (message_id, user_id) VALUES (?, ?)").bind(
          msgId,
          rid
        )
      );
    }
    await c.env.DB.batch(stmts);
    forwardedCount++;

    const dto = {
      id: msgId,
      chat_id: targetChatId,
      sender_id: userId,
      sender_name: sender?.display_name ?? "Pengguna",
      type: src.type,
      body: src.body,
      media_key: copiedMediaKey,
      media_meta_json: src.media_meta_json,
      view_once: false,
      forwarded: true,
      reply_to: null,
      edited_at: null,
      deleted_at: null,
      expires_at: expiresAt,
      created_at: nowMs,
      status: "sent",
      reactions: [],
      is_starred: false,
      is_pinned: false
    };
    await Promise.all(
      (members.results ?? []).map((m) => pushToUserHub(c.env, m.user_id, { type: "message.new", message: dto }))
    );
  }

  return c.json({ ok: true, count: forwardedCount });
});

chatRoutes.post("/messages/scheduled", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = scheduledSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Jadwal pesan tidak valid." }, 400);
  }

  const nowMs = Date.now();
  if (parsed.data.send_at <= nowMs + 5_000 || parsed.data.send_at > nowMs + 30 * 86400 * 1000) {
    return c.json(
      { error: "invalid_time", message: "Waktu kirim harus antara 1 menit hingga 30 hari ke depan." },
      400
    );
  }

  const member = await c.env.DB.prepare(
    "SELECT 1 FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(parsed.data.chat_id, userId)
    .first();
  if (!member) {
    return c.json({ error: "forbidden" }, 403);
  }

  const cleanBody = sanitizeMessageBody(parsed.data.body);
  if (!cleanBody) {
    return c.json({ error: "validation_error", message: "Pesan tidak boleh kosong." }, 400);
  }
  if (!isE2eeBody(cleanBody)) {
    if (isE2eeRequired(c.env)) {
      return c.json(
        { error: "e2ee_required", message: "Perbarui aplikasi: pesan harus dienkripsi end-to-end." },
        400
      );
    }
    if (cleanBody.length > 4000) {
      return c.json({ error: "validation_error", message: "Pesan terlalu panjang." }, 400);
    }
  }

  const id = parsed.data.id ?? crypto.randomUUID();
  const idTaken = await c.env.DB.prepare("SELECT 1 FROM scheduled_messages WHERE id = ?").bind(id).first();
  if (idTaken) {
    return c.json({ error: "conflict", message: "ID jadwal sudah dipakai." }, 409);
  }
  await c.env.DB.prepare(
    "INSERT INTO scheduled_messages (id, chat_id, sender_id, body, send_at, sent) VALUES (?, ?, ?, ?, ?, 0)"
  )
    .bind(id, parsed.data.chat_id, userId, cleanBody, parsed.data.send_at)
    .run();

  return c.json(
    {
      scheduled: {
        id,
        chat_id: parsed.data.chat_id,
        body: cleanBody,
        send_at: parsed.data.send_at
      }
    },
    201
  );
});

chatRoutes.get("/chats/:id/scheduled", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");
  await flushDueScheduledMessages(c.env, chatId).catch(() => undefined);

  const rows = await c.env.DB.prepare(
    `SELECT id, chat_id, body, send_at
     FROM scheduled_messages
     WHERE chat_id = ? AND sender_id = ? AND sent = 0
     ORDER BY send_at ASC`
  )
    .bind(chatId, userId)
    .all();
  return c.json({ scheduled: rows.results ?? [] });
});

chatRoutes.delete("/messages/scheduled/:id", async (c) => {
  const { userId } = c.get("auth");
  const id = c.req.param("id");
  await c.env.DB.prepare(
    "DELETE FROM scheduled_messages WHERE id = ? AND sender_id = ? AND sent = 0"
  )
    .bind(id, userId)
    .run();
  return c.json({ ok: true });
});

chatRoutes.post("/messages/:id/view-once", async (c) => {
  const { userId } = c.get("auth");
  const msgId = c.req.param("id");
  const msg = await c.env.DB.prepare(
    `SELECT m.id, m.chat_id, m.sender_id, m.media_key, m.view_once
     FROM messages m
     JOIN chat_members cm ON cm.chat_id = m.chat_id AND cm.user_id = ?
     WHERE m.id = ?`
  )
    .bind(userId, msgId)
    .first<{
      id: string;
      chat_id: string;
      sender_id: string;
      media_key: string | null;
      view_once: number;
    }>();

  if (!msg) {
    return c.json({ error: "not_found" }, 404);
  }
  if (msg.view_once !== 1 || msg.sender_id === userId) {
    return c.json({ ok: true });
  }

  if (msg.media_key) {
    await c.env.MEDIA_BUCKET.delete(msg.media_key).catch(() => undefined);
  }
  await c.env.DB.prepare("UPDATE messages SET media_key = NULL, body = '' WHERE id = ?")
    .bind(msgId)
    .run();

  const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(msg.chat_id)
    .all<{ user_id: string }>();
  await Promise.all(
    (members.results ?? []).map((m) =>
      pushToUserHub(c.env, m.user_id, {
        type: "message.view_once_opened",
        chat_id: msg.chat_id,
        message_id: msgId
      })
    )
  );
  return c.json({ ok: true });
});

chatRoutes.post("/messages/delivered", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = receiptDeliveredSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error" }, 400);
  }

  const nowMs = Date.now();
  // Per chat: pesan terbaru yang baru saja diterima. Semua pesan lebih lama dari lawan bicara
  // otomatis ikut "delivered" (kalau pesan baru sudah sampai, yang lama pasti sudah sampai).
  const newestPerChat = new Map<string, number>();

  for (const msgId of parsed.data.message_ids) {
    const msg = await c.env.DB.prepare(
      `SELECT m.id, m.chat_id, m.sender_id, m.created_at
       FROM messages m
       JOIN chat_members cm ON cm.chat_id = m.chat_id AND cm.user_id = ?
       WHERE m.id = ? AND m.sender_id != ?`
    )
      .bind(userId, msgId, userId)
      .first<{ id: string; chat_id: string; sender_id: string; created_at: number }>();
    if (!msg) continue;
    newestPerChat.set(msg.chat_id, Math.max(newestPerChat.get(msg.chat_id) ?? 0, msg.created_at));
  }

  for (const [chatId, upTo] of newestPerChat) {
    // Pastikan baris receipt ada (mis. log panggilan atau pesan lama tanpa baris receipt).
    await c.env.DB.prepare(
      `INSERT OR IGNORE INTO message_receipts (message_id, user_id)
       SELECT m.id, ? FROM messages m
       WHERE m.chat_id = ? AND m.sender_id != ? AND m.created_at <= ?`
    )
      .bind(userId, chatId, userId, upTo)
      .run();

    const pending = await c.env.DB.prepare(
      `SELECT m.id, m.sender_id
       FROM messages m
       JOIN message_receipts mr ON mr.message_id = m.id AND mr.user_id = ?
       WHERE m.chat_id = ? AND m.sender_id != ? AND m.created_at <= ? AND mr.delivered_at IS NULL`
    )
      .bind(userId, chatId, userId, upTo)
      .all<{ id: string; sender_id: string }>();

    const rows = pending.results ?? [];
    if (rows.length === 0) continue;

    await c.env.DB.batch(
      rows.map((row) =>
        c.env.DB.prepare(
          `UPDATE message_receipts
           SET delivered_at = COALESCE(delivered_at, ?)
           WHERE message_id = ? AND user_id = ?`
        ).bind(nowMs, row.id, userId)
      )
    );

    const bySender = new Map<string, string[]>();
    for (const row of rows) {
      const list = bySender.get(row.sender_id) ?? [];
      list.push(row.id);
      bySender.set(row.sender_id, list);
    }
    await Promise.all(
      Array.from(bySender.entries()).map(([senderId, ids]) =>
        pushToUserHub(c.env, senderId, {
          type: "receipt",
          chat_id: chatId,
          message_ids: ids,
          status: "delivered",
          by_user_id: userId,
          at: nowMs
        })
      )
    );
  }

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
  // Pesan tanpa baris receipt (mis. log panggilan) sebelumnya tidak pernah ikut ditandai terbaca.
  await c.env.DB.prepare(
    `INSERT OR IGNORE INTO message_receipts (message_id, user_id)
     SELECT m.id, ? FROM messages m
     WHERE m.chat_id = ? AND m.sender_id != ?`
  )
    .bind(userId, chatId, userId)
    .run();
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

  const readerRow = await c.env.DB.prepare("SELECT privacy_json FROM users WHERE id = ?")
    .bind(userId)
    .first<{ privacy_json: string }>();
  const readerPrivacy = parsePrivacyJson(readerRow?.privacy_json);

  if (stmts.length > 0) {
    await c.env.DB.batch(stmts);
  }

  if (readerPrivacy.read_receipts) {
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
  }

  return c.json({ ok: true, count: (unreadRows.results ?? []).length });
});

chatRoutes.get("/search", async (c) => {
  const { userId } = c.get("auth");
  const q = (c.req.query("q") ?? "").trim();
  if (q.length < 2) {
    return c.json({ results: [] });
  }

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
