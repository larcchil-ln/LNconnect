import { Hono } from "hono";
import { z } from "zod";
import {
  generateRecoveryPhrase,
  hashPassword,
  sha256Base64Url,
  signJwt,
  verifyJwt,
  verifyPassword
} from "../lib/crypto";
import { checkRateLimit } from "../lib/rateLimit";
import { requireAuth } from "../lib/authMiddleware";
import type { AppVariables, Env } from "../types";

const ACCESS_TTL_SEC = 15 * 60;
const REFRESH_TTL_SEC = 30 * 24 * 60 * 60;

const usernameSchema = z
  .string()
  .trim()
  .toLowerCase()
  .regex(/^[a-z0-9._]{3,24}$/, "Username harus 3-24 karakter (huruf kecil, angka, . atau _)");

const registerSchema = z.object({
  username: usernameSchema,
  display_name: z.string().trim().min(2, "Nama tampilan minimal 2 karakter").max(40),
  password: z.string().min(8, "Kata sandi minimal 8 karakter").max(128),
  device: z.string().trim().min(1).max(80).default("Android")
});

const loginSchema = z.object({
  username: usernameSchema,
  password: z.string().min(1).max(128),
  device: z.string().trim().min(1).max(80).default("Android")
});

const refreshSchema = z.object({
  refresh_token: z.string().min(10)
});

const recoverSchema = z.object({
  username: usernameSchema,
  recovery_phrase: z.string().trim().min(20).max(300),
  new_password: z.string().min(8, "Kata sandi baru minimal 8 karakter").max(128),
  device: z.string().trim().min(1).max(80).default("Android")
});

const changePasswordSchema = z.object({
  current_password: z.string().min(1).max(128),
  new_password: z.string().min(8).max(128)
});

function getClientIp(req: Request): string {
  return req.headers.get("CF-Connecting-IP") ?? req.headers.get("X-Forwarded-For") ?? "unknown";
}

async function createSessionTokens(
  env: Env,
  userId: string,
  device: string
): Promise<{ access_token: string; refresh_token: string; session_id: string; expires_in: number }> {
  const sessionId = crypto.randomUUID();
  const nowSec = Math.floor(Date.now() / 1000);
  const expiresAt = nowSec + REFRESH_TTL_SEC;

  const accessToken = await signJwt({ sub: userId, sid: sessionId, typ: "access" }, ACCESS_TTL_SEC, env.JWT_SECRET);
  const refreshToken = await signJwt({ sub: userId, sid: sessionId, typ: "refresh" }, REFRESH_TTL_SEC, env.JWT_SECRET);
  const refreshHash = await sha256Base64Url(refreshToken);

  await env.DB.prepare(
    "INSERT INTO sessions (id, user_id, device, refresh_hash, created_at, expires_at, revoked) VALUES (?, ?, ?, ?, ?, ?, 0)"
  )
    .bind(sessionId, userId, device, refreshHash, nowSec, expiresAt)
    .run();

  return {
    access_token: accessToken,
    refresh_token: refreshToken,
    session_id: sessionId,
    expires_in: ACCESS_TTL_SEC
  };
}

export const authRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

authRoutes.get("/name-available", async (c) => {
  const raw = (c.req.query("username") ?? "").trim().toLowerCase();
  const parsed = usernameSchema.safeParse(raw);
  if (!parsed.success) {
    return c.json({
      username: raw,
      available: false,
      reason: "Gunakan 3–24 huruf kecil, angka, titik, atau _"
    });
  }

  const existing = await c.env.DB.prepare("SELECT id FROM users WHERE username = ?")
    .bind(parsed.data)
    .first<{ id: string }>();

  return c.json({
    username: parsed.data,
    available: !existing,
    reason: existing ? "Username sudah dipakai" : null
  });
});

