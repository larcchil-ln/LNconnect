import { Hono } from "hono";
import { z } from "zod";
import { requireAuth } from "../lib/authMiddleware";
import { isUserOnline, pushToUserHub } from "../lib/realtime";
import type { AppVariables, Env } from "../types";

const createGroupSchema = z.object({
  title: z.string().trim().min(2, "Nama grup minimal 2 karakter.").max(64),
  member_ids: z.array(z.string().min(1).max(64)).min(1, "Pilih minimal 1 anggota.").max(50),
  avatar_key: z.string().max(300).nullable().optional(),
  disappearing_sec: z.number().int().min(0).max(2592000).optional()
});

const updateGroupSchema = z.object({
  title: z.string().trim().min(2).max(64).optional(),
  avatar_key: z.string().max(300).nullable().optional(),
  disappearing_sec: z.number().int().min(0).max(2592000).optional()
});

const addMembersSchema = z.object({
  user_ids: z.array(z.string().min(1).max(64)).min(1).max(30)
});

const roleSchema = z.object({
  role: z.enum(["admin", "member"])
});

export const groupRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

groupRoutes.use("*", requireAuth);

groupRoutes.post("/groups", async (c) => {
  const { userId } = c.get("auth");
  const body = await c.req.json().catch(() => null);
  const parsed = createGroupSchema.safeParse(body);
  if (!parsed.success) {
    return c.json(
      { error: "validation_error", message: parsed.error.issues[0]?.message ?? "Data grup tidak valid." },
      400
    );
  }

  const uniqueMemberIds = Array.from(new Set(parsed.data.member_ids.filter((id) => id !== userId)));
  if (uniqueMemberIds.length === 0) {
    return c.json({ error: "validation_error", message: "Pilih minimal 1 anggota selain dirimu." }, 400);
  }

  const chatId = crypto.randomUUID();
  const nowMs = Date.now();
  const disappearingSec = parsed.data.disappearing_sec ?? 0;

  const stmts: D1PreparedStatement[] = [
    c.env.DB.prepare(
      "INSERT INTO chats (id, type, title, avatar_key, created_by, disappearing_sec, created_at) VALUES (?, 'group', ?, ?, ?, ?, ?)"
    ).bind(chatId, parsed.data.title, parsed.data.avatar_key ?? null, userId, disappearingSec, nowMs),
    c.env.DB.prepare(
      "INSERT INTO chat_members (chat_id, user_id, role) VALUES (?, ?, 'admin')"
    ).bind(chatId, userId)
  ];

  const validMemberIds: string[] = [];
  for (const memberId of uniqueMemberIds) {
    const exists = await c.env.DB.prepare("SELECT id FROM users WHERE id = ?")
      .bind(memberId)
      .first<{ id: string }>();
    if (exists) {
      validMemberIds.push(memberId);
      stmts.push(
        c.env.DB.prepare(
          "INSERT OR IGNORE INTO chat_members (chat_id, user_id, role) VALUES (?, ?, 'member')"
        ).bind(chatId, memberId)
      );
    }
  }

  if (validMemberIds.length === 0) {
    return c.json({ error: "not_found", message: "Anggota tidak ditemukan." }, 404);
  }

  await c.env.DB.batch(stmts);

  const chatDto = {
    id: chatId,
    type: "group",
    title: parsed.data.title,
    peer_user_id: null,
    peer_username: null,
    peer_display_name: parsed.data.title,
    peer_avatar_key: parsed.data.avatar_key ?? null,
    wallpaper_key: null,
    disappearing_sec: disappearingSec,
    member_count: validMemberIds.length + 1,
    my_role: "admin",
    peer_online: false,
    peer_last_seen: 0,
    last_message_id: null,
    last_message_text: "Grup dibuat",
    last_message_time: nowMs,
    last_message_sender_id: userId,
    last_message_status: null,
    unread_count: 0,
    pinned: false,
    archived: false,
    muted: false
  };

  await Promise.all(
    validMemberIds.map((mid) =>
      pushToUserHub(c.env, mid, { type: "chat.updated", chat_id: chatId })
    )
  );

  return c.json({ chat: chatDto }, 201);
});

