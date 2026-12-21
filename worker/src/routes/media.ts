import { Hono } from "hono";
import { requireAuth } from "../lib/authMiddleware";
import type { AppVariables, Env } from "../types";

const ALLOWED_MIME_EXT: Record<string, string> = {
  "image/jpeg": "jpg",
  "image/jpg": "jpg",
  "image/png": "png",
  "image/webp": "webp",
  "image/gif": "gif",
  "video/mp4": "mp4",
  "video/quicktime": "mov",
  "audio/mp4": "m4a",
  "audio/m4a": "m4a",
  "audio/aac": "aac",
  "audio/mpeg": "mp3",
  "audio/ogg": "ogg",
  "application/pdf": "pdf",
  "text/plain": "txt",
  "text/csv": "csv",
  "application/json": "json",
  "application/zip": "zip",
  "application/x-zip-compressed": "zip",
  "application/vnd.android.package-archive": "apk",
  "application/msword": "doc",
  "application/vnd.openxmlformats-officedocument.wordprocessingml.document": "docx",
  "application/vnd.ms-excel": "xls",
  "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet": "xlsx",
  "application/vnd.ms-powerpoint": "ppt",
  "application/vnd.openxmlformats-officedocument.presentationml.presentation": "pptx",
  "application/vnd.rar": "rar",
  "application/x-7z-compressed": "7z",
  "application/octet-stream": "bin",
  // Blob media terenkripsi end-to-end (ciphertext buram; kuncinya hanya ada di dalam amplop pesan)
  "application/x-lnc-e2ee": "e2ee"
};

const MAX_SIZES: Record<string, number> = {
  avatar: 5 * 1024 * 1024,
  wallpaper: 8 * 1024 * 1024,
  status: 25 * 1024 * 1024,
  image: 15 * 1024 * 1024,
  audio: 45 * 1024 * 1024,
  video: 45 * 1024 * 1024,
  file: 45 * 1024 * 1024
};

export const mediaRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

mediaRoutes.use("/media/*", requireAuth);

mediaRoutes.post("/media/upload", async (c) => {
  const { userId } = c.get("auth");
  const form = await c.req.formData().catch(() => null);
  if (!form) {
    return c.json({ error: "invalid_form", message: "Gunakan multipart/form-data." }, 400);
  }

  const fileEntry = form.get("file");
  if (!fileEntry || typeof fileEntry === "string") {
    return c.json({ error: "missing_file", message: "Berkas tidak ditemukan." }, 400);
  }

  const file = fileEntry as File;
  const kindRaw = String(form.get("kind") ?? "file").trim().toLowerCase();
  const kind = kindRaw in MAX_SIZES ? kindRaw : "file";
  const chatIdRaw = form.get("chat_id");
  const chatId = typeof chatIdRaw === "string" ? chatIdRaw.trim() : "";

  if ((kind === "image" || kind === "video" || kind === "audio" || kind === "file") && chatId) {
    const member = await c.env.DB.prepare(
      "SELECT 1 FROM chat_members WHERE chat_id = ? AND user_id = ?"
    )
      .bind(chatId, userId)
      .first();
    if (!member) {
      return c.json({ error: "forbidden", message: "Bukan anggota chat." }, 403);
    }
  }

  const mime = (file.type || "application/octet-stream").toLowerCase().split(";")[0].trim();
  const ext = ALLOWED_MIME_EXT[mime];
  if (!ext) {
    return c.json({ error: "unsupported_type", message: "Format berkas tidak didukung." }, 415);
  }

  const maxBytes = MAX_SIZES[kind] ?? MAX_SIZES.file;
  if (file.size <= 0 || file.size > maxBytes) {
    const maxMb = Math.round(maxBytes / (1024 * 1024));
    return c.json(
      { error: "file_too_large", message: `Ukuran berkas maksimal ${maxMb} MB.` },
      413
    );
  }

  const objectId = crypto.randomUUID();
  const key =
    kind === "avatar"
      ? `avatars/${chatId || userId}/${objectId}.${ext}`
      : kind === "wallpaper"
        ? `wallpapers/${chatId || userId}/${objectId}.${ext}`
        : kind === "status"
          ? `statuses/${userId}/${objectId}.${ext}`
          : `chats/${chatId || userId}/${objectId}.${ext}`;

  await c.env.MEDIA_BUCKET.put(key, file.stream(), {
    httpMetadata: {
      contentType: mime,
      cacheControl: "private, max-age=86400"
    },
    customMetadata: {
      ownerId: userId,
      chatId,
      kind,
      originalName: (file.name || `${objectId}.${ext}`).slice(0, 120)
    }
  });

  return c.json(
    {
      key,
      mime,
      size: file.size
    },
    201
  );
});

