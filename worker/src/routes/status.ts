import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import type { AppVariables, Env } from "../types";

const createStatusSchema = z.object({
  type: z.enum(["text", "image", "video"]),
  text: z.string().max(500).nullable().optional(),
  bg: z.string().max(32).nullable().optional(),
  media_key: z.string().max(300).nullable().optional()
});

export const statusRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

statusRoutes.use("*", requireAuth);

statusRoutes.get("/statuses", async (c) => {
  const { userId } = c.get("auth");
  const nowMs = Date.now();

  const rows = await c.env.DB.prepare(
    `SELECT s.id, s.user_id, u.username, u.display_name, u.avatar_key,
            s.type, s.media_key, s.text, s.bg, s.created_at, s.expires_at,
            (SELECT COUNT(*) FROM status_views sv WHERE sv.status_id = s.id AND sv.viewer_id != s.user_id) AS views_count,
            EXISTS(SELECT 1 FROM status_views sv WHERE sv.status_id = s.id AND sv.viewer_id = ?) AS viewed_by_me
     FROM statuses s
     JOIN users u ON u.id = s.user_id
     WHERE s.expires_at > ?
       AND s.user_id NOT IN (SELECT blocked_id FROM blocks WHERE user_id = ?)
       AND s.user_id NOT IN (SELECT user_id FROM blocks WHERE blocked_id = ?)
     ORDER BY s.created_at ASC`
  )
    .bind(userId, nowMs, userId, userId)
    .all<{
      id: string;
      user_id: string;
      username: string;
      display_name: string;
      avatar_key: string | null;
      type: string;
      media_key: string | null;
      text: string | null;
      bg: string | null;
      created_at: number;
      expires_at: number;
      views_count: number;
      viewed_by_me: number;
    }>();

  const grouped = new Map<
    string,
    {
      user_id: string;
      username: string;
      display_name: string;
      avatar_key: string | null;
      is_mine: boolean;
      latest_at: number;
      has_unviewed: boolean;
      items: Array<{
        id: string;
        user_id: string;
        type: string;
        media_key: string | null;
        text: string | null;
        bg: string | null;
        created_at: number;
        expires_at: number;
        views_count: number;
        viewed_by_me: boolean;
      }>;
    }
  >();

  for (const row of rows.results ?? []) {
    const viewed = row.viewed_by_me === 1 || row.user_id === userId;
    const item = {
      id: row.id,
      user_id: row.user_id,
      type: row.type,
      media_key: row.media_key,
      text: row.text,
      bg: row.bg,
      created_at: row.created_at,
      expires_at: row.expires_at,
      views_count: row.views_count,
      viewed_by_me: viewed
    };
    const existing = grouped.get(row.user_id);
    if (!existing) {
      grouped.set(row.user_id, {
        user_id: row.user_id,
        username: row.username,
        display_name: row.display_name,
        avatar_key: row.avatar_key,
        is_mine: row.user_id === userId,
        latest_at: row.created_at,
        has_unviewed: !viewed,
        items: [item]
      });
    } else {
      existing.items.push(item);
      if (row.created_at > existing.latest_at) existing.latest_at = row.created_at;
      if (!viewed) existing.has_unviewed = true;
    }
  }

  const list = Array.from(grouped.values()).sort((a, b) => {
    if (a.is_mine !== b.is_mine) return a.is_mine ? -1 : 1;
    if (a.has_unviewed !== b.has_unviewed) return a.has_unviewed ? -1 : 1;
    return b.latest_at - a.latest_at;
  });

  return c.json({ groups: list });
});

statusRoutes.post("/statuses", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = createStatusSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Status tidak valid." }, 400);
  }

  if (parsed.data.type === "text" && !parsed.data.text?.trim()) {
    return c.json({ error: "validation_error", message: "Teks status tidak boleh kosong." }, 400);
  }
  if ((parsed.data.type === "image" || parsed.data.type === "video") && !parsed.data.media_key) {
    return c.json({ error: "validation_error", message: "Media status diperlukan." }, 400);
  }

  const id = crypto.randomUUID();
  const nowMs = Date.now();
  const expiresAt = nowMs + 24 * 60 * 60 * 1000;

  await c.env.DB.prepare(
    `INSERT INTO statuses (id, user_id, type, media_key, text, bg, created_at, expires_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?)`
  )
    .bind(
      id,
      userId,
      parsed.data.type,
      parsed.data.media_key ?? null,
      parsed.data.text?.trim() ?? null,
      parsed.data.bg ?? "aurora",
      nowMs,
      expiresAt
    )
    .run();

  return c.json(
    {
      status: {
        id,
        user_id: userId,
        type: parsed.data.type,
        media_key: parsed.data.media_key ?? null,
        text: parsed.data.text?.trim() ?? null,
        bg: parsed.data.bg ?? "aurora",
        created_at: nowMs,
        expires_at: expiresAt,
        views_count: 0,
        viewed_by_me: true
      }
    },
    201
  );
});

statusRoutes.post("/statuses/:id/view", async (c) => {
  const { userId } = c.get("auth");
  const statusId = c.req.param("id");
  const status = await c.env.DB.prepare("SELECT user_id FROM statuses WHERE id = ?")
    .bind(statusId)
    .first<{ user_id: string }>();
  if (!status) {
    return c.json({ error: "not_found" }, 404);
  }
  if (status.user_id !== userId) {
    await c.env.DB.prepare(
      "INSERT OR IGNORE INTO status_views (status_id, viewer_id, viewed_at) VALUES (?, ?, ?)"
    )
      .bind(statusId, userId, Date.now())
      .run();
  }
  return c.json({ ok: true });
});

statusRoutes.get("/statuses/:id/viewers", async (c) => {
  const { userId } = c.get("auth");
  const statusId = c.req.param("id");
  const status = await c.env.DB.prepare("SELECT user_id FROM statuses WHERE id = ?")
    .bind(statusId)
    .first<{ user_id: string }>();
  if (!status || status.user_id !== userId) {
    return c.json({ error: "forbidden" }, 403);
  }

  const rows = await c.env.DB.prepare(
    `SELECT u.id, u.username, u.display_name, u.avatar_key, sv.viewed_at
     FROM status_views sv
     JOIN users u ON u.id = sv.viewer_id
     WHERE sv.status_id = ?
     ORDER BY sv.viewed_at DESC`
  )
    .bind(statusId)
    .all();

  return c.json({ viewers: rows.results ?? [] });
});

statusRoutes.delete("/statuses/:id", async (c) => {
  const { userId } = c.get("auth");
  const statusId = c.req.param("id");
  const existing = await c.env.DB.prepare(
    "SELECT user_id, media_key FROM statuses WHERE id = ?"
  )
    .bind(statusId)
    .first<{ user_id: string; media_key: string | null }>();
  if (!existing) {
    return c.json({ error: "not_found" }, 404);
  }
  if (existing.user_id !== userId) {
    return c.json({ error: "forbidden" }, 403);
  }
  if (existing.media_key) {
    await c.env.MEDIA_BUCKET.delete(existing.media_key).catch(() => undefined);
  }
  await c.env.DB.prepare("DELETE FROM statuses WHERE id = ?").bind(statusId).run();
  return c.json({ ok: true });
});
