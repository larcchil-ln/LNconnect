import { Hono } from "hono";
import { requireAuth } from "../lib/authMiddleware";
import type { AppVariables, Env } from "../types";

// Cadangan kunci (sudah terenkripsi PIN di HP) dan pembaruan APK dari R2.
export const backupRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();
backupRoutes.use("/e2ee/backup", requireAuth);
backupRoutes.use("/app/*", requireAuth);

const ensureTable = (db: Env["DB"]) =>
  db.prepare("CREATE TABLE IF NOT EXISTS e2ee_key_backups (user_id TEXT PRIMARY KEY, blob TEXT NOT NULL, updated_at INTEGER NOT NULL)").run();

backupRoutes.get("/e2ee/backup", async (c) => {
  await ensureTable(c.env.DB);
  const row = await c.env.DB.prepare("SELECT blob FROM e2ee_key_backups WHERE user_id = ?")
    .bind(c.get("auth").userId).first<{ blob: string }>();
  return c.json({ blob: row?.blob ?? null });
});

backupRoutes.put("/e2ee/backup", async (c) => {
  const body = (await c.req.json().catch(() => null)) as { blob?: unknown } | null;
  const blob = body?.blob;
  if (typeof blob !== "string" || blob.length < 40 || blob.length > 20000) {
    return c.json({ error: "validation_error", message: "Cadangan tidak valid." }, 400);
  }
  await ensureTable(c.env.DB);
  await c.env.DB.prepare(
    "INSERT INTO e2ee_key_backups (user_id, blob, updated_at) VALUES (?, ?, ?) ON CONFLICT (user_id) DO UPDATE SET blob = excluded.blob, updated_at = excluded.updated_at"
  ).bind(c.get("auth").userId, blob, Date.now()).run();
  return c.json({ ok: true });
});

backupRoutes.get("/app/latest", async (c) => {
  const obj = await c.env.MEDIA_BUCKET.get("app-update/version.json");
  return c.json(obj ? await obj.json<{ version_code: number }>() : { version_code: 0 });
});

backupRoutes.get("/app/apk", async (c) => {
  const obj = await c.env.MEDIA_BUCKET.get("app-update/latest.apk");
  if (!obj) return c.json({ error: "not_found", message: "APK belum tersedia." }, 404);
  return new Response(obj.body, {
    headers: { "Content-Type": "application/vnd.android.package-archive", "Content-Length": String(obj.size) }
  });
});
