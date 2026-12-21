import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import { sendFcmDataToUsers } from "../lib/fcm";
import { syncCallLog } from "../lib/callLog";
import { pushToUserHub } from "../lib/realtime";
import type { AppVariables, Env } from "../types";

const startCallSchema = z.object({
  callee_id: z.string().min(1).max(64),
  chat_id: z.string().min(1).max(64).nullable().optional(),
  kind: z.enum(["voice", "video"])
});

const signalSchema = z.object({
  signal_type: z.enum([
    "offer",
    "answer",
    "ice",
    "renegotiate",
    "ringing",
    "mute_state",
    "video_state"
  ]),
  sdp: z.string().max(40000).nullable().optional(),
  candidate: z.string().max(4000).nullable().optional(),
  sdp_mid: z.string().max(64).nullable().optional(),
  sdp_mline_index: z.number().int().nullable().optional(),
  audio_muted: z.boolean().nullable().optional(),
  video_enabled: z.boolean().nullable().optional()
});

interface IceServerConfig {
  urls: string | string[];
  username?: string;
  credential?: string;
}

const FALLBACK_ICE_SERVERS: IceServerConfig[] = [
  { urls: ["stun:stun.cloudflare.com:3478", "stun:stun.l.google.com:19302"] }
];

async function generateIceServers(env: Env): Promise<{ iceServers: IceServerConfig[]; hasTurn: boolean }> {
  const keyId = env.TURN_KEY_ID?.trim();
  const apiToken = env.TURN_API_TOKEN?.trim();
  if (!keyId || !apiToken) {
    return { iceServers: FALLBACK_ICE_SERVERS, hasTurn: false };
  }

  try {
    const res = await fetch(
      `https://rtc.live.cloudflare.com/v1/turn/keys/${encodeURIComponent(keyId)}/credentials/generate-ice-servers`,
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${apiToken}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({ ttl: 86400 })
      }
    );
    if (!res.ok) {
      return { iceServers: FALLBACK_ICE_SERVERS, hasTurn: false };
    }
    const data = (await res.json()) as { iceServers?: IceServerConfig[] };
    if (Array.isArray(data.iceServers) && data.iceServers.length > 0) {
      return { iceServers: data.iceServers, hasTurn: true };
    }
  } catch (err) {
    console.error("TURN generation failed:", err);
  }
  return { iceServers: FALLBACK_ICE_SERVERS, hasTurn: false };
}

export const callRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

callRoutes.use("*", requireAuth);

callRoutes.get("/calls/ice-servers", async (c) => {
  const result = await generateIceServers(c.env);
  return c.json({
    ice_servers: result.iceServers,
    has_turn: result.hasTurn
  });
});

callRoutes.get("/calls", async (c) => {
  const { userId } = c.get("auth");
  const rows = await c.env.DB.prepare(
    `SELECT c.id, c.caller_id, c.callee_id, c.chat_id, c.kind, c.state,
            c.started_at, c.answered_at, c.ended_at, c.end_reason,
            u.id AS peer_id, u.username AS peer_username,
            u.display_name AS peer_display_name, u.avatar_key AS peer_avatar_key
     FROM calls c
     JOIN users u ON u.id = CASE WHEN c.caller_id = ? THEN c.callee_id ELSE c.caller_id END
     WHERE (c.caller_id = ? OR c.callee_id = ?)
     ORDER BY c.started_at DESC
     LIMIT 80`
  )
    .bind(userId, userId, userId)
    .all<{
      id: string;
      caller_id: string;
      callee_id: string | null;
      chat_id: string | null;
      kind: string;
      state: string;
      started_at: number;
      answered_at: number | null;
      ended_at: number | null;
      end_reason: string | null;
      peer_id: string;
      peer_username: string;
      peer_display_name: string;
      peer_avatar_key: string | null;
    }>();

  return c.json({
    calls: (rows.results ?? []).map((r) => ({
      ...r,
      is_incoming: r.callee_id === userId
    }))
  });
});