groupRoutes.get("/groups/:id", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");

  const membership = await c.env.DB.prepare(
    "SELECT role FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first<{ role: string }>();
  if (!membership) {
    return c.json({ error: "forbidden", message: "Bukan anggota grup." }, 403);
  }

  const chat = await c.env.DB.prepare(
    "SELECT id, type, title, avatar_key, disappearing_sec, wallpaper_key, created_by, created_at FROM chats WHERE id = ? AND type = 'group'"
  )
    .bind(chatId)
    .first<{
      id: string;
      type: string;
      title: string | null;
      avatar_key: string | null;
      disappearing_sec: number;
      wallpaper_key: string | null;
      created_by: string;
      created_at: number;
    }>();
  if (!chat) {
    return c.json({ error: "not_found", message: "Grup tidak ditemukan." }, 404);
  }

  const rows = await c.env.DB.prepare(
    `SELECT u.id, u.username, u.display_name, u.avatar_key, u.last_seen, cm.role
     FROM chat_members cm
     JOIN users u ON u.id = cm.user_id
     WHERE cm.chat_id = ?
     ORDER BY CASE WHEN cm.role = 'admin' THEN 0 ELSE 1 END, u.display_name ASC`
  )
    .bind(chatId)
    .all<{
      id: string;
      username: string;
      display_name: string;
      avatar_key: string | null;
      last_seen: number;
      role: string;
    }>();

  const members = await Promise.all(
    (rows.results ?? []).map(async (m) => ({
      ...m,
      online: await isUserOnline(c.env, m.id)
    }))
  );

  return c.json({
    group: {
      id: chat.id,
      title: chat.title ?? "Grup",
      avatar_key: chat.avatar_key,
      disappearing_sec: chat.disappearing_sec,
      wallpaper_key: chat.wallpaper_key,
      created_by: chat.created_by,
      created_at: chat.created_at,
      my_role: membership.role,
      members
    }
  });
});

groupRoutes.patch("/groups/:id", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");
  const body = await c.req.json().catch(() => null);
  const parsed = updateGroupSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error", message: "Data tidak valid." }, 400);
  }

  const membership = await c.env.DB.prepare(
    "SELECT role FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first<{ role: string }>();
  if (!membership || membership.role !== "admin") {
    return c.json({ error: "forbidden", message: "Hanya admin yang dapat mengubah info grup." }, 403);
  }

  const existing = await c.env.DB.prepare(
    "SELECT title, avatar_key, disappearing_sec FROM chats WHERE id = ? AND type = 'group'"
  )
    .bind(chatId)
    .first<{ title: string | null; avatar_key: string | null; disappearing_sec: number }>();
  if (!existing) {
    return c.json({ error: "not_found", message: "Grup tidak ditemukan." }, 404);
  }

  const nextTitle = parsed.data.title ?? existing.title;
  const nextAvatar = parsed.data.avatar_key !== undefined ? parsed.data.avatar_key : existing.avatar_key;
  const nextDisappearing = parsed.data.disappearing_sec ?? existing.disappearing_sec;

  await c.env.DB.prepare(
    "UPDATE chats SET title = ?, avatar_key = ?, disappearing_sec = ? WHERE id = ?"
  )
    .bind(nextTitle, nextAvatar, nextDisappearing, chatId)
    .run();

  const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(chatId)
    .all<{ user_id: string }>();
  await Promise.all(
    (members.results ?? []).map((m) =>
      pushToUserHub(c.env, m.user_id, { type: "chat.updated", chat_id: chatId })
    )
  );

  return c.json({ ok: true, title: nextTitle, avatar_key: nextAvatar, disappearing_sec: nextDisappearing });
});

