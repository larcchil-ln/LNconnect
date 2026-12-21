import { DurableObject } from "cloudflare:workers";
import { sendFcmDataToUsers } from "../lib/fcm";
import { pushToUserHub } from "../lib/realtime";
import type { Env } from "../types";

interface CallSessionState {
  callId: string;
  callerId: string;
  calleeId: string;
  chatId: string | null;
  kind: "voice" | "video";
  state: "ringing" | "active" | "ended";
  startedAt: number;
  answeredAt: number | null;
  lastOffer: Record<string, unknown> | null;
  pendingIce: Record<string, unknown>[];
  calleeIce?: Record<string, unknown>[];
  answer?: Record<string, unknown> | null;
  ringing?: boolean;
}

export class CallRoom extends DurableObject<Env> {
  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);

    if (url.pathname === "/init" && request.method === "POST") {
      const body = (await request.json()) as {
        call_id: string;
        caller_id: string;
        callee_id: string;
        chat_id: string | null;
        kind: "voice" | "video";
        started_at: number;
      };
      const session: CallSessionState = {
        callId: body.call_id,
        callerId: body.caller_id,
        calleeId: body.callee_id,
        chatId: body.chat_id,
        kind: body.kind,
        state: "ringing",
        startedAt: body.started_at,
        answeredAt: null,
        lastOffer: null,
        pendingIce: []
      };
      await this.ctx.storage.put("session", session);
      await this.ctx.storage.setAlarm(Date.now() + 45_000);
      return Response.json({ ok: true });
    }

    if (url.pathname === "/accept" && request.method === "POST") {
      const session = await this.ctx.storage.get<CallSessionState>("session");
      if (!session || session.state !== "ringing") {
        return Response.json({ ok: false, reason: "invalid_state" }, { status: 409 });
      }
      session.state = "active";
      session.answeredAt = Date.now();
      await this.ctx.storage.put("session", session);
      await this.ctx.storage.deleteAlarm();
      return Response.json({
        ok: true,
        last_offer: session.lastOffer,
        pending_ice: session.pendingIce
      });
    }

    if (url.pathname === "/signal" && request.method === "POST") {
      // Baca body DULU: menunggu body di antara get & put membuat sinyal yang datang
      // bersamaan saling menimpa (offer bisa hilang).
      const payload = (await request.json()) as Record<string, unknown>;
      const session = await this.ctx.storage.get<CallSessionState>("session");
      if (!session || session.state === "ended") {
        return Response.json({ ok: false, reason: "call_ended" }, { status: 410 });
      }
      const sigType = typeof payload.signal_type === "string" ? payload.signal_type : "";
      if (sigType === "offer") {
        session.lastOffer = payload;
        session.answer = null;
      } else if (sigType === "answer") {
        session.answer = payload;
      } else if (sigType === "ringing") {
        session.ringing = true;
      } else if (sigType === "ice") {
        const list = payload.from_user_id === session.callerId
          ? session.pendingIce
          : (session.calleeIce ??= []);
        list.push(payload);
        if (list.length > 60) list.shift();
      }
      await this.ctx.storage.put("session", session);
      return Response.json({ ok: true });
    }

    if (url.pathname === "/sync") {
      const session = await this.ctx.storage.get<CallSessionState>("session");
      const isCaller = url.searchParams.get("user") === session?.callerId;
      return Response.json({
        ringing: session?.ringing ?? false,
        offer: isCaller ? null : session?.lastOffer ?? null,
        answer: isCaller ? session?.answer ?? null : null,
        ice: (isCaller ? session?.calleeIce : session?.pendingIce) ?? []
      });
    }

    if (url.pathname === "/end" && request.method === "POST") {
      const session = await this.ctx.storage.get<CallSessionState>("session");
      if (session) {
        session.state = "ended";
        await this.ctx.storage.put("session", session);
      }
      await this.ctx.storage.deleteAlarm();
      return Response.json({ ok: true });
    }

    return Response.json({ ok: true });
  }

  async alarm(): Promise<void> {
    const session = await this.ctx.storage.get<CallSessionState>("session");
    if (!session || session.state !== "ringing") return;

    const endedAt = Date.now();
    session.state = "ended";
    await this.ctx.storage.put("session", session);

    await this.env.DB.prepare(
      "UPDATE calls SET state = 'missed', ended_at = ?, end_reason = 'missed' WHERE id = ? AND state = 'ringing'"
    )
      .bind(endedAt, session.callId)
      .run();

    const event = {
      type: "call.ended",
      call_id: session.callId,
      reason: "missed",
      ended_at: endedAt
    };

    await Promise.all([
      pushToUserHub(this.env, session.callerId, event),
      pushToUserHub(this.env, session.calleeId, event),
      sendFcmDataToUsers(
        this.env,
        [session.calleeId],
        {
          type: "call_cancelled",
          call_id: session.callId,
          reason: "missed"
        },
        { highPriority: true, collapseKey: `call_${session.callId}` }
      )
    ]);
  }
}
