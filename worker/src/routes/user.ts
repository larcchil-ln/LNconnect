import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import { verifyPassword } from "../lib/crypto";
import { parsePrivacyJson } from "../lib/privacy";
import { pushToUserHub } from "../lib/realtime";
import type { AppVariables, Env } from "../types";

const patchMeSchema = z.object({
  display_name: z.string().trim().min(2).max(40).nullish(),
  bio: z.string().trim().max(160).nullish(),
  avatar_key: z.string().trim().max(200).nullable().optional()
});

const patchPrivacySchema = z.object({
  last_seen: z.enum(["everyone", "nobody"]).optional(),
  read_receipts: z.boolean().optional(),
  calls: z.enum(["everyone", "nobody"]).optional()
});

const blockUserSchema = z.object({
  user_id: z.string().min(1).max(64)
});

const deleteAccountSchema = z.object({
  password: z.string().min(1).max(128)
});

export const userRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

userRoutes.use("*", requireAuth);

userRoutes.get("/me", async (c) => {
  const { userId } = c.get("auth");
  const user = await c.env.DB.prepare(
    "SELECT id, username, display_name, bio, avatar_key, created_at, last_seen, privacy_json FROM users WHERE id = ?"
  )
    .bind(userId)
    .first<{
      id: string;
      username: string;
      display_name: string;
      bio: string;
      avatar_key: string | null;
      created_at: number;
      last_seen: number;
      privacy_json: string;
    }>();

  if (!user) {
    return c.json({ error: "not_found", message: "Pengguna tidak ditemukan." }, 404);
  }
  return c.json({
    id: user.id,
    username: user.username,
    display_name: user.display_name,
    bio: user.bio,
    avatar_key: user.avatar_key,
    created_at: user.created_at,
    last_seen: user.last_seen,
    privacy: parsePrivacyJson(user.privacy_json)
  });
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

  if (parsed.data.avatar_key !== undefined && current.avatar_key && current.avatar_key !== nextAvatar) {
    await c.env.MEDIA_BUCKET.delete(current.avatar_key).catch(() => undefined);
  }

  await c.env.DB.prepare("UPDATE users SET display_name = ?, bio = ?, avatar_key = ? WHERE id = ?")
    .bind(nextDisplay, nextBio, nextAvatar, userId)
    .run();

  const updated = await c.env.DB.prepare(
    "SELECT id, username, display_name, bio, avatar_key, created_at, last_seen, privacy_json FROM users WHERE id = ?"
  )
    .bind(userId)
    .first<{
      id: string;
      username: string;
      display_name: string;
      bio: string;
      avatar_key: string | null;
      created_at: number;
      last_seen: number;
      privacy_json: string;
    }>();

  if (!updated) {
    return c.json({ error: "not_found" }, 404);
  }

  return c.json({
    id: updated.id,
    username: updated.username,
    display_name: updated.display_name,
    bio: updated.bio,
    avatar_key: updated.avatar_key,
    created_at: updated.created_at,
    last_seen: updated.last_seen,
    privacy: parsePrivacyJson(updated.privacy_json)
  });
});

userRoutes.get("/privacy", async (c) => {
  const { userId } = c.get("auth");
  const row = await c.env.DB.prepare("SELECT privacy_json FROM users WHERE id = ?")
    .bind(userId)
    .first<{ privacy_json: string }>();
  if (!row) {
    return c.json({ error: "not_found" }, 404);
  }
  return c.json(parsePrivacyJson(row.privacy_json));
});

userRoutes.patch("/privacy", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = patchPrivacySchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Pengaturan privasi tidak valid." }, 400);
  }

  const row = await c.env.DB.prepare("SELECT privacy_json FROM users WHERE id = ?")
    .bind(userId)
    .first<{ privacy_json: string }>();
  if (!row) {
    return c.json({ error: "not_found" }, 404);
  }

  const current = parsePrivacyJson(row.privacy_json);
  const next = {
    last_seen: parsed.data.last_seen ?? current.last_seen,
    read_receipts: parsed.data.read_receipts ?? current.read_receipts,
    calls: parsed.data.calls ?? current.calls
  };

  await c.env.DB.prepare("UPDATE users SET privacy_json = ? WHERE id = ?")
    .bind(JSON.stringify(next), userId)
    .run();

  if (next.last_seen === "nobody") {
    const peers = await c.env.DB.prepare(
      `SELECT DISTINCT cm2.user_id
       FROM chat_members cm1
       JOIN chat_members cm2 ON cm1.chat_id = cm2.chat_id
       WHERE cm1.user_id = ? AND cm2.user_id != ?`
    )
      .bind(userId, userId)
      .all<{ user_id: string }>();
    await Promise.all(
      (peers.results ?? []).map((p) =>
        pushToUserHub(c.env, p.user_id, {
          type: "presence",
          user_id: userId,
          online: false,
          last_seen: 0
        })
      )
    );
  }

  return c.json(next);
});

userRoutes.get("/blocks", async (c) => {
  const { userId } = c.get("auth");
  const rows = await c.env.DB.prepare(
    `SELECT u.id, u.username, u.display_name, u.bio, u.avatar_key, u.last_seen
     FROM blocks b
     JOIN users u ON u.id = b.blocked_id
     WHERE b.user_id = ?
     ORDER BY u.display_name ASC`
  )
    .bind(userId)
    .all();

  return c.json({ blocked_users: rows.results ?? [] });
});

