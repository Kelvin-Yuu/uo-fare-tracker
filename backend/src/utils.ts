/**
 * Shared text, hashing, date, price, and IATA extraction utilities.
 */

const HK_EXPRESS_DESTINATION_IATAS = new Set([
  "HKG",
  "NRT",
  "HND",
  "KIX",
  "FUK",
  "NGO",
  "OKA",
  "CTS",
  "TAK",
  "HIJ",
  "SDJ",
  "FSZ",
  "ISG",
  "MMY",
  "ICN",
  "PUS",
  "CJU",
  "TPE",
  "RMQ",
  "KHH",
  "BKK",
  "DMK",
  "CNX",
  "HKT",
  "DAD",
  "HAN",
  "SGN",
  "PQC",
  "MNL",
  "CRK",
  "KUL",
  "PEN",
  "SIN",
  "PKX",
  "NGB",
  "SYX",
  "JJN",
  "WNZ",
  "YIW",
  "CZX",
  "CGQ",
  "FOC",
  "HAK",
]);

const CITY_OR_KEYWORD_TO_IATAS: Array<[RegExp, string[]]> = [
  [/\b(?:tokyo|東京|东京)\b/i, ["NRT", "HND"]],
  [/\b(?:narita|成田)\b/i, ["NRT"]],
  [/\b(?:haneda|羽田)\b/i, ["HND"]],
  [/\b(?:osaka|kansai|大阪|關西|关西)\b/i, ["KIX"]],
  [/\b(?:fukuoka|福岡|福冈)\b/i, ["FUK"]],
  [/\b(?:nagoya|名古屋)\b/i, ["NGO"]],
  [/\b(?:okinawa|naha|沖繩|冲绳|那霸)\b/i, ["OKA"]],
  [/\b(?:sapporo|chitose|札幌|新千歲|新千岁)\b/i, ["CTS"]],
  [/\b(?:takamatsu|高松)\b/i, ["TAK"]],
  [/\b(?:hiroshima|廣島|广岛)\b/i, ["HIJ"]],
  [/\b(?:sendai|仙台)\b/i, ["SDJ"]],
  [/\b(?:shizuoka|靜岡|静冈)\b/i, ["FSZ"]],
  [/\b(?:ishigaki|石垣)\b/i, ["ISG"]],
  [/\b(?:miyako|宮古|宫古)\b/i, ["MMY"]],
  [/\b(?:seoul|incheon|首爾|首尔|仁川)\b/i, ["ICN"]],
  [/\b(?:busan|釜山)\b/i, ["PUS"]],
  [/\b(?:jeju|濟州|济州)\b/i, ["CJU"]],
  [/\b(?:taipei|台北|臺北)\b/i, ["TPE"]],
  [/\b(?:taichung|台中|臺中)\b/i, ["RMQ"]],
  [/\b(?:kaohsiung|高雄)\b/i, ["KHH"]],
  [/\b(?:bangkok|曼谷)\b/i, ["BKK", "DMK"]],
  [/\b(?:chiang\s*mai|清邁|清迈)\b/i, ["CNX"]],
  [/\b(?:phuket|布吉|普吉)\b/i, ["HKT"]],
  [/\b(?:da\s*nang|danang|峴港|岘港)\b/i, ["DAD"]],
  [/\b(?:hanoi|河內|河内)\b/i, ["HAN"]],
  [/\b(?:ho\s*chi\s*minh|saigon|胡志明)\b/i, ["SGN"]],
  [/\b(?:phu\s*quoc|富國島|富国岛)\b/i, ["PQC"]],
  [/\b(?:manila|馬尼拉|马尼拉)\b/i, ["MNL"]],
  [/\b(?:clark|克拉克)\b/i, ["CRK"]],
  [/\b(?:kuala\s*lumpur|吉隆坡)\b/i, ["KUL"]],
  [/\b(?:penang|檳城|槟城)\b/i, ["PEN"]],
  [/\b(?:beijing|daxing|北京|大興|大兴)\b/i, ["PKX"]],
  [/\b(?:ningbo|寧波|宁波)\b/i, ["NGB"]],
  [/\b(?:sanya|三亞|三亚)\b/i, ["SYX"]],
];

