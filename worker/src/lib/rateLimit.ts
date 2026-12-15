export interface RateLimitResult {
  allowed: boolean;
  retryAfterSec: number;
}

interface CounterRecord {
  count: number;
  resetAt: number;
}

export async function checkRateLimit(
  kv: KVNamespace,
  key: string,
  limit: number,
  windowSec: number
): Promise<RateLimitResult> {
  const nowSec = Math.floor(Date.now() / 1000);
  const raw = await kv.get(key);
  let record: CounterRecord | null = null;

  if (raw) {
    try {
      record = JSON.parse(raw) as CounterRecord;
    } catch {
      record = null;
    }
  }

  if (!record || record.resetAt <= nowSec) {
    const fresh: CounterRecord = { count: 1, resetAt: nowSec + windowSec };
    await kv.put(key, JSON.stringify(fresh), { expirationTtl: Math.max(windowSec, 60) });
    return { allowed: true, retryAfterSec: 0 };
  }

  if (record.count >= limit) {
    return {
      allowed: false,
      retryAfterSec: Math.max(1, record.resetAt - nowSec)
    };
  }

  const updated: CounterRecord = { count: record.count + 1, resetAt: record.resetAt };
  const remainingTtl = Math.max(60, updated.resetAt - nowSec);
  await kv.put(key, JSON.stringify(updated), { expirationTtl: remainingTtl });
  return { allowed: true, retryAfterSec: 0 };
}