mediaRoutes.get("/media/*", async (c) => {
  const { userId } = c.get("auth");
  const rawPath = c.req.path;
  const prefix = "/api/media/";
  if (!rawPath.startsWith(prefix)) {
    return c.json({ error: "not_found" }, 404);
  }

  const key = decodeURIComponent(rawPath.slice(prefix.length)).replace(/^\/+/, "");
  if (!key || key.includes("..")) {
    return c.json({ error: "invalid_key" }, 400);
  }

  // Authorize chat/status media
  const parts = key.split("/");
  if ((parts[0] === "chats" || parts[0] === "wallpapers") && parts.length >= 3) {
    const chatId = parts[1];
    if (chatId !== userId) {
      const member = await c.env.DB.prepare(
        "SELECT 1 FROM chat_members WHERE chat_id = ? AND user_id = ?"
      )
        .bind(chatId, userId)
        .first();
      if (!member) {
        return c.json({ error: "forbidden", message: "Akses media ditolak." }, 403);
      }
    }
  } else if (parts[0] === "statuses" && parts.length >= 3) {
    const ownerId = parts[1];
    if (ownerId !== userId) {
      const blocked = await c.env.DB.prepare(
        "SELECT 1 FROM blocks WHERE (user_id = ? AND blocked_id = ?) OR (user_id = ? AND blocked_id = ?)"
      )
        .bind(userId, ownerId, ownerId, userId)
        .first();
      if (blocked) {
        return c.json({ error: "forbidden", message: "Akses status ditolak." }, 403);
      }
    }
  }

  const rangeHeader = c.req.header("Range");
  if (rangeHeader) {
    const head = await c.env.MEDIA_BUCKET.head(key);
    if (!head) {
      return c.json({ error: "not_found" }, 404);
    }

    const totalSize = head.size;
    const match = /^bytes=(\d+)-(\d*)$/.exec(rangeHeader.trim());
    if (!match) {
      return new Response(null, {
        status: 416,
        headers: { "Content-Range": `bytes */${totalSize}` }
      });
    }

    const start = Number(match[1]);
    const requestedEnd = match[2] ? Number(match[2]) : totalSize - 1;
    const end = Math.min(requestedEnd, totalSize - 1);

    if (Number.isNaN(start) || Number.isNaN(end) || start > end || start >= totalSize) {
      return new Response(null, {
        status: 416,
        headers: { "Content-Range": `bytes */${totalSize}` }
      });
    }

    const length = end - start + 1;
    const obj = await c.env.MEDIA_BUCKET.get(key, {
      range: { offset: start, length }
    });
    if (!obj) {
      return c.json({ error: "not_found" }, 404);
    }

    const headers = new Headers();
    obj.writeHttpMetadata(headers);
    headers.set("Accept-Ranges", "bytes");
    headers.set("Content-Range", `bytes ${start}-${end}/${totalSize}`);
    headers.set("Content-Length", String(length));
    headers.set("ETag", obj.httpEtag);
    return new Response(obj.body, { status: 206, headers });
  }

  const obj = await c.env.MEDIA_BUCKET.get(key);
  if (!obj) {
    return c.json({ error: "not_found" }, 404);
  }

  const headers = new Headers();
  obj.writeHttpMetadata(headers);
  headers.set("Accept-Ranges", "bytes");
  headers.set("Content-Length", String(obj.size));
  headers.set("ETag", obj.httpEtag);
  return new Response(obj.body, { status: 200, headers });
});

mediaRoutes.delete("/media/*", async (c) => {
  const { userId } = c.get("auth");
  const rawPath = c.req.path;
  const prefix = "/api/media/";
  const key = decodeURIComponent(rawPath.slice(prefix.length)).replace(/^\/+/, "");
  if (!key || key.includes("..")) {
    return c.json({ error: "invalid_key" }, 400);
  }

  const head = await c.env.MEDIA_BUCKET.head(key);
  if (!head) {
    return c.json({ ok: true });
  }

  if (head.customMetadata?.ownerId !== userId) {
    return c.json({ error: "forbidden" }, 403);
  }

  await c.env.MEDIA_BUCKET.delete(key);
  return c.json({ ok: true });
});
