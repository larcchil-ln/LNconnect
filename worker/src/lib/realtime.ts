import type { Env } from "../types";

export async function pushToUserHub(
  env: Env,
  userId: string,
  event: Record<string, unknown>
): Promise<void> {
  try {
    const id = env.USER_HUB.idFromName(userId);
    const stub = env.USER_HUB.get(id);
    await stub.fetch("https://user-hub.internal/push", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(event)
    });
  } catch (err) {
    console.error("Failed to push to UserHub:", err);
  }
}

export async function isUserOnline(env: Env, userId: string): Promise<boolean> {
  try {
    const id = env.USER_HUB.idFromName(userId);
    const stub = env.USER_HUB.get(id);
    const res = await stub.fetch("https://user-hub.internal/status");
    if (!res.ok) return false;
    const data = (await res.json()) as { online?: boolean };
    return Boolean(data.online);
  } catch {
    return false;
  }
}

export function sanitizeMessageBody(raw: string): string {
  // Strip null bytes and ASCII control characters except newline/tab
  return raw.replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, "").trim();
}