authRoutes.post("/register", async (c) => {
  const ip = getClientIp(c.req.raw);
  const rl = await checkRateLimit(c.env.RATE_LIMIT_KV, `rl:reg:${ip}`, 8, 60);
  if (!rl.allowed) {
    c.header("Retry-After", String(rl.retryAfterSec));
    return c.json(
      {
        error: "rate_limited",
        retry_after: rl.retryAfterSec,
        message: `Terlalu banyak percobaan, coba ${rl.retryAfterSec} dtk lagi`
      },
      429
    );
  }

  const body = await c.req.json().catch(() => null);
  const parsed = registerSchema.safeParse(body);
  if (!parsed.success) {
    return c.json(
      { error: "validation_error", message: parsed.error.issues[0]?.message ?? "Input tidak valid" },
      400
    );
  }

  const { username, display_name, password, device } = parsed.data;
  const existing = await c.env.DB.prepare("SELECT id FROM users WHERE username = ?")
    .bind(username)
    .first<{ id: string }>();
  if (existing) {
    return c.json({ error: "username_taken", message: "Username sudah terdaftar." }, 409);
  }

  const userId = crypto.randomUUID();
  const nowSec = Math.floor(Date.now() / 1000);
  const { hash: passHash, salt: passSalt } = await hashPassword(password);
  const phrase = generateRecoveryPhrase();
  const recoveryHash = await sha256Base64Url(`${username}:${phrase.join(" ")}`);

  await c.env.DB.prepare(
    `INSERT INTO users (id, username, display_name, bio, avatar_key, pass_hash, pass_salt, recovery_hash, created_at, last_seen)
     VALUES (?, ?, ?, '', NULL, ?, ?, ?, ?, ?)`
  )
    .bind(userId, username, display_name, passHash, passSalt, recoveryHash, nowSec, nowSec)
    .run();

  const tokens = await createSessionTokens(c.env, userId, device);
  return c.json(
    {
      user: {
        id: userId,
        username,
        display_name,
        bio: "",
        avatar_key: null,
        created_at: nowSec,
        last_seen: nowSec
      },
      tokens,
      recovery_phrase: phrase
    },
    201
  );
});

authRoutes.post("/login", async (c) => {
  const ip = getClientIp(c.req.raw);
  const body = await c.req.json().catch(() => null);
  const parsed = loginSchema.safeParse(body);
  if (!parsed.success) {
    return c.json(
      { error: "validation_error", message: "Username atau kata sandi tidak valid." },
      400
    );
  }

  const { username, password, device } = parsed.data;
  const rl = await checkRateLimit(c.env.RATE_LIMIT_KV, `rl:login:${ip}:${username}`, 6, 30);
  if (!rl.allowed) {
    c.header("Retry-After", String(rl.retryAfterSec));
    return c.json(
      {
        error: "rate_limited",
        retry_after: rl.retryAfterSec,
        message: `Terlalu banyak percobaan, coba ${rl.retryAfterSec} dtk lagi`
      },
      429
    );
  }

  const user = await c.env.DB.prepare(
    `SELECT id, username, display_name, bio, avatar_key, pass_hash, pass_salt, created_at, last_seen
     FROM users WHERE username = ?`
  )
    .bind(username)
    .first<{
      id: string;
      username: string;
      display_name: string;
      bio: string;
      avatar_key: string | null;
      pass_hash: string;
      pass_salt: string;
      created_at: number;
      last_seen: number;
    }>();

  if (!user || !(await verifyPassword(password, user.pass_hash, user.pass_salt))) {
    return c.json({ error: "invalid_credentials", message: "Username atau kata sandi salah." }, 401);
  }

  const nowSec = Math.floor(Date.now() / 1000);
  await c.env.DB.prepare("UPDATE users SET last_seen = ? WHERE id = ?").bind(nowSec, user.id).run();

  const tokens = await createSessionTokens(c.env, user.id, device);
  return c.json({
    user: {
      id: user.id,
      username: user.username,
      display_name: user.display_name,
      bio: user.bio,
      avatar_key: user.avatar_key,
      created_at: user.created_at,
      last_seen: nowSec
    },
    tokens
  });
});

authRoutes.post("/refresh", async (c) => {
  const body = await c.req.json().catch(() => null);
  const parsed = refreshSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "invalid_request", message: "Refresh token diperlukan." }, 400);
  }

  const payload = await verifyJwt(parsed.data.refresh_token, c.env.JWT_SECRET);
  if (!payload || payload.typ !== "refresh") {
    return c.json({ error: "invalid_token", message: "Refresh token tidak valid." }, 401);
  }

  const tokenHash = await sha256Base64Url(parsed.data.refresh_token);
  const session = await c.env.DB.prepare(
    "SELECT id, user_id, refresh_hash, revoked, expires_at FROM sessions WHERE id = ? AND user_id = ?"
  )
    .bind(payload.sid, payload.sub)
    .first<{ id: string; user_id: string; refresh_hash: string; revoked: number; expires_at: number }>();

  const nowSec = Math.floor(Date.now() / 1000);
  if (!session || session.revoked !== 0 || session.expires_at <= nowSec || session.refresh_hash !== tokenHash) {
    return c.json({ error: "session_invalid", message: "Sesi tidak lagi berlaku." }, 401);
  }

  const user = await c.env.DB.prepare(
    "SELECT id, username, display_name, bio, avatar_key, created_at, last_seen FROM users WHERE id = ?"
  )
    .bind(session.user_id)
    .first();
  if (!user) {
    return c.json({ error: "user_not_found", message: "Akun tidak ditemukan." }, 401);
  }

  const newAccess = await signJwt({ sub: session.user_id, sid: session.id, typ: "access" }, ACCESS_TTL_SEC, c.env.JWT_SECRET);
  const newRefresh = await signJwt({ sub: session.user_id, sid: session.id, typ: "refresh" }, REFRESH_TTL_SEC, c.env.JWT_SECRET);
  const newRefreshHash = await sha256Base64Url(newRefresh);

  await c.env.DB.prepare("UPDATE sessions SET refresh_hash = ?, expires_at = ? WHERE id = ?")
    .bind(newRefreshHash, nowSec + REFRESH_TTL_SEC, session.id)
    .run();

  return c.json({
    user,
    tokens: {
      access_token: newAccess,
      refresh_token: newRefresh,
      session_id: session.id,
      expires_in: ACCESS_TTL_SEC
    }
  });
});

