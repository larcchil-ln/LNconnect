import { createMiddleware } from "hono/factory";
import { verifyJwt } from "./crypto";
import type { AppVariables, Env } from "../types";

export const requireAuth = createMiddleware<{
  Bindings: Env;
  Variables: AppVariables;
}>(async (c, next) => {
  const authHeader = c.req.header("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) {
    return c.json({ error: "unauthorized", message: "Sesi tidak ditemukan." }, 401);
  }

  const token = authHeader.slice(7).trim();
  const payload = await verifyJwt(token, c.env.JWT_SECRET);
  if (!payload || payload.typ !== "access") {
    return c.json({ error: "invalid_token", message: "Token tidak valid atau kedaluwarsa." }, 401);
  }

  const session = await c.env.DB.prepare(
    "SELECT id, revoked, expires_at FROM sessions WHERE id = ? AND user_id = ?"
  )
    .bind(payload.sid, payload.sub)
    .first<{ id: string; revoked: number; expires_at: number }>();

  const nowSec = Math.floor(Date.now() / 1000);
  if (!session || session.revoked !== 0 || session.expires_at <= nowSec) {
    return c.json({ error: "session_revoked", message: "Sesi telah dicabut atau berakhir." }, 401);
  }

  c.set("auth", { userId: payload.sub, sessionId: payload.sid });
  await next();
});
