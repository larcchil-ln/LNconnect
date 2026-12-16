export interface PrivacySettings {
  last_seen: "everyone" | "nobody";
  read_receipts: boolean;
  calls: "everyone" | "nobody";
}

export const DEFAULT_PRIVACY: PrivacySettings = {
  last_seen: "everyone",
  read_receipts: true,
  calls: "everyone"
};

export function parsePrivacyJson(raw: string | null | undefined): PrivacySettings {
  if (!raw) return { ...DEFAULT_PRIVACY };
  try {
    const parsed = JSON.parse(raw) as Partial<PrivacySettings>;
    return {
      last_seen: parsed.last_seen === "nobody" ? "nobody" : "everyone",
      read_receipts: parsed.read_receipts !== false,
      calls: parsed.calls === "nobody" ? "nobody" : "everyone"
    };
  } catch {
    return { ...DEFAULT_PRIVACY };
  }
}