authRoutes.post("/logout", async (c) => {
  const body = await c.req.json().catch(() => null) as { refresh_token?: string } | null;
  const authHeader = c.req.header("Authorization") ?? "";
  let sessionId: string | null = null;

  if (authHeader.startsWith("Bearer ")) {
    const p = await verifyJwt(authHeader.slice(7).trim(), c.env.JWT_SECRET);
    if (p) sessionId = p.sid;
  }
  if (!sessionId && body?.refresh_token) {
    const p = await verifyJwt(body.refresh_token, c.env.JWT_SECRET);
    if (p) sessionId = p.sid;
  }
  if (sessionId) {
    await c.env.DB.prepare("UPDATE sessions SET revoked = 1 WHERE id = ?").bind(sessionId).run();
  }
  return c.json({ ok: true });
});

authRoutes.post("/recover", async (c) => {
  const ip = getClientIp(c.req.raw);
  const rl = await checkRateLimit(c.env.RATE_LIMIT_KV, `rl:recover:${ip}`, 5, 60);
  if (!rl.allowed) {
    c.header("Retry-After", String(rl.retryAfterSec));
    return c.json(
      {
        error: "rate_limited",
        retry_after: rl.retryAfterSec,
        message: `Terlalu banyak percobaan, coba ${rl.retryAfterSec} dtk lagi`
      },
      429
    );
  }

  const body = await c.req.json().catch(() => null);
  const parsed = recoverSchema.safeParse(body);
  if (!parsed.success) {
    return c.json(
      { error: "validation_error", message: parsed.error.issues[0]?.message ?? "Data pemulihan tidak valid." },
      400
    );
  }

  const { username, recovery_phrase, new_password, device } = parsed.data;
  const normalizedPhrase = recovery_phrase.trim().toLowerCase().replace(/\s+/g, " ");
  const candidateHash = await sha256Base64Url(`${username}:${normalizedPhrase}`);

  const user = await c.env.DB.prepare(
    "SELECT id, username, display_name, bio, avatar_key, recovery_hash, created_at, last_seen FROM users WHERE username = ?"
  )
    .bind(username)
    .first<{
      id: string;
      username: string;
      display_name: string;
      bio: string;
      avatar_key: string | null;
      recovery_hash: string;
      created_at: number;
      last_seen: number;
    }>();

  if (!user || user.recovery_hash !== candidateHash) {
    return c.json({ error: "invalid_recovery", message: "Username atau kode pemulihan 12 kata tidak cocok." }, 401);
  }

  const { hash: passHash, salt: passSalt } = await hashPassword(new_password);
  const nowSec = Math.floor(Date.now() / 1000);

  await c.env.DB.prepare("UPDATE users SET pass_hash = ?, pass_salt = ?, last_seen = ? WHERE id = ?")
    .bind(passHash, passSalt, nowSec, user.id)
    .run();
  await c.env.DB.prepare("UPDATE sessions SET revoked = 1 WHERE user_id = ?").bind(user.id).run();

  const tokens = await createSessionTokens(c.env, user.id, device);
  return c.json({
    user: {
      id: user.id,
      username: user.username,
      display_name: user.display_name,
      bio: user.bio,
      avatar_key: user.avatar_key,
      created_at: user.created_at,
      last_seen: nowSec
    },
    tokens
  });
});

authRoutes.post("/change-password", requireAuth, async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = changePasswordSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Kata sandi baru minimal 8 karakter." }, 400);
  }

  const user = await c.env.DB.prepare("SELECT pass_hash, pass_salt FROM users WHERE id = ?")
    .bind(userId)
    .first<{ pass_hash: string; pass_salt: string }>();

  if (!user || !(await verifyPassword(parsed.data.current_password, user.pass_hash, user.pass_salt))) {
    return c.json({ error: "invalid_credentials", message: "Kata sandi saat ini salah." }, 401);
  }

  const { hash, salt } = await hashPassword(parsed.data.new_password);
  await c.env.DB.prepare("UPDATE users SET pass_hash = ?, pass_salt = ? WHERE id = ?")
    .bind(hash, salt, userId)
    .run();

  return c.json({ ok: true });
});