groupRoutes.post("/groups/:id/members", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");
  const body = await c.req.json().catch(() => null);
  const parsed = addMembersSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error" }, 400);
  }

  const membership = await c.env.DB.prepare(
    "SELECT role FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first<{ role: string }>();
  if (!membership || membership.role !== "admin") {
    return c.json({ error: "forbidden", message: "Hanya admin yang bisa menambah anggota." }, 403);
  }

  const stmts: D1PreparedStatement[] = [];
  for (const uid of parsed.data.user_ids) {
    const exists = await c.env.DB.prepare("SELECT id FROM users WHERE id = ?")
      .bind(uid)
      .first();
    if (exists) {
      stmts.push(
        c.env.DB.prepare(
          "INSERT OR IGNORE INTO chat_members (chat_id, user_id, role) VALUES (?, ?, 'member')"
        ).bind(chatId, uid)
      );
    }
  }
  if (stmts.length > 0) {
    await c.env.DB.batch(stmts);
  }

  const members = await c.env.DB.prepare("SELECT user_id FROM chat_members WHERE chat_id = ?")
    .bind(chatId)
    .all<{ user_id: string }>();
  await Promise.all(
    (members.results ?? []).map((m) =>
      pushToUserHub(c.env, m.user_id, { type: "chat.updated", chat_id: chatId })
    )
  );

  return c.json({ ok: true });
});

groupRoutes.patch("/groups/:id/members/:memberId", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");
  const memberId = c.req.param("memberId");
  const body = await c.req.json().catch(() => null);
  const parsed = roleSchema.safeParse(body);
  if (!parsed.success) {
    return c.json({ error: "validation_error" }, 400);
  }

  const actor = await c.env.DB.prepare(
    "SELECT role FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first<{ role: string }>();
  if (!actor || actor.role !== "admin") {
    return c.json({ error: "forbidden", message: "Hanya admin yang bisa mengubah peran." }, 403);
  }

  await c.env.DB.prepare("UPDATE chat_members SET role = ? WHERE chat_id = ? AND user_id = ?")
    .bind(parsed.data.role, chatId, memberId)
    .run();

  return c.json({ ok: true });
});

groupRoutes.delete("/groups/:id/members/:memberId", async (c) => {
  const { userId } = c.get("auth");
  const chatId = c.req.param("id");
  const memberId = c.req.param("memberId");

  const actor = await c.env.DB.prepare(
    "SELECT role FROM chat_members WHERE chat_id = ? AND user_id = ?"
  )
    .bind(chatId, userId)
    .first<{ role: string }>();
  if (!actor) {
    return c.json({ error: "forbidden" }, 403);
  }
  if (memberId !== userId && actor.role !== "admin") {
    return c.json({ error: "forbidden", message: "Hanya admin yang dapat mengeluarkan anggota." }, 403);
  }

  await c.env.DB.prepare("DELETE FROM chat_members WHERE chat_id = ? AND user_id = ?")
    .bind(chatId, memberId)
    .run();

  // Promote another member to admin if no admin left
  const adminCount = await c.env.DB.prepare(
    "SELECT COUNT(*) AS cnt FROM chat_members WHERE chat_id = ? AND role = 'admin'"
  )
    .bind(chatId)
    .first<{ cnt: number }>();
  if ((adminCount?.cnt ?? 0) === 0) {
    const nextMember = await c.env.DB.prepare(
      "SELECT user_id FROM chat_members WHERE chat_id = ? LIMIT 1"
    )
      .bind(chatId)
      .first<{ user_id: string }>();
    if (nextMember) {
      await c.env.DB.prepare("UPDATE chat_members SET role = 'admin' WHERE chat_id = ? AND user_id = ?")
        .bind(chatId, nextMember.user_id)
        .run();
    } else {
      await c.env.DB.prepare("DELETE FROM chats WHERE id = ?").bind(chatId).run();
    }
  }

  await pushToUserHub(c.env, memberId, { type: "chat.updated", chat_id: chatId });
  return c.json({ ok: true });
});