callRoutes.post("/calls/start", async (c) => {
  const { userId } = c.get("auth");
  const raw = await c.req.json().catch(() => null);
  const parsed = startCallSchema.safeParse(raw);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Data panggilan tidak valid." }, 400);
  }

  const { callee_id, chat_id, kind } = parsed.data;
  if (callee_id === userId) {
    return c.json({ error: "invalid_callee", message: "Tidak dapat menelepon diri sendiri." }, 400);
  }

  const blocked = await c.env.DB.prepare(
    "SELECT 1 FROM blocks WHERE (user_id = ? AND blocked_id = ?) OR (user_id = ? AND blocked_id = ?)"
  )
    .bind(userId, callee_id, callee_id, userId)
    .first();
  if (blocked) {
    return c.json({ error: "blocked", message: "Panggilan tidak diizinkan." }, 403);
  }

  const [caller, callee] = await Promise.all([
    c.env.DB.prepare(
      "SELECT id, username, display_name, avatar_key FROM users WHERE id = ?"
    )
      .bind(userId)
      .first<{ id: string; username: string; display_name: string; avatar_key: string | null }>(),
    c.env.DB.prepare(
      "SELECT id, username, display_name, avatar_key, privacy_json FROM users WHERE id = ?"
    )
      .bind(callee_id)
      .first<{
        id: string;
        username: string;
        display_name: string;
        avatar_key: string | null;
        privacy_json: string;
      }>()
  ]);

  if (!caller || !callee) {
    return c.json({ error: "not_found", message: "Pengguna tujuan tidak ditemukan." }, 404);
  }

  try {
    const privacy = JSON.parse(callee.privacy_json) as { calls?: string };
    if (privacy.calls === "nobody") {
      return c.json({ error: "privacy_restricted", message: "Pengguna ini menonaktifkan panggilan masuk." }, 403);
    }
  } catch {
    // Ignore malformed privacy JSON
  }

  const callId = crypto.randomUUID();
  const startedAt = Date.now();

  await c.env.DB.prepare(
    `INSERT INTO calls (id, caller_id, callee_id, chat_id, kind, state, started_at)
     VALUES (?, ?, ?, ?, ?, 'ringing', ?)`
  )
    .bind(callId, userId, callee_id, chat_id ?? null, kind, startedAt)
    .run();

  await syncCallLog(c.env, callId);

  const roomStub = c.env.CALL_ROOM.get(c.env.CALL_ROOM.idFromName(callId));
  await roomStub.fetch("https://call-room.internal/init", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      call_id: callId,
      caller_id: userId,
      callee_id,
      chat_id: chat_id ?? null,
      kind,
      started_at: startedAt
    })
  });

  const { iceServers } = await generateIceServers(c.env);

  const incomingPayload = {
    id: callId,
    caller_id: userId,
    callee_id,
    chat_id: chat_id ?? null,
    kind,
    state: "ringing",
    started_at: startedAt,
    answered_at: null,
    ended_at: null,
    end_reason: null,
    peer_id: caller.id,
    peer_username: caller.username,
    peer_display_name: caller.display_name,
    peer_avatar_key: caller.avatar_key,
    is_incoming: true
  };

  await Promise.all([
    pushToUserHub(c.env, callee_id, {
      type: "call.incoming",
      call: incomingPayload
    }),
    sendFcmDataToUsers(
      c.env,
      [callee_id],
      {
        type: "call_incoming",
        call_id: callId,
        caller_id: caller.id,
        caller_name: caller.display_name,
        caller_username: caller.username,
        caller_avatar_key: caller.avatar_key ?? "",
        chat_id: chat_id ?? "",
        kind,
        started_at: startedAt
      },
      { highPriority: true, collapseKey: `call_${callId}` }
    )
  ]);

  return c.json(
    {
      call: {
        id: callId,
        caller_id: userId,
        callee_id,
        chat_id: chat_id ?? null,
        kind,
        state: "ringing",
        started_at: startedAt,
        answered_at: null,
        ended_at: null,
        end_reason: null,
        peer_id: callee.id,
        peer_username: callee.username,
        peer_display_name: callee.display_name,
        peer_avatar_key: callee.avatar_key,
        is_incoming: false
      },
      ice_servers: iceServers
    },
    201
  );
});

