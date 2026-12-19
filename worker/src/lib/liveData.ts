// Data real-time untuk LN AI: cuaca (Open-Meteo, tanpa API key) dan pencarian web/berita/keuangan (Tavily).
// Alur: deteksi maksud dari pertanyaan -> ambil data -> kembalikan blok <data_terbaru> untuk disisipkan ke prompt
// + baris "Sumber" yang ditambahkan sistem ke jawaban. Semua kegagalan ditangani dengan aman (tidak melempar error).

export interface LiveEnv {
  RATE_LIMIT_KV: KVNamespace;
  TAVILY_API_KEY?: string;
}

/** Data kartu visual yang dikirim ke aplikasi (dirender native di layar LN AI). */
export interface WeatherCardData {
  type: "weather";
  location: string;
  current: { temp: number; feels: number; humidity: number; wind: number; rain: number; emoji: string; text: string; time: string };
  days: { label: string; emoji: string; text: string; min: number; max: number; rain: number | null }[];
}
export interface NewsCardData {
  type: "news";
  title: string;
  items: { title: string; url: string; source: string; date: string | null; snippet: string }[];
}
export type LiveCard = WeatherCardData | NewsCardData;

export interface LiveContext {
  /** Blok teks untuk disisipkan ke pesan pengguna sebelum dikirim ke model. */
  block: string;
  /** Baris sumber yang ditambahkan sistem di akhir jawaban. */
  sourceLine: string;
  /** Kartu visual opsional (cuaca / berita) untuk ditampilkan di aplikasi. */
  card?: LiveCard;
}

export type LiveIntent =
  | { kind: "weather"; location: string | null }
  | { kind: "search"; news: boolean; query: string }
  | null;

const FETCH_TIMEOUT_MS = 6000;
const WEATHER_CACHE_SEC = 600; // 10 menit
const SEARCH_CACHE_SEC = 300; // 5 menit

// ---------- Deteksi maksud ----------
const WEATHER_RE = /\b(cuaca|weather|prakiraan|ramalan cuaca|suhu udara|hujan tidak|akan hujan|bakal hujan|turun hujan)\b/i;
const NEWS_RE = /\b(berita|news|headline|kabar terbaru|kabar terkini)\b/i;
const SEARCH_RE = new RegExp(
  "\\b(" +
    [
      "terbaru", "terkini", "hari ini", "sekarang", "saat ini", "latest", "current", "today", "update",
      "harga", "kurs", "ihsg", "saham", "emas", "bitcoin", "btc", "ethereum", "eth", "crypto", "kripto", "dolar", "usd",
      "skor", "klasemen", "hasil pertandingan", "jadwal", "trending", "viral", "presiden saat ini", "gubernur saat ini"
    ].join("|") +
    ")\\b",
  "i"
);

const LOCATION_STOP = new Set([
  "hari", "besok", "lusa", "sekarang", "nanti", "malam", "pagi", "siang", "sore", "minggu", "saat", "ini", "itu",
  "apakah", "apa", "ya", "dong", "gimana", "bagaimana", "today", "tomorrow", "now", "tonight", "right", "this",
  "di", "in", "untuk", "for", "sini", "sana", "mana", "sekitar", "daerah", "yang", "kah", "akan", "bakal", "tidak", "nggak", "gak", "kapan", "jam"
]);
const LOCATION_END = "(?=\\s+(?:hari|besok|lusa|sekarang|nanti|malam|pagi|siang|sore|minggu|saat|apakah|apa|ya|dong|gimana|bagaimana|akan|bakal|today|tomorrow|now|tonight|right|this|kah)\\b|[?.!,;]|$)";

export function extractLocation(text: string): string | null {
  const patterns = [
    new RegExp(`\\b(?:di|in|untuk|for|kota|wilayah)\\s+([\\p{L}][\\p{L}\\s.'-]{1,40}?)${LOCATION_END}`, "iu"),
    new RegExp(`\\b(?:cuaca|weather|prakiraan|suhu)\\s+(?:kota\\s+)?([\\p{L}][\\p{L}\\s.'-]{1,40}?)${LOCATION_END}`, "iu")
  ];
  for (const re of patterns) {
    const m = text.match(re);
    if (!m) continue;
    const candidate = m[1].trim().replace(/\s+/g, " ");
    const first = candidate.split(" ")[0].toLowerCase();
    if (candidate.length < 2 || LOCATION_STOP.has(first)) continue;
    return candidate;
  }
  return null;
}