export async function sha256Hex(input: string): Promise<string> {
  const bytes = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

export function stripHtml(raw: string | null | undefined): string {
  if (!raw) {
    return "";
  }
  return raw
    .replace(/<script[\s\S]*?<\/script>/gi, " ")
    .replace(/<style[\s\S]*?<\/style>/gi, " ")
    .replace(/<[^>]+>/g, " ")
    .replace(/&nbsp;/gi, " ")
    .replace(/&amp;/gi, "&")
    .replace(/&lt;/gi, "<")
    .replace(/&gt;/gi, ">")
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/\s+/g, " ")
    .trim();
}

export function parseNullableDateEpochMs(
  raw: string | number | null | undefined
): number | null {
  if (raw === null || raw === undefined) {
    return null;
  }
  if (typeof raw === "number") {
    return Number.isFinite(raw) && raw > 0 ? Math.trunc(raw) : null;
  }
  const trimmed = raw.trim();
  if (!trimmed || trimmed.startsWith("0001-01-01")) {
    return null;
  }
  const parsed = Date.parse(trimmed);
  if (!Number.isFinite(parsed) || parsed <= 0) {
    return null;
  }
  return parsed;
}

export function extractMinPrice(text: string): {
  minPriceHkd: number | null;
  minPriceLabel: string | null;
} {
  const patterns = [
    /(?:HKD|HK\$|港幣|港币)\s*([0-9][0-9,]{0,6})/i,
    /\$\s*([0-9][0-9,]{0,6})\s*(?:起|up|one[- ]way|單程|单程)?/i,
    /([0-9][0-9,]{1,6})\s*(?:HKD|港元|港幣|港币)/i,
  ];
  for (const regex of patterns) {
    const match = text.match(regex);
    if (match) {
      const value = Number.parseInt(match[1].replace(/,/g, ""), 10);
      if (Number.isFinite(value) && value > 0 && value <= 50000) {
        return {
          minPriceHkd: value,
          minPriceLabel: `HKD ${value}`,
        };
      }
    }
  }
  return { minPriceHkd: null, minPriceLabel: null };
}

export function extractPromoCode(text: string): string | null {
  const match = text.match(
    /(?:promo\s*code|voucher\s*code|優惠碼|优惠码|折扣碼|折扣码|code)\s*[:：]?\s*([A-Z0-9]{4,16})/i
  );
  if (!match) {
    return null;
  }
  const candidate = match[1].toUpperCase();
  if (candidate === "HTTP" || candidate === "HTTPS" || candidate === "HKD") {
    return null;
  }
  return candidate;
}

export function extractFareTierHint(text: string): string | null {
  if (/ultra\s*lite/i.test(text)) return "Ultra Lite";
  if (/essential/i.test(text)) return "Essential";
  if (/\bmax\b/i.test(text)) return "Max";
  if (/\blite\b|輕便飛|轻便飞/i.test(text)) return "Lite";
  return null;
}

export function extractDestinationIatas(text: string): string[] {
  const found = new Set<string>();
  const codeMatches = text.match(/\b[A-Z]{3}\b/g) ?? [];
  for (const code of codeMatches) {
    if (code !== "HKG" && HK_EXPRESS_DESTINATION_IATAS.has(code)) {
      found.add(code);
    }
  }
  for (const [regex, iatas] of CITY_OR_KEYWORD_TO_IATAS) {
    if (regex.test(text)) {
      for (const iata of iatas) {
        found.add(iata);
      }
    }
  }
  return Array.from(found);
}

export function extractTravelWindowText(text: string): string | null {
  const match = text.match(
    /(?:travel\s*(?:period|window|dates?)|出發日期|出发日期|旅遊日期|旅游日期)\s*[:：]?\s*([^\n\r.;。；]{4,80})/i
  );
  return match ? match[1].trim() : null;
}

export function getEnvSecret(env: Env, key: string): string | undefined {
  const val = (env as unknown as Record<string, unknown>)[key];
  return typeof val === "string" ? val : undefined;
}

export function jsonResponse(
  body: unknown,
  status = 200,
  extraHeaders: Record<string, string> = {}
): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...extraHeaders,
    },
  });
}
