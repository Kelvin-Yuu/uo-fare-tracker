import type { DealItem } from "./types";
import {
  extractDestinationIatas,
  extractFareTierHint,
  extractMinPrice,
  extractPromoCode,
  extractTravelWindowText,
  parseNullableDateEpochMs,
  sha256Hex,
  stripHtml,
} from "./utils";

export type SitecoreLocale = "zh-cn" | "zh-hk" | "en-us";

export interface SitecorePageInput {
  locale: SitecoreLocale;
  pageUrl: string;
  html: string;
}

const TARGET_COMPONENTS = new Set([
  "ThreeColumnPickingContent",
  "HeroBannerCarousel",
  "FaqSectionAccordion",
]);

const BLOCKED_URL_PATTERNS = [
  /facebook\.com/i,
  /instagram\.com/i,
  /youtube\.com/i,
  /youtu\.be/i,
  /twitter\.com/i,
  /\bx\.com\b/i,
  /linkedin\.com/i,
  /weibo\.com/i,
  /tiktok\.com/i,
  /weixin\.qq\.com/i,
  /wechat\.com/i,
  /socialmedia/i,
  /\/footer\b/i,
  /privacy-policy/i,
  /terms-and-conditions/i,
  /cookie-policy/i,
  /contact-us/i,
];

const DEFAULT_HK_EXPRESS_BASE = "https://www.hkexpress.com";

export function isBlockedSitecoreUrl(url: string): boolean {
  if (!url || url.startsWith("mailto:") || url.startsWith("tel:") || url === "#") {
    return true;
  }
  return BLOCKED_URL_PATTERNS.some((pattern) => pattern.test(url));
}

function normalizeUrl(rawUrl: string | null | undefined, pageUrl: string): string {
  if (!rawUrl || !rawUrl.trim()) {
    return pageUrl;
  }
  const trimmed = rawUrl.trim();
  if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
    return trimmed;
  }
  try {
    const base = new URL(pageUrl);
    return new URL(trimmed, base.origin).toString();
  } catch {
    return new URL(trimmed, DEFAULT_HK_EXPRESS_BASE).toString();
  }
}