callRoutes.post("/calls/:id/accept", async (c) => {
  const { userId } = c.get("auth");
  const callId = c.req.param("id");

  const call = await c.env.DB.prepare(
    "SELECT id, caller_id, callee_id, state FROM calls WHERE id = ?"
  )
    .bind(callId)
    .first<{ id: string; caller_id: string; callee_id: string | null; state: string }>();

  if (!call || call.callee_id !== userId) {
    return c.json({ error: "not_found", message: "Panggilan tidak ditemukan." }, 404);
  }
  if (call.state !== "ringing") {
    return c.json({ error: "call_not_ringing", message: "Panggilan sudah berakhir." }, 409);
  }

  const answeredAt = Date.now();
  await c.env.DB.prepare(
    "UPDATE calls SET state = 'active', answered_at = ? WHERE id = ?"
  )
    .bind(answeredAt, callId)
    .run();

  await syncCallLog(c.env, callId);

  const roomStub = c.env.CALL_ROOM.get(c.env.CALL_ROOM.idFromName(callId));
  const roomRes = await roomStub.fetch("https://call-room.internal/accept", { method: "POST" });
  const buffered = (await roomRes.json().catch(() => ({}))) as {
    last_offer?: Record<string, unknown> | null;
    pending_ice?: Record<string, unknown>[];
  };

  await pushToUserHub(c.env, call.caller_id, {
    type: "call.accepted",
    call_id: callId,
    answered_at: answeredAt
  });

  const { iceServers } = await generateIceServers(c.env);

  return c.json({
    ok: true,
    answered_at: answeredAt,
    ice_servers: iceServers,
    last_offer: buffered.last_offer ?? null,
    pending_ice: buffered.pending_ice ?? []
  });
});

callRoutes.post("/calls/:id/reject", async (c) => {
  const { userId } = c.get("auth");
  const callId = c.req.param("id");

  const call = await c.env.DB.prepare(
    "SELECT id, caller_id, callee_id, state FROM calls WHERE id = ?"
  )
    .bind(callId)
    .first<{ id: string; caller_id: string; callee_id: string | null; state: string }>();

  if (!call || (call.caller_id !== userId && call.callee_id !== userId)) {
    return c.json({ error: "not_found", message: "Panggilan tidak ditemukan." }, 404);
  }

  const endedAt = Date.now();
  await c.env.DB.prepare(
    "UPDATE calls SET state = 'rejected', ended_at = ?, end_reason = 'rejected' WHERE id = ? AND ended_at IS NULL"
  )
    .bind(endedAt, callId)
    .run();

  await syncCallLog(c.env, callId);

  const roomStub = c.env.CALL_ROOM.get(c.env.CALL_ROOM.idFromName(callId));
  await roomStub.fetch("https://call-room.internal/end", { method: "POST" });

  const peerId = call.caller_id === userId ? call.callee_id : call.caller_id;
  if (peerId) {
    await Promise.all([
      pushToUserHub(c.env, peerId, {
        type: "call.ended",
        call_id: callId,
        reason: "rejected",
        ended_at: endedAt
      }),
      sendFcmDataToUsers(
        c.env,
        [peerId],
        { type: "call_cancelled", call_id: callId, reason: "rejected" },
        { highPriority: true, collapseKey: `call_${callId}` }
      )
    ]);
  }

  return c.json({ ok: true });
});

