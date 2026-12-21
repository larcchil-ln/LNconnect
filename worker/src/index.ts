import { Hono } from "hono";
import { cors } from "hono/cors";
import { authRoutes } from "./routes/auth";
import { userRoutes } from "./routes/user";
import { chatRoutes } from "./routes/chat";
import { mediaRoutes } from "./routes/media";
import { groupRoutes } from "./routes/groups";
import { statusRoutes } from "./routes/status";
import { callRoutes } from "./routes/calls";
import { pushRoutes } from "./routes/push";
import { aiRoutes } from "./routes/ai";
import { backupRoutes } from "./routes/backup";
import { e2eeRoutes } from "./routes/e2ee";
import { verifyJwt } from "./lib/crypto";
import { cleanupExpiredContent, flushDueScheduledMessages } from "./lib/scheduledHelper";
import { UserHub } from "./durable/UserHub";
import { CallRoom } from "./durable/CallRoom";
import type { AppVariables, Env } from "./types";

export { UserHub, CallRoom };

const app = new Hono<{ Bindings: Env; Variables: AppVariables }>();

// Security headers on every HTTP response
app.use("*", async (c, next) => {
  await next();
  if (c.res.status !== 101) {
    c.header("X-Content-Type-Options", "nosniff");
    c.header("X-Frame-Options", "DENY");
    c.header("Referrer-Policy", "no-referrer");
    c.header("Cache-Control", "no-store");
  }
});

// Restricted CORS
app.use(
  "/api/*",
  cors({
    origin: (origin, c) => {
      if (!origin) return "";
      const allowed = (c.env.ALLOWED_ORIGINS ?? "")
        .split(",")
        .map((s: string) => s.trim())
        .filter(Boolean);
      return allowed.includes(origin) ? origin : "";
    },
    allowMethods: ["GET", "PUT", "POST", "PATCH", "DELETE", "OPTIONS"],
    allowHeaders: ["Content-Type", "Authorization", "Range"]
  })
);

app.get("/api/health", (c) => {
  return c.json({
    ok: true,
    service: "lnconnect-api",
    version: "1.6.0"
  });
});

// WebSocket upgrade route -> UserHub Durable Object
app.get("/api/ws", async (c) => {
  if (c.req.header("Upgrade") !== "websocket") {
    return c.json({ error: "upgrade_required", message: "Koneksi WebSocket diperlukan." }, 426);
  }
  const authHeader = c.req.header("Authorization") ?? "";
  const queryToken = c.req.query("token") ?? "";
  const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : queryToken.trim();

  const payload = await verifyJwt(token, c.env.JWT_SECRET);
  if (!payload || payload.typ !== "access") {
    return c.json({ error: "unauthorized", message: "Token WebSocket tidak valid." }, 401);
  }

  const nowSec = Math.floor(Date.now() / 1000);
  const session = await c.env.DB.prepare(
    "SELECT id, revoked, expires_at FROM sessions WHERE id = ? AND user_id = ?"
  )
    .bind(payload.sid, payload.sub)
    .first<{ id: string; revoked: number; expires_at: number }>();

  if (!session || session.revoked !== 0 || session.expires_at <= nowSec) {
    return c.json({ error: "session_revoked", message: "Sesi tidak aktif." }, 401);
  }

  const id = c.env.USER_HUB.idFromName(payload.sub);
  const stub = c.env.USER_HUB.get(id);
  const headers = new Headers(c.req.raw.headers);
  headers.set("X-User-Id", payload.sub);
  headers.set("X-Session-Id", payload.sid);
  return stub.fetch(new Request(c.req.raw.url, { headers }));
});

app.route("/api/auth", authRoutes);
app.route("/api", backupRoutes);
app.route("/api", userRoutes);
app.route("/api", chatRoutes);
app.route("/api", mediaRoutes);
app.route("/api", groupRoutes);
app.route("/api", statusRoutes);
app.route("/api", callRoutes);
app.route("/api", pushRoutes);
app.route("/api", aiRoutes);
app.route("/api", e2eeRoutes);

app.notFound((c) => c.json({ error: "not_found", message: "Endpoint tidak ditemukan." }, 404));

app.onError((err, c) => {
  console.error("Worker error:", err.message);
  return c.json({ error: "internal_error", message: "Terjadi kesalahan server." }, 500);
});

export default {
  fetch: app.fetch,
  async scheduled(_event: ScheduledEvent, env: Env, _ctx: ExecutionContext): Promise<void> {
    await flushDueScheduledMessages(env);
    await cleanupExpiredContent(env);
  }
};
