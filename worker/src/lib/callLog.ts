import { pushToUserHub } from "./realtime";
import type { Env } from "../types";

/** Menulis/memperbarui log panggilan sebagai pesan di chat pribadi, lalu kirim realtime. */
export async function syncCallLog(env: Env, callId: string): Promise<void> {
  try {
    const call = await env.DB.prepare(
      "SELECT caller_id, callee_id, kind, state, started_at, answered_at, ended_at FROM calls WHERE id = ?"
    )
      .bind(callId)
      .first<{
        caller_id: string; callee_id: string | null; kind: string; state: string;
        started_at: number; answered_at: number | null; ended_at: number | null;
      }>();
    if (!call?.callee_id) return;

    const chat = await env.DB.prepare(
      `SELECT c.id FROM chats c
       JOIN chat_members a ON a.chat_id = c.id AND a.user_id = ?
       JOIN chat_members b ON b.chat_id = c.id AND b.user_id = ?
       WHERE c.type = 'dm' LIMIT 1`
    )
      .bind(call.caller_id, call.callee_id)
      .first<{ id: string }>();
    if (!chat) return;

    const id = `call_${callId}`;
    const body = call.kind === "video" ? "📹 Telepon video" : "📞 Telepon suara";
    const meta = JSON.stringify({
      call_kind: call.kind,
      call_state: call.state,
      duration_ms: call.answered_at && call.ended_at ? call.ended_at - call.answered_at : 0
    });

    await env.DB.prepare(
      `INSERT INTO messages (id, chat_id, sender_id, type, body, media_meta_json, created_at)
       VALUES (?, ?, ?, 'call', ?, ?, ?)
       ON CONFLICT(id) DO UPDATE SET media_meta_json = excluded.media_meta_json`
    )
      .bind(id, chat.id, call.caller_id, body, meta, call.started_at)
      .run();

    const sender = await env.DB.prepare("SELECT display_name FROM users WHERE id = ?")
      .bind(call.caller_id)
      .first<{ display_name: string }>();
    const message = {
      id, chat_id: chat.id, sender_id: call.caller_id,
      sender_name: sender?.display_name ?? "Pengguna",
      type: "call", body, media_key: null, media_meta_json: meta,
      view_once: false, forwarded: false, reply_to: null, edited_at: null,
      deleted_at: null, expires_at: null, created_at: call.started_at,
      status: "sent", reactions: [], is_starred: false, is_pinned: false
    };
    await Promise.all(
      [call.caller_id, call.callee_id].map((u) => pushToUserHub(env, u, { type: "message.new", message }))
    );
  } catch (err) {
    // Log chat tidak boleh menggagalkan panggilan
    console.error("syncCallLog", err);
  }
}
