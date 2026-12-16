import type { Env } from "../types";

interface ServiceAccountJson {
  project_id: string;
  client_email: string;
  private_key: string;
}

interface CachedAccessToken {
  projectId: string;
  token: string;
  expiresAtMs: number;
}

let cachedToken: CachedAccessToken | null = null;

function base64UrlEncodeBytes(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlEncodeJson(obj: unknown): string {
  const bytes = new TextEncoder().encode(JSON.stringify(obj));
  return base64UrlEncodeBytes(bytes);
}

function pemToPkcs8Buffer(pem: string): ArrayBuffer {
  const cleaned = pem
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const binary = atob(cleaned);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

function parseServiceAccount(raw: string | undefined): ServiceAccountJson | null {
  if (!raw || !raw.trim()) return null;
  try {
    const parsed = JSON.parse(raw) as Partial<ServiceAccountJson>;
    if (!parsed.project_id || !parsed.client_email || !parsed.private_key) {
      return null;
    }
    return {
      project_id: parsed.project_id,
      client_email: parsed.client_email,
      private_key: parsed.private_key
    };
  } catch {
    return null;
  }
}

async function getFcmAccessToken(sa: ServiceAccountJson): Promise<string | null> {
  const nowMs = Date.now();
  if (
    cachedToken &&
    cachedToken.projectId === sa.project_id &&
    cachedToken.expiresAtMs - 60_000 > nowMs
  ) {
    return cachedToken.token;
  }

  try {
    const nowSec = Math.floor(nowMs / 1000);
    const header = base64UrlEncodeJson({ alg: "RS256", typ: "JWT" });
    const claim = base64UrlEncodeJson({
      iss: sa.client_email,
      scope: "https://www.googleapis.com/auth/firebase.messaging",
      aud: "https://oauth2.googleapis.com/token",
      iat: nowSec,
      exp: nowSec + 3600
    });
    const signingInput = `${header}.${claim}`;

    const keyBuffer = pemToPkcs8Buffer(sa.private_key);
    const cryptoKey = await crypto.subtle.importKey(
      "pkcs8",
      keyBuffer,
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["sign"]
    );
    const signature = await crypto.subtle.sign(
      "RSASSA-PKCS1-v1_5",
      cryptoKey,
      new TextEncoder().encode(signingInput)
    );
    const jwt = `${signingInput}.${base64UrlEncodeBytes(new Uint8Array(signature))}`;

    const body = new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt
    });

    const tokenRes = await fetch("https://oauth2.googleapis.com/token", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: body.toString()
    });
    if (!tokenRes.ok) {
      console.log(`FCMCEK oauth ${tokenRes.status}: ${await tokenRes.text()}`);
      return null;
    }
    const tokenData = (await tokenRes.json()) as { access_token?: string; expires_in?: number };
    if (!tokenData.access_token) return null;

    cachedToken = {
      projectId: sa.project_id,
      token: tokenData.access_token,
      expiresAtMs: nowMs + (tokenData.expires_in ?? 3600) * 1000
    };
    return cachedToken.token;
  } catch (err) {
    console.error("FCM token exchange failed:", err);
    return null;
  }
}

export async function sendFcmDataToUsers(
  env: Env,
  userIds: string[],
  rawData: Record<string, string | number | boolean | null | undefined>,
  options: { highPriority?: boolean; collapseKey?: string } = {}
): Promise<void> {
  if (userIds.length === 0) return;
  const sa = parseServiceAccount(env.FCM_SERVICE_ACCOUNT_JSON);
  if (!sa) {
    console.log("FCMCEK secret kosong / JSON tidak valid");
    return;
  }

  const uniqueUsers = Array.from(new Set(userIds));
  const placeholders = uniqueUsers.map(() => "?").join(",");
  const tokenRows = await env.DB.prepare(
    `SELECT user_id, token FROM push_tokens WHERE user_id IN (${placeholders})`
  )
    .bind(...uniqueUsers)
    .all<{ user_id: string; token: string }>();

  const targets = tokenRows.results ?? [];
  console.log(`FCMCEK jumlah token tujuan: ${targets.length}`);
  if (targets.length === 0) return;

  const accessToken = await getFcmAccessToken(sa);
  if (!accessToken) {
    console.log("FCMCEK gagal ambil access token Google");
    return;
  }

  const data: Record<string, string> = {};
  for (const [key, val] of Object.entries(rawData)) {
    // Key terlarang di FCM: "from", "message_type", awalan "google"/"gcm" -> 400 INVALID_ARGUMENT
    if (key === "from" || key === "message_type" || key.startsWith("google") || key.startsWith("gcm")) {
      console.log(`FCMCEK key data terlarang dilewati: ${key}`);
      continue;
    }
    if (val !== undefined && val !== null) {
      data[key] = String(val);
    }
  }

  const endpoint = `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(sa.project_id)}/messages:send`;

  await Promise.all(
    targets.map(async (target) => {
      try {
        const res = await fetch(endpoint, {
          method: "POST",
          headers: {
            Authorization: `Bearer ${accessToken}`,
            "Content-Type": "application/json"
          },
          body: JSON.stringify({
            message: {
              token: target.token,
              data,
              android: {
                priority: options.highPriority ? "HIGH" : "NORMAL",
                ...(options.collapseKey ? { collapse_key: options.collapseKey } : {})
              }
            }
          })
        });

        const errText = res.ok ? "" : await res.text().catch(() => "");
        console.log(`FCMCEK kirim ${res.status} ${errText.slice(0, 300)}`);
        if (res.status === 404 || res.status === 400) {
          // Hapus token HANYA jika token memang mati. INVALID_ARGUMENT bisa karena payload salah.
          if (errText.includes("UNREGISTERED")) {
            await env.DB.prepare("DELETE FROM push_tokens WHERE user_id = ? AND token = ?")
              .bind(target.user_id, target.token)
              .run();
          }
        }
      } catch (err) {
        console.error("FCM send failed:", err);
      }
    })
  );
}