userRoutes.post("/blocks", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = blockUserSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Pengguna tidak valid." }, 400);
  }
  const targetId = parsed.data.user_id;
  if (targetId === userId) {
    return c.json({ error: "invalid_target", message: "Tidak dapat memblokir diri sendiri." }, 400);
  }

  const targetExists = await c.env.DB.prepare("SELECT id FROM users WHERE id = ?")
    .bind(targetId)
    .first();
  if (!targetExists) {
    return c.json({ error: "not_found", message: "Pengguna tidak ditemukan." }, 404);
  }

  await c.env.DB.prepare("INSERT OR IGNORE INTO blocks (user_id, blocked_id) VALUES (?, ?)")
    .bind(userId, targetId)
    .run();

  return c.json({ ok: true });
});

userRoutes.delete("/blocks/:userId", async (c) => {
  const { userId } = c.get("auth");
  const targetId = c.req.param("userId");
  await c.env.DB.prepare("DELETE FROM blocks WHERE user_id = ? AND blocked_id = ?")
    .bind(userId, targetId)
    .run();
  return c.json({ ok: true });
});

userRoutes.get("/sessions", async (c) => {
  const { userId, sessionId } = c.get("auth");
  const nowSec = Math.floor(Date.now() / 1000);
  const rows = await c.env.DB.prepare(
    "SELECT id, device, created_at, expires_at FROM sessions WHERE user_id = ? AND revoked = 0 AND expires_at > ? ORDER BY created_at DESC"
  )
    .bind(userId, nowSec)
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

userRoutes.delete("/me", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = deleteAccountSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Masukkan kata sandi untuk konfirmasi." }, 400);
  }

  const user = await c.env.DB.prepare(
    "SELECT id, avatar_key, pass_hash, pass_salt FROM users WHERE id = ?"
  )
    .bind(userId)
    .first<{ id: string; avatar_key: string | null; pass_hash: string; pass_salt: string }>();

  if (!user) {
    return c.json({ error: "not_found", message: "Akun tidak ditemukan." }, 404);
  }

  const valid = await verifyPassword(parsed.data.password, user.pass_hash, user.pass_salt);
  if (!valid) {
    return c.json({ error: "invalid_credentials", message: "Kata sandi tidak cocok." }, 401);
  }

  // Collect media keys owned by user (avatar, statuses, sent messages)
  const keysToDelete = new Set<string>();
  if (user.avatar_key) keysToDelete.add(user.avatar_key);

  const statusMedia = await c.env.DB.prepare(
    "SELECT media_key FROM statuses WHERE user_id = ? AND media_key IS NOT NULL"
  )
    .bind(userId)
    .all<{ media_key: string }>();
  for (const row of statusMedia.results ?? []) {
    if (row.media_key) keysToDelete.add(row.media_key);
  }

  const msgMedia = await c.env.DB.prepare(
    "SELECT media_key FROM messages WHERE sender_id = ? AND media_key IS NOT NULL"
  )
    .bind(userId)
    .all<{ media_key: string }>();
  for (const row of msgMedia.results ?? []) {
    if (row.media_key) keysToDelete.add(row.media_key);
  }

  // Handle chats.created_by FK (which has no ON DELETE CASCADE in schema)
  const createdChats = await c.env.DB.prepare("SELECT id, type, avatar_key FROM chats WHERE created_by = ?")
    .bind(userId)
    .all<{ id: string; type: string; avatar_key: string | null }>();

  for (const chat of createdChats.results ?? []) {
    const otherMember = await c.env.DB.prepare(
      "SELECT user_id FROM chat_members WHERE chat_id = ? AND user_id != ? LIMIT 1"
    )
      .bind(chat.id, userId)
      .first<{ user_id: string }>();

    if (chat.type === "group" && otherMember) {
      await c.env.DB.prepare("UPDATE chats SET created_by = ? WHERE id = ?")
        .bind(otherMember.user_id, chat.id)
        .run();
    } else {
      if (chat.avatar_key) keysToDelete.add(chat.avatar_key);
      const chatMedia = await c.env.DB.prepare(
        "SELECT media_key FROM messages WHERE chat_id = ? AND media_key IS NOT NULL"
      )
        .bind(chat.id)
        .all<{ media_key: string }>();
      for (const m of chatMedia.results ?? []) {
        if (m.media_key) keysToDelete.add(m.media_key);
      }
      await c.env.DB.prepare("DELETE FROM chats WHERE id = ?").bind(chat.id).run();
    }
  }

  await Promise.all(
    Array.from(keysToDelete).map((key) => c.env.MEDIA_BUCKET.delete(key).catch(() => undefined))
  );

  // Clean up DM chats where this user was a member (not creator) so peers don't keep broken DMs
  await c.env.DB.prepare(
    "DELETE FROM calls WHERE caller_id = ? OR callee_id = ?"
  )
    .bind(userId, userId)
    .run();

  // Riwayat LN AI: gambar di R2 (awalan ai/<userId>/) dan baris percakapan (tabel ini tidak punya FK ke users).
  try {
    let cursor: string | undefined;
    do {
      const page = await c.env.MEDIA_BUCKET.list({ prefix: `ai/${userId}/`, cursor });
      await Promise.all(page.objects.map((o) => c.env.MEDIA_BUCKET.delete(o.key).catch(() => undefined)));
      cursor = page.truncated ? page.cursor : undefined;
    } while (cursor);
    await c.env.DB.batch([
      c.env.DB.prepare("DELETE FROM ln_ai_messages WHERE user_id = ?").bind(userId),
      c.env.DB.prepare("DELETE FROM ln_ai_conversations WHERE user_id = ?").bind(userId)
    ]);
  } catch (error) {
    console.error("Bersihkan riwayat LN AI gagal:", error instanceof Error ? error.message : "unknown");
  }

  await c.env.DB.prepare("DELETE FROM users WHERE id = ?").bind(userId).run();

  return c.json({ ok: true });
});
