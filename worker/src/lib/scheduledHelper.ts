import type { Env } from "../types";
import { sendFcmDataToUsers } from "./fcm";
import { isE2eeBody } from "./e2ee";
import { isUserOnline, pushToUserHub } from "./realtime";

export async function flushDueScheduledMessages(env: Env, chatId?: string): Promise<number> {
  const nowMs = Date.now();
  const stmt = chatId
    ? env.DB.prepare(
        `SELECT sm.id, sm.chat_id, sm.sender_id, sm.body, sm.media_key, sm.send_at,
                u.display_name AS sender_name, c.disappearing_sec
         FROM scheduled_messages sm
         JOIN users u ON u.id = sm.sender_id
         JOIN chats c ON c.id = sm.chat_id
         WHERE sm.sent = 0 AND sm.send_at <= ? AND sm.chat_id = ?
         ORDER BY sm.send_at ASC
         LIMIT 25`
      ).bind(nowMs, chatId)
    : env.DB.prepare(
        `SELECT sm.id, sm.chat_id, sm.sender_id, sm.body, sm.media_key, sm.send_at,
                u.display_name AS sender_name, c.disappearing_sec
         FROM scheduled_messages sm
         JOIN users u ON u.id = sm.sender_id
         JOIN chats c ON c.id = sm.chat_id
         WHERE sm.sent = 0 AND sm.send_at <= ?
         ORDER BY sm.send_at ASC
         LIMIT 50`
      ).bind(nowMs);

  const dueRows = await stmt.all<{
    id: string;
    chat_id: string;
    sender_id: string;
    body: string;
    media_key: string | null;
    send_at: number;
    sender_name: string;
    disappearing_sec: number;
  }>();

  let sentCount = 0;
  for (const row of dueRows.results ?? []) {
    const members = await env.DB.prepare("SELECT user_id, muted FROM chat_members WHERE chat_id = ?")
      .bind(row.chat_id)
      .all<{ user_id: string; muted: number }>();
    const memberList = members.results ?? [];
    const memberIds = memberList.map((m) => m.user_id);
    if (!memberIds.includes(row.sender_id)) {
      await env.DB.prepare("UPDATE scheduled_messages SET sent = 1 WHERE id = ?").bind(row.id).run();
      continue;
    }

    // Pesan terenkripsi memakai ID jadwal sebagai ID pesan karena ID itu sudah terikat ke ciphertext (AAD).
    const encrypted = isE2eeBody(row.body);
    const msgId = encrypted ? row.id : crypto.randomUUID();
    const createdAt = Math.max(row.send_at, Date.now());
    const expiresAt = row.disappearing_sec > 0 ? createdAt + row.disappearing_sec * 1000 : null;
    const recipients = memberList.filter((m) => m.user_id !== row.sender_id);

    const batch: D1PreparedStatement[] = [
      env.DB.prepare(
        `INSERT INTO messages (id, chat_id, sender_id, type, body, media_key, expires_at, created_at)
         VALUES (?, ?, ?, 'text', ?, ?, ?, ?)`
      ).bind(msgId, row.chat_id, row.sender_id, row.body, row.media_key, expiresAt, createdAt),
      env.DB.prepare("UPDATE scheduled_messages SET sent = 1 WHERE id = ?").bind(row.id)
    ];
    for (const r of recipients) {
      batch.push(
        env.DB.prepare("INSERT OR IGNORE INTO message_receipts (message_id, user_id) VALUES (?, ?)").bind(
          msgId,
          r.user_id
        )
      );
    }
    await env.DB.batch(batch);
    sentCount++;

    const dto = {
      id: msgId,
      chat_id: row.chat_id,
      sender_id: row.sender_id,
      sender_name: row.sender_name,
      type: "text",
      body: row.body,
      media_key: row.media_key,
      media_meta_json: null,
      view_once: false,
      forwarded: false,
      reply_to: null,
      edited_at: null,
      deleted_at: null,
      expires_at: expiresAt,
      created_at: createdAt,
      status: "sent",
      reactions: [],
      is_starred: false,
      is_pinned: false
    };

    await Promise.all(
      memberIds.map((uid) => pushToUserHub(env, uid, { type: "message.new", message: dto }))
    );

    const offlinePushIds: string[] = [];
    for (const r of recipients) {
      if (r.muted === 0 && !(await isUserOnline(env, r.user_id))) {
        offlinePushIds.push(r.user_id);
      }
    }
    if (offlinePushIds.length > 0) {
      await sendFcmDataToUsers(
        env,
        offlinePushIds,
        {
          type: "chat_message",
          chat_id: row.chat_id,
          message_id: msgId,
          sender_id: row.sender_id,
          sender_name: row.sender_name,
          msg_type: "text",
          body_preview: encrypted ? "🔒 Pesan terenkripsi" : row.body.slice(0, 140),
          created_at: createdAt
        },
        { highPriority: true, collapseKey: `chat_${row.chat_id}` }
      );
    }
  }
  return sentCount;
}

export async function cleanupExpiredContent(env: Env): Promise<void> {
  const nowSec = Math.floor(Date.now() / 1000);
  const nowMs = Date.now();

  await env.DB.prepare("DELETE FROM sessions WHERE expires_at < ? OR (revoked = 1 AND created_at < ?)")
    .bind(nowSec, nowSec - 7 * 86400)
    .run();

  // Kunci perangkat milik sesi yang sudah dicabut/kedaluwarsa tidak boleh lagi menerima pesan baru.
  await env.DB.prepare(
    "DELETE FROM e2ee_devices WHERE session_id NOT IN (SELECT id FROM sessions WHERE revoked = 0 AND expires_at > ?)"
  )
    .bind(nowSec)
    .run();

  const expiredMsgs = await env.DB.prepare(
    "SELECT id, media_key FROM messages WHERE expires_at IS NOT NULL AND expires_at <= ? LIMIT 100"
  )
    .bind(nowMs)
    .all<{ id: string; media_key: string | null }>();
  for (const m of expiredMsgs.results ?? []) {
    if (m.media_key) {
      await env.MEDIA_BUCKET.delete(m.media_key).catch(() => undefined);
    }
    await env.DB.prepare("DELETE FROM messages WHERE id = ?").bind(m.id).run();
  }

  const expiredStatuses = await env.DB.prepare(
    "SELECT id, media_key FROM statuses WHERE expires_at <= ? LIMIT 100"
  )
    .bind(nowMs)
    .all<{ id: string; media_key: string | null }>();
  for (const s of expiredStatuses.results ?? []) {
    if (s.media_key) {
      await env.MEDIA_BUCKET.delete(s.media_key).catch(() => undefined);
    }
    await env.DB.prepare("DELETE FROM statuses WHERE id = ?").bind(s.id).run();
  }
}
