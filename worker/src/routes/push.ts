import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import type { AppVariables, Env } from "../types";

const registerPushSchema = z.object({
  token: z.string().trim().min(16).max(512),
  platform: z.enum(["android", "web"]).default("android")
});

const unregisterPushSchema = z.object({
  token: z.string().trim().min(1).max(512).optional()
});

export const pushRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

pushRoutes.use("*", requireAuth);

pushRoutes.post("/push/register", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = registerPushSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Token notifikasi tidak valid." }, 400);
  }

  const nowMs = Date.now();
  await c.env.DB.prepare(
    `INSERT INTO push_tokens (user_id, token, platform, updated_at)
     VALUES (?, ?, ?, ?)
     ON CONFLICT(user_id, token) DO UPDATE SET platform = excluded.platform, updated_at = excluded.updated_at`
  )
    .bind(userId, parsed.data.token, parsed.data.platform, nowMs)
    .run();

  return c.json({ ok: true });
});

pushRoutes.delete("/push/register", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = unregisterPushSchema.safeParse(body ?? {});
  const token = parsed.success ? parsed.data.token : undefined;

  if (token) {
    await c.env.DB.prepare("DELETE FROM push_tokens WHERE user_id = ? AND token = ?")
      .bind(userId, token)
      .run();
  } else {
    await c.env.DB.prepare("DELETE FROM push_tokens WHERE user_id = ?").bind(userId).run();
  }
  return c.json({ ok: true });
});
