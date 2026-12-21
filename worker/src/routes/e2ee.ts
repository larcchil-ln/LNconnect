import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import type { AppVariables, Env } from "../types";

// Kunci publik X25519 (32 byte) dalam base64url tanpa padding = 43 karakter.
const registerDeviceSchema = z.object({
  device_id: z.string().regex(/^[A-Za-z0-9-]{16,64}$/),
  public_key: z.string().regex(/^[A-Za-z0-9_-]{43}$/)
});

export const e2eeRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

e2eeRoutes.use("/e2ee/*", requireAuth);
e2eeRoutes.use("/chats/:id/e2ee-devices", requireAuth);

/**
 * Mendaftarkan kunci publik perangkat ini. Satu sesi hanya boleh mewakili satu perangkat.
 * Server tidak pernah menerima atau menyimpan kunci privat.
 */
e2eeRoutes.put("/e2ee/device", async (c) => {
  const { userId, sessionId } = c.get("auth");
  const raw = await c.req.json().catch(() => null);
  const parsed = registerDeviceSchema.safeParse(raw);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Data kunci perangkat tidak valid." }, 400);
  }
  const { device_id: deviceId, public_key: publicKey } = parsed.data;

  const existing = await c.env.DB.prepare(
    "SELECT public_key FROM e2ee_devices WHERE user_id = ? AND device_id = ?"
  )
    .bind(userId, deviceId)
    .first<{ public_key: string }>();

  // Kunci sebuah device_id tidak boleh berubah. Perangkat baru wajib memakai device_id baru,
  // sehingga penerima bisa mendeteksi kunci yang diganti diam-diam.
  if (existing && existing.public_key !== publicKey) {
    return c.json(
      { error: "key_mismatch", message: "Perangkat ini sudah terdaftar dengan kunci berbeda." },
      409
    );
  }

  const nowMs = Date.now();
  await c.env.DB.batch([
    c.env.DB.prepare("DELETE FROM e2ee_devices WHERE session_id = ? AND device_id != ?").bind(
      sessionId,
      deviceId
    ),
    c.env.DB.prepare(
      `INSERT INTO e2ee_devices (user_id, device_id, public_key, session_id, created_at)
       VALUES (?, ?, ?, ?, ?)
       ON CONFLICT (user_id, device_id) DO UPDATE SET session_id = excluded.session_id`
    ).bind(userId, deviceId, publicKey, sessionId, nowMs)
  ]);

  return c.json({ ok: true });
});

/**
 * Daftar perangkat aktif (kunci publik) semua anggota sebuah chat.
 * Hanya anggota chat yang boleh bertanya. Perangkat dari sesi yang dicabut/kedaluwarsa tidak ikut.
 */
e2eeRoutes.get("/chats/:id/e2ee-devices", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");

  const member = await c.env.DB.prepare(
    "SELECT 1 FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first();
  if (!member) {
    return c.json({ error: "forbidden", message: "Bukan anggota chat." }, 403);
  }

  const nowSec = Math.floor(Date.now() / 1000);
  const rows = await c.env.DB.prepare(
    `SELECT d.user_id, d.device_id, d.public_key
     FROM e2ee_devices d
     JOIN chat_members cm ON cm.user_id = d.user_id AND cm.chat_id = ?
     JOIN sessions s ON s.id = d.session_id AND s.revoked = 0 AND s.expires_at > ?`
  )
    .bind(chatId, nowSec)
    .all<{ user_id: string; device_id: string; public_key: string }>();

  const memberRows = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(chatId)
    .all<{ user_id: string }>();

  return c.json({
    members: (memberRows.results ?? []).map((m) => m.user_id),
    devices: rows.results ?? []
  });
});
