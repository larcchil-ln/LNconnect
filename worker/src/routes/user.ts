import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import type { AppVariables, Env } from "../types";

const patchMeSchema = z.object({
  display_name: z.string().trim().min(2).max(40).optional(),
  bio: z.string().trim().max(160).optional(),
  avatar_key: z.string().trim().max(200).nullable().optional()
});

export const userRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

userRoutes.use("*", requireAuth);

userRoutes.get("/me", async (c) => {
  const { userId } = c.get("auth");
  const user = await c.env.DB.prepare(
    "SELECT id, username, display_name, bio, avatar_key, created_at, last_seen FROM users WHERE id = ?"
  )
    .bind(userId)
    .first();

  if (!user) {
    return c.json({ error: "not_found", message: "Pengguna tidak ditemukan." }, 404);
  }
  return c.json(user);
});

userRoutes.patch("/me", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = patchMeSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Input profil tidak valid." }, 400);
  }

  const current = await c.env.DB.prepare(
    "SELECT display_name, bio, avatar_key FROM users WHERE id = ?"
  )
    .bind(userId)
    .first<{ display_name: string; bio: string; avatar_key: string | null }>();

  if (!current) {
    return c.json({ error: "not_found", message: "Pengguna tidak ditemukan." }, 404);
  }

  const nextDisplay = parsed.data.display_name ?? current.display_name;
  const nextBio = parsed.data.bio ?? current.bio;
  const nextAvatar = parsed.data.avatar_key !== undefined ? parsed.data.avatar_key : current.avatar_key;

  await c.env.DB.prepare("UPDATE users SET display_name = ?, bio = ?, avatar_key = ? WHERE id = ?")
    .bind(nextDisplay, nextBio, nextAvatar, userId)
    .run();

  const updated = await c.env.DB.prepare(
    "SELECT id, username, display_name, bio, avatar_key, created_at, last_seen FROM users WHERE id = ?"
  )
    .bind(userId)
    .first();

  return c.json(updated);
});

userRoutes.get("/sessions", async (c) => {
  const { userId, sessionId } = c.get("auth");
  const rows = await c.env.DB.prepare(
    "SELECT id, device, created_at, expires_at FROM sessions WHERE user_id = ? AND revoked = 0 ORDER BY created_at DESC"
  )
    .bind(userId)
    .all<{ id: string; device: string; created_at: number; expires_at: number }>();

  return c.json({
    sessions: (rows.results ?? []).map((s) => ({
      ...s,
      is_current: s.id === sessionId
    }))
  });
});

userRoutes.delete("/sessions/:id", async (c) => {
  const { userId } = c.get("auth");
  const targetId = c.req.param("id");
  await c.env.DB.prepare("UPDATE sessions SET revoked = 1 WHERE id = ? AND user_id = ?")
    .bind(targetId, userId)
    .run();
  return c.json({ ok: true });
});