export function detectIntent(text: string): LiveIntent {
  const t = text.trim();
  if (!t) return null;
  if (WEATHER_RE.test(t)) return { kind: "weather", location: extractLocation(t) };
  if (NEWS_RE.test(t)) return { kind: "search", news: true, query: t.slice(0, 200) };
  if (SEARCH_RE.test(t)) return { kind: "search", news: false, query: t.slice(0, 200) };
  return null;
}

// ---------- Util ----------
async function fetchJson(url: string, init?: RequestInit): Promise<any> {
  const res = await fetch(url, { ...init, signal: AbortSignal.timeout(FETCH_TIMEOUT_MS) });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.json();
}

async function shortHash(text: string): Promise<string> {
  const data = new TextEncoder().encode(text);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return Array.from(new Uint8Array(digest)).slice(0, 8).map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function cached(
  kv: KVNamespace,
  key: string,
  ttlSec: number,
  load: () => Promise<LiveContext | null>
): Promise<LiveContext | null> {
  try {
    const hit = await kv.get(key);
    if (hit) return JSON.parse(hit) as LiveContext;
  } catch { /* cache rusak -> abaikan */ }
  const fresh = await load();
  if (fresh) {
    try { await kv.put(key, JSON.stringify(fresh), { expirationTtl: Math.max(60, ttlSec) }); } catch { /* abaikan */ }
  }
  return fresh;
}

/** Bersihkan teks dari luar: buang tag HTML dan cegah penutupan blok data lebih awal. */
function clean(text: unknown, max: number): string {
  return String(text ?? "")
    .replace(/<[^>]*>/g, "")
    .replace(/&quot;/g, '"').replace(/&amp;/g, "&").replace(/&#x27;|&#39;/g, "'").replace(/&lt;/g, "<").replace(/&gt;/g, ">")
    .replace(/[<>]/g, "")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, max);
}

function nowWib(): string {
  return new Date().toLocaleString("id-ID", {
    timeZone: "Asia/Jakarta", weekday: "long", day: "numeric", month: "short", year: "numeric",
    hour: "2-digit", minute: "2-digit", hour12: false
  }).replace(/\./g, ":") + " WIB";
}

function wrap(kind: string, source: string, body: string): string {
  return `<data_terbaru jenis="${kind}" diambil="${nowWib()}" sumber="${source}">\n${body}\n</data_terbaru>`;
}

// ---------- Cuaca (Open-Meteo) ----------
const WMO: Record<number, string> = {
  0: "Cerah", 1: "Cerah berawan", 2: "Berawan sebagian", 3: "Mendung", 45: "Berkabut", 48: "Berkabut tebal",
  51: "Gerimis ringan", 53: "Gerimis", 55: "Gerimis lebat", 56: "Gerimis beku", 57: "Gerimis beku lebat",
  61: "Hujan ringan", 63: "Hujan sedang", 65: "Hujan lebat", 66: "Hujan beku", 67: "Hujan beku lebat",
  71: "Salju ringan", 73: "Salju", 75: "Salju lebat", 77: "Butiran salju",
  80: "Hujan lokal ringan", 81: "Hujan lokal sedang", 82: "Hujan lokal lebat", 85: "Hujan salju ringan", 86: "Hujan salju lebat",
  95: "Badai petir", 96: "Badai petir dan hujan es", 99: "Badai petir dan hujan es lebat"
};
const WMO_EMOJI: Record<number, string> = {
  0: "☀️", 1: "🌤️", 2: "⛅", 3: "☁️", 45: "🌫️", 48: "🌫️",
  51: "🌦️", 53: "🌦️", 55: "🌧️", 56: "🌧️", 57: "🌧️",
  61: "🌦️", 63: "🌧️", 65: "🌧️", 66: "🌧️", 67: "🌧️",
  71: "🌨️", 73: "🌨️", 75: "❄️", 77: "🌨️",
  80: "🌦️", 81: "🌧️", 82: "⛈️", 85: "🌨️", 86: "❄️",
  95: "⛈️", 96: "⛈️", 99: "⛈️"
};
const wmoText = (code: unknown) => WMO[Number(code)] ?? "Tidak diketahui";
const wmoEmoji = (code: unknown) => WMO_EMOJI[Number(code)] ?? "🌡️";
/** Kondisi cuaca dengan emoji di depan, mis. "⛅ Berawan sebagian". */
const wmo = (code: unknown) => `${wmoEmoji(code)} ${wmoText(code)}`;

function dayLabel(iso: string): string {
  const d = new Date(`${iso}T00:00:00Z`);
  return d.toLocaleDateString("id-ID", { timeZone: "UTC", weekday: "long", day: "numeric", month: "short" });
}

async function loadWeather(location: string): Promise<LiveContext | null> {
  const geo = await fetchJson(
    `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(location)}&count=1&language=id&format=json`
  );
  const place = geo?.results?.[0];
  if (!place) {
    return {
      block: wrap("cuaca", "Open-Meteo", `Lokasi "${clean(location, 60)}" tidak ditemukan. Minta pengguna menyebutkan nama kota yang lebih jelas.`),
      sourceLine: ""
    };
  }
  const f = await fetchJson(
    `https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}` +
      `&current=temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m` +
      `&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max` +
      `&timezone=auto&forecast_days=3`
  );
  const cur = f?.current;
  const daily = f?.daily;
  if (!cur || !daily?.time) return null;

  const name = [place.name, place.admin1, place.country].filter(Boolean).map((s: string) => clean(s, 60)).join(", ");
  const lines: string[] = [`Lokasi: ${name}`];
  lines.push(
    `Sekarang (waktu setempat ${String(cur.time).slice(11, 16)}): ${wmo(cur.weather_code)}, 🌡️ ${Math.round(cur.temperature_2m)}°C ` +
      `(terasa ${Math.round(cur.apparent_temperature)}°C), 💧 kelembapan ${Math.round(cur.relative_humidity_2m)}%, ` +
      `💨 angin ${Math.round(cur.wind_speed_10m)} km/jam, ☔ curah hujan ${cur.precipitation} mm`
  );
  lines.push("Prakiraan:");
  for (let i = 0; i < daily.time.length; i++) {
    lines.push(
      `- ${dayLabel(daily.time[i])}: ${wmo(daily.weather_code[i])}, ${Math.round(daily.temperature_2m_min[i])}–${Math.round(daily.temperature_2m_max[i])}°C, ` +
        `☔ peluang hujan ${daily.precipitation_probability_max?.[i] ?? "?"}%`
    );
  }
  const card: WeatherCardData = {
    type: "weather",
    location: name,
    current: {
      temp: Math.round(cur.temperature_2m), feels: Math.round(cur.apparent_temperature),
      humidity: Math.round(cur.relative_humidity_2m), wind: Math.round(cur.wind_speed_10m),
      rain: Number(cur.precipitation) || 0, emoji: wmoEmoji(cur.weather_code), text: wmoText(cur.weather_code),
      time: String(cur.time).slice(11, 16)
    },
    days: daily.time.map((t: string, i: number) => ({
      label: dayLabel(t), emoji: wmoEmoji(daily.weather_code[i]), text: wmoText(daily.weather_code[i]),
      min: Math.round(daily.temperature_2m_min[i]), max: Math.round(daily.temperature_2m_max[i]),
      rain: daily.precipitation_probability_max?.[i] ?? null
    }))
  };
  return { block: wrap("cuaca", "Open-Meteo", lines.join("\n")), sourceLine: "Sumber: Open-Meteo", card };
}

async function getWeather(env: LiveEnv, location: string | null): Promise<LiveContext | null> {
  if (!location) {
    return {
      block: wrap("cuaca", "sistem", "Lokasi tidak disebutkan. Tanyakan kota yang dimaksud pengguna; jangan menebak lokasi atau cuacanya."),
      sourceLine: ""
    };
  }
  const key = `live:w:${await shortHash(location.toLowerCase())}`;
  return cached(env.RATE_LIMIT_KV, key, WEATHER_CACHE_SEC, () => loadWeather(location));
}

// ---------- Pencarian web / berita / keuangan (Tavily) ----------
const FINANCE_RE = /\b(harga|kurs|ihsg|saham|emas|bitcoin|btc|ethereum|eth|crypto|kripto|dolar|usd|indeks)\b/i;

async function loadSearch(env: LiveEnv, query: string, news: boolean): Promise<LiveContext | null> {
  const topic = news ? "news" : FINANCE_RE.test(query) ? "finance" : "general";
  const data = await fetchJson("https://api.tavily.com/search", {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${env.TAVILY_API_KEY ?? ""}` },
    body: JSON.stringify({
      query,
      topic,
      search_depth: "basic",
      max_results: 5,
      include_answer: false,
      ...(news ? { time_range: "week" } : {})
    })
  });
  const results: any[] = data?.results ?? [];
  if (!results.length) {
    return {
      block: wrap("pencarian", "Tavily", "Tidak ada hasil pencarian yang relevan. Katakan terus terang bahwa informasinya tidak ditemukan; jangan menebak."),
      sourceLine: ""
    };
  }
  const top = results.slice(0, 5);
  const body = top
    .map((r, i) => {
      const date = r.published_date;
      return `${i + 1}. ${clean(r.title, 140)}${date ? ` (${clean(date, 40)})` : ""}\n   ${clean(r.content, 400)}\n   ${clean(r.url, 200)}`;
    })
    .join("\n");
  const hosts = Array.from(new Set(top.map((r) => {
    try { return new URL(r.url).hostname.replace(/^www\./, ""); } catch { return ""; }
  }).filter(Boolean))).slice(0, 3);
  const kind = news ? "berita" : topic === "finance" ? "keuangan" : "pencarian";
  const items = top
    .filter((r) => /^https?:\/\//i.test(String(r.url ?? "")))
    .map((r) => {
      let source = "";
      try { source = new URL(r.url).hostname.replace(/^www\./, ""); } catch { /* abaikan */ }
      return {
        title: clean(r.title, 140), url: String(r.url).slice(0, 500), source,
        date: r.published_date ? clean(r.published_date, 40) : null, snippet: clean(r.content, 160)
      };
    });
  const card: NewsCardData | undefined = items.length
    ? { type: "news", title: news ? "Berita terbaru" : "Sumber terkait", items: items.slice(0, 4) }
    : undefined;
  return {
    block: wrap(kind, "Tavily", body),
    sourceLine: hosts.length ? `Sumber: ${hosts.join(", ")}` : "Sumber: Tavily",
    card
  };
}

async function getSearch(env: LiveEnv, query: string, news: boolean): Promise<LiveContext | null> {
  if (!env.TAVILY_API_KEY) return null; // belum dikonfigurasi -> jawab tanpa data live
  const key = `live:s:${news ? "n" : "w"}:${await shortHash(query.toLowerCase())}`;
  return cached(env.RATE_LIMIT_KV, key, SEARCH_CACHE_SEC, () => loadSearch(env, query, news));
}

// ---------- Pintu masuk ----------
/**
 * Ambil konteks real-time bila pertanyaan membutuhkannya. Mengembalikan null bila tidak perlu / gagal,
 * sehingga alur AI biasa tetap berjalan.
 */
export async function getLiveContext(env: LiveEnv, text: string): Promise<LiveContext | null> {
  const intent = detectIntent(text);
  if (!intent) return null;
  try {
    if (intent.kind === "weather") return await getWeather(env, intent.location);
    return await getSearch(env, intent.query, intent.news);
  } catch (error) {
    console.error("LN AI live data failed:", error instanceof Error ? error.message : "unknown");
    return {
      block: wrap("galat", "sistem", "Pengambilan data terbaru gagal. Katakan terus terang bahwa data real-time sedang tidak bisa diambil dan sarankan pengguna mencoba lagi; jangan menebak angkanya."),
      sourceLine: ""
    };
  }
}