callRoutes.post("/calls/:id/end", async (c) => {
  const { userId } = c.get("auth");
  const callId = c.req.param("id");

  const call = await c.env.DB.prepare(
    "SELECT id, caller_id, callee_id, state FROM calls WHERE id = ?"
  )
    .bind(callId)
    .first<{ id: string; caller_id: string; callee_id: string | null; state: string }>();

  if (!call || (call.caller_id !== userId && call.callee_id !== userId)) {
    return c.json({ error: "not_found", message: "Panggilan tidak ditemukan." }, 404);
  }

  const endedAt = Date.now();
  const nextState = call.state === "ringing" ? "missed" : "ended";
  const reason = call.state === "ringing" && call.caller_id === userId ? "cancelled" : nextState;

  await c.env.DB.prepare(
    "UPDATE calls SET state = ?, ended_at = ?, end_reason = ? WHERE id = ? AND ended_at IS NULL"
  )
    .bind(nextState, endedAt, reason, callId)
    .run();

  await syncCallLog(c.env, callId);

  const roomStub = c.env.CALL_ROOM.get(c.env.CALL_ROOM.idFromName(callId));
  await roomStub.fetch("https://call-room.internal/end", { method: "POST" });

  const peerId = call.caller_id === userId ? call.callee_id : call.caller_id;
  if (peerId) {
    await Promise.all([
      pushToUserHub(c.env, peerId, {
        type: "call.ended",
        call_id: callId,
        reason,
        ended_at: endedAt
      }),
      sendFcmDataToUsers(
        c.env,
        [peerId],
        { type: "call_cancelled", call_id: callId, reason },
        { highPriority: true, collapseKey: `call_${callId}` }
      )
    ]);
  }

  return c.json({ ok: true });
});

// Cadangan bila WebSocket putus: HP mengambil ulang sinyal yang terlewat.
callRoutes.get("/calls/:id/sync", async (c) => {
  const { userId } = c.get("auth");
  const callId = c.req.param("id");
  const call = await c.env.DB.prepare(
    "SELECT caller_id, callee_id, state FROM calls WHERE id = ?"
  )
    .bind(callId)
    .first<{ caller_id: string; callee_id: string | null; state: string }>();

  if (!call || (call.caller_id !== userId && call.callee_id !== userId)) {
    return c.json({ error: "not_found", message: "Panggilan tidak ditemukan." }, 404);
  }

  const roomStub = c.env.CALL_ROOM.get(c.env.CALL_ROOM.idFromName(callId));
  const res = await roomStub.fetch(
    `https://call-room.internal/sync?user=${encodeURIComponent(userId)}`
  );
  const data = (await res.json()) as Record<string, unknown>;
  return c.json({ ...data, state: call.state });
});

callRoutes.post("/calls/:id/signal", async (c) => {
  const { userId } = c.get("auth");
  const callId = c.req.param("id");
  const raw = await c.req.json().catch(() => null);
  const parsed = signalSchema.safeParse(raw);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Sinyal WebRTC tidak valid." }, 400);
  }

  const call = await c.env.DB.prepare(
    "SELECT id, caller_id, callee_id, state FROM calls WHERE id = ?"
  )
    .bind(callId)
    .first<{ id: string; caller_id: string; callee_id: string | null; state: string }>();

  if (!call || (call.caller_id !== userId && call.callee_id !== userId)) {
    return c.json({ error: "not_found", message: "Panggilan tidak ditemukan." }, 404);
  }
  if (call.state === "ended" || call.state === "rejected" || call.state === "missed") {
    return c.json({ error: "call_ended", message: "Panggilan sudah berakhir." }, 410);
  }

  const signalEvent = {
    type: "call.signal",
    call_id: callId,
    from_user_id: userId,
    ...parsed.data
  };

  const roomStub = c.env.CALL_ROOM.get(c.env.CALL_ROOM.idFromName(callId));
  await roomStub.fetch("https://call-room.internal/signal", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(signalEvent)
  });

  const peerId = call.caller_id === userId ? call.callee_id : call.caller_id;
  if (peerId) {
    await pushToUserHub(c.env, peerId, signalEvent);
  }

  return c.json({ ok: true });
});