export function extractNextDataJson(html: string): Record<string, unknown> | null {
  const match = html.match(
    /<script[^>]*id=["']__NEXT_DATA__["'][^>]*>([\s\S]*?)<\/script>/i
  );
  if (!match) {
    return null;
  }
  try {
    const parsed = JSON.parse(match[1]);
    return parsed && typeof parsed === "object"
      ? (parsed as Record<string, unknown>)
      : null;
  } catch {
    return null;
  }
}

function readFieldString(field: unknown): string {
  if (typeof field === "string") {
    return field;
  }
  if (field && typeof field === "object") {
    const obj = field as Record<string, unknown>;
    if (typeof obj.value === "string") {
      return obj.value;
    }
    if (obj.value && typeof obj.value === "object") {
      const val = obj.value as Record<string, unknown>;
      if (typeof val.href === "string") return val.href;
      if (typeof val.src === "string") return val.src;
      if (typeof val.text === "string") return val.text;
    }
    if (typeof obj.href === "string") return obj.href;
    if (typeof obj.src === "string") return obj.src;
  }
  return "";
}

function readLinkField(field: unknown): { href: string; text: string } {
  if (!field || typeof field !== "object") {
    return { href: typeof field === "string" ? field : "", text: "" };
  }
  const obj = field as Record<string, unknown>;
  const inner =
    obj.value && typeof obj.value === "object"
      ? (obj.value as Record<string, unknown>)
      : obj;
  return {
    href: typeof inner.href === "string" ? inner.href : "",
    text: typeof inner.text === "string" ? inner.text : "",
  };
}

function readImageField(field: unknown, pageUrl: string): string | null {
  const raw = readFieldString(field);
  if (!raw) {
    return null;
  }
  const resolved = normalizeUrl(raw, pageUrl);
  return isBlockedSitecoreUrl(resolved) ? null : resolved;
}

interface RawExtractedCard {
  componentName: string;
  title: string;
  summary: string;
  url: string;
  imageUrl: string | null;
  saleStartEpochMs: number | null;
  saleEndEpochMs: number | null;
  dedupeKey: string;
}

function buildCanonicalPathKey(url: string, fallbackTitle: string): string {
  try {
    const parsed = new URL(url);
    const pathWithoutLocale = parsed.pathname
      .replace(/^\/(zh-cn|zh-hk|en-us)(?=\/|$)/i, "")
      .replace(/\/+$/, "")
      .toLowerCase();
    if (pathWithoutLocale && pathWithoutLocale !== "/") {
      return `path:${pathWithoutLocale}`;
    }
  } catch {
    // ignore URL parse error
  }
  const normalizedTitle = fallbackTitle
    .toLowerCase()
    .replace(/\s+/g, " ")
    .trim();
  return `title:${normalizedTitle}`;
}

function extractCardsFromFields(
  componentName: string,
  fields: Record<string, unknown>,
  pageUrl: string
): RawExtractedCard[] {
  const results: RawExtractedCard[] = [];

  const nestedTabItems: unknown[] = [];
  if (Array.isArray(fields.tabs)) {
    for (const tab of fields.tabs) {
      if (tab && typeof tab === "object") {
        const tabFields = (tab as Record<string, unknown>).fields;
        if (tabFields && typeof tabFields === "object") {
          const items = (tabFields as Record<string, unknown>).items;
          if (Array.isArray(items)) {
            nestedTabItems.push(...items);
          }
        }
      }
    }
  }

  const candidateArrays = [
    fields.items,
    fields.Items,
    fields.slides,
    fields.banners,
    fields.columns,
    fields.cards,
    fields.faqItems,
    fields.accordions,
    nestedTabItems.length > 0 ? nestedTabItems : undefined,
  ].filter(Array.isArray) as unknown[][];

  const entries: Record<string, unknown>[] =
    candidateArrays.length > 0
      ? candidateArrays
          .flat()
          .filter(
            (item): item is Record<string, unknown> =>
              Boolean(item) && typeof item === "object"
          )
      : [fields];

  for (const entry of entries) {
    const f =
      entry.fields && typeof entry.fields === "object"
        ? (entry.fields as Record<string, unknown>)
        : entry;

    // Skip obvious footer/social entries by key or component metadata
    const componentHint = String(
      entry.templateName ?? entry.name ?? f.sectionType ?? ""
    );
    if (/social|footer/i.test(componentHint)) {
      continue;
    }

    const rawTitle =
      readFieldString(f.title) ||
      readFieldString(f.heading) ||
      readFieldString(f.question) ||
      readFieldString(f.headline);
    const rawSummary =
      readFieldString(f.description) ||
      readFieldString(f.summary) ||
      readFieldString(f.subTitle) ||
      readFieldString(f.subtitle) ||
      readFieldString(f.content) ||
      readFieldString(f.answer) ||
      readFieldString(f.body);

    const title = stripHtml(rawTitle);
    const summary = stripHtml(rawSummary) || title;

    if (!title) {
      continue;
    }

    const link = readLinkField(f.cta ?? f.link ?? f.ctaLink ?? f.url);
    if (componentName === "HeroBannerCarousel") {
      if (!link.href || /\/Archive\//i.test(link.href)) {
        continue;
      }
    }
    const resolvedUrl = normalizeUrl(link.href, pageUrl);
    if (isBlockedSitecoreUrl(resolvedUrl)) {
      continue;
    }

    const imageUrl = readImageField(
      f.image ?? f.mobileImage ?? f.desktopImage ?? f.bannerImage ?? f.thumbnail,
      pageUrl
    );
    const saleStartEpochMs = parseNullableDateEpochMs(
      readFieldString(f.saleStartDate ?? f.startDate ?? f.validFrom)
    );
    const saleEndEpochMs = parseNullableDateEpochMs(
      readFieldString(f.saleEndDate ?? f.endDate ?? f.validTo)
    );

    const itemId =
      typeof entry.id === "string" && entry.id.trim() ? entry.id.trim() : "";
    const dedupeKey = itemId
      ? `id:${itemId}`
      : componentName === "FaqSectionAccordion"
        ? `faq:${title.toLowerCase().replace(/\s+/g, " ").trim()}`
        : buildCanonicalPathKey(resolvedUrl, title);

    results.push({
      componentName,
      title,
      summary,
      url: resolvedUrl,
      imageUrl,
      saleStartEpochMs,
      saleEndEpochMs,
      dedupeKey,
    });
  }

  return results;
}

function collectComponents(
  node: unknown,
  pageUrl: string,
  out: RawExtractedCard[]
): void {
  if (!node || typeof node !== "object") {
    return;
  }
  if (Array.isArray(node)) {
    for (const item of node) {
      collectComponents(item, pageUrl, out);
    }
    return;
  }

  const obj = node as Record<string, unknown>;
  const componentName =
    typeof obj.componentName === "string" ? obj.componentName : "";

  if (
    TARGET_COMPONENTS.has(componentName) &&
    obj.fields &&
    typeof obj.fields === "object"
  ) {
    out.push(
      ...extractCardsFromFields(
        componentName,
        obj.fields as Record<string, unknown>,
        pageUrl
      )
    );
  }

  for (const [key, value] of Object.entries(obj)) {
    if (key === "fields" && TARGET_COMPONENTS.has(componentName)) {
      continue;
    }
    if (value && typeof value === "object") {
      collectComponents(value, pageUrl, out);
    }
  }
}

const LOCALE_PRIORITY: Record<SitecoreLocale, number> = {
  "zh-cn": 3,
  "zh-hk": 2,
  "en-us": 1,
};

const TRAVEL_ALERT_KEYWORDS = [
  "重要旅遊提示",
  "重要旅游提示",
  "重要出行",
  "出行通知",
  "旅遊提示",
  "旅游提示",
  "二號客運大樓",
  "二号客运大楼",
  "terminal 2",
  "外置充電器",
  "充电宝",
  "travel-alert",
  "travel alert",
  "航班變動",
  "航班变动",
];

const PARTNER_KEYWORDS = [
  "klook",
  "kkday",
  "agoda",
  "booking.com",
  "expedia",
  "trip.com",
  "chubb",
  "axa",
  "安盛",
  "安達保險",
  "安达保险",
  "旅遊保險",
  "旅游保险",
  "travel insurance",
  "insurance",
  "hsbc",
  "滙豐",
  "汇丰",
  "信用卡",
  "credit card",
  "租車",
  "租车",
  "機場快線",
  "机场快线",
  "跨境巴士",
  "接駁巴士",
  "昂坪",
  "ngong-ping",
  "merchandise",
  "限定商品",
  "food-and-drinks",
  "winter-menu",
  "baggage-worries",
  "行李无忧",
  "行李無憂",
];

const NEW_ROUTE_KEYWORDS = [
  "新航線",
  "新航线",
  "全新直飛",
  "全新直飞",
  "開通",
  "开通",
  "開航",
  "开航",
  "首航",
  "new route",
  "new destination",
  "inaugural",
];

function classifySitecoreCategory(
  componentName: string,
  title: string,
  summary: string,
  url: string
): "TRAVEL_ALERT" | "PARTNER_OTHER" | "NEW_ROUTE" | "FLASH_SALE" {
  const combined = `${title} ${summary} ${url}`.toLowerCase();
  if (
    componentName === "FaqSectionAccordion" ||
    TRAVEL_ALERT_KEYWORDS.some((kw) => combined.includes(kw))
  ) {
    return "TRAVEL_ALERT";
  }
  if (PARTNER_KEYWORDS.some((kw) => combined.includes(kw))) {
    return "PARTNER_OTHER";
  }
  if (NEW_ROUTE_KEYWORDS.some((kw) => combined.includes(kw))) {
    return "NEW_ROUTE";
  }
  return "FLASH_SALE";
}

export async function parseSitecorePages(
  pages: SitecorePageInput[],
  nowEpochMs = Date.now()
): Promise<DealItem[]> {
  const bestByDedupeKey = new Map<
    string,
    { priority: number; card: RawExtractedCard; locale: SitecoreLocale }
  >();

  for (const page of pages) {
    const nextData = extractNextDataJson(page.html);
    if (!nextData) {
      continue;
    }
    const cards: RawExtractedCard[] = [];
    collectComponents(nextData, page.pageUrl, cards);

    const priority = LOCALE_PRIORITY[page.locale] ?? 0;
    for (const card of cards) {
      const existing = bestByDedupeKey.get(card.dedupeKey);
      if (!existing || priority > existing.priority) {
        bestByDedupeKey.set(card.dedupeKey, {
          priority,
          card,
          locale: page.locale,
        });
      }
    }
  }

  const deals: DealItem[] = [];
  for (const { card } of bestByDedupeKey.values()) {
    const combinedText = `${card.title} ${card.summary}`;
    const { minPriceHkd, minPriceLabel } = extractMinPrice(combinedText);
    const promoCode = extractPromoCode(combinedText);
    const fareTierHint = extractFareTierHint(combinedText);
    const destinationIatas = extractDestinationIatas(combinedText);
    const travelWindowText = extractTravelWindowText(combinedText);
    const category = classifySitecoreCategory(
      card.componentName,
      card.title,
      card.summary,
      card.url
    );

    const contentHash = await sha256Hex(
      `hkexpress_sitecore|${card.dedupeKey}|${card.title}|${card.url}`
    );

    deals.push({
      contentHash,
      platform: "WEBSITE",
      category,
      isPartner: category === "PARTNER_OTHER",
      title: card.title,
      summary: card.summary,
      url: card.url,
      imageUrl: card.imageUrl,
      minPriceLabel,
      minPriceHkd,
      fareTierHint,
      promoCode,
      destinationIatas,
      saleStartEpochMs: card.saleStartEpochMs,
      saleEndEpochMs: card.saleEndEpochMs,
      travelWindowText,
      publishedAtEpochMs: nowEpochMs,
    });
  }

  return deals;
}
