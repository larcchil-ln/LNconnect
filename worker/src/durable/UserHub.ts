import { DurableObject } from "cloudflare:workers";
import { pushToUserHub } from "../lib/realtime";
import type { Env } from "../types";

interface HubAttachment {
  userId: string;
  sessionId: string;
}

export class UserHub extends DurableObject<Env> {
  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);

    if (url.pathname === "/status") {
      return Response.json({ online: this.ctx.getWebSockets().length > 0 });
    }

    if (url.pathname === "/push" && request.method === "POST") {
      const payload = await request.text();
      const sockets = this.ctx.getWebSockets();
      for (const ws of sockets) {
        try {
          ws.send(payload);
        } catch {
          // Closed socket will be cleaned up on close/error
        }
      }
      return Response.json({ delivered: sockets.length });
    }

    if (request.headers.get("Upgrade") !== "websocket") {
      return new Response("Expected WebSocket", { status: 426 });
    }

    const userId = request.headers.get("X-User-Id") ?? "";
    const sessionId = request.headers.get("X-Session-Id") ?? "";
    if (!userId) {
      return new Response("Unauthorized", { status: 401 });
    }

    await this.ctx.storage.put("userId", userId);

    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    this.ctx.acceptWebSocket(server, [userId, sessionId]);
    server.serializeAttachment({ userId, sessionId } satisfies HubAttachment);

    const nowSec = Math.floor(Date.now() / 1000);
    await this.env.DB.prepare("UPDATE users SET last_seen = ? WHERE id = ?")
      .bind(nowSec, userId)
      .run();

    await this.broadcastPresence(userId, true, nowSec);

    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
    if (typeof message !== "string") return;
    if (message === "ping") {
      ws.send(JSON.stringify({ type: "pong", ts: Date.now() }));
      return;
    }

    let parsed: Record<string, unknown>;
    try {
      parsed = JSON.parse(message) as Record<string, unknown>;
    } catch {
      return;
    }

    const attachment = ws.deserializeAttachment() as HubAttachment | null;
    const userId = attachment?.userId ?? (await this.ctx.storage.get<string>("userId")) ?? "";
    if (!userId) return;

    const type = parsed.type;
    if (type === "ping") {
      ws.send(JSON.stringify({ type: "pong", ts: Date.now() }));
      return;
    }

    if (type === "typing" && typeof parsed.chat_id === "string") {
      const chatId = parsed.chat_id;
      const activity = typeof parsed.activity === "string" ? parsed.activity : "typing";
      const member = await this.env.DB.prepare(
        "SELECT 1 FROM chat_members WHERE chat_id = ? AND user_id = ?"
      )
        .bind(chatId, userId)
        .first();
      if (!member) return;

      const peers = await this.env.DB.prepare(
        "SELECT user_id FROM chat_members WHERE chat_id = ? AND user_id != ?"
      )
        .bind(chatId, userId)
        .all<{ user_id: string }>();

      const event = {
        type: "typing",
        chat_id: chatId,
        user_id: userId,
        activity
      };
      await Promise.all((peers.results ?? []).map((p) => pushToUserHub(this.env, p.user_id, event)));
    }
  }

  async webSocketClose(ws: WebSocket): Promise<void> {
    const attachment = ws.deserializeAttachment() as HubAttachment | null;
    const userId = attachment?.userId ?? (await this.ctx.storage.get<string>("userId")) ?? "";
    try {
      ws.close();
    } catch {
      // ignore
    }
    if (userId && this.ctx.getWebSockets().length === 0) {
      const nowSec = Math.floor(Date.now() / 1000);
      await this.env.DB.prepare("UPDATE users SET last_seen = ? WHERE id = ?")
        .bind(nowSec, userId)
        .run();
      await this.broadcastPresence(userId, false, nowSec);
    }
  }

  async webSocketError(ws: WebSocket): Promise<void> {
    await this.webSocketClose(ws);
  }

  private async broadcastPresence(userId: string, online: boolean, lastSeen: number): Promise<void> {
    const peerRows = await this.env.DB.prepare(
      `SELECT DISTINCT cm2.user_id
       FROM chat_members cm1
       JOIN chat_members cm2 ON cm1.chat_id = cm2.chat_id
       WHERE cm1.user_id = ? AND cm2.user_id != ?`
    )
      .bind(userId, userId)
      .all<{ user_id: string }>();

    const event = {
      type: "presence",
      user_id: userId,
      online,
      last_seen: lastSeen
    };
    await Promise.all(
      (peerRows.results ?? []).map((row) => pushToUserHub(this.env, row.user_id, event))
    );
  }
}
