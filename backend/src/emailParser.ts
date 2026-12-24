import PostalMime from "postal-mime";
import type { DealItem } from "./types";
import {
  extractDestinationIatas,
  extractFareTierHint,
  extractMinPrice,
  extractPromoCode,
  extractTravelWindowText,
  sha256Hex,
  stripHtml,
} from "./utils";

export interface EmailParseResult {
  relevant: boolean;
  reason?: string;
  deal?: DealItem;
}

const HK_EXPRESS_RELEVANCE_REGEX =
  /hk\s*express|hkexpress|香港快[運运]|uobooking|\bUO\d{2,4}\b/i;

function extractFirstValidHttpUrl(text: string): string | null {
  const matches = text.match(/https?:\/\/[^\s"'<>()]+/gi) ?? [];
  for (const raw of matches) {
    const cleaned = raw.replace(/[.,;!?]+$/, "");
    if (
      /facebook\.com|instagram\.com|youtube\.com|twitter\.com|\bx\.com\b|linkedin\.com|unsubscribe/i.test(
        cleaned
      )
    ) {
      continue;
    }
    if (/hkexpress\.com/i.test(cleaned)) {
      return cleaned;
    }
  }
  for (const raw of matches) {
    const cleaned = raw.replace(/[.,;!?]+$/, "");
    if (
      !/facebook\.com|instagram\.com|youtube\.com|twitter\.com|\bx\.com\b|linkedin\.com|unsubscribe/i.test(
        cleaned
      )
    ) {
      return cleaned;
    }
  }
  return null;
}

export async function parseEmailToDeal(
  rawInput: ArrayBuffer | Uint8Array | string | ReadableStream<Uint8Array>,
  options: { nowEpochMs?: number; sourceUrl?: string } = {}
): Promise<EmailParseResult> {
  const nowEpochMs = options.nowEpochMs ?? Date.now();
  const buffer =
    rawInput instanceof ArrayBuffer
      ? rawInput
      : rawInput instanceof Uint8Array
        ? rawInput
        : typeof rawInput === "string"
          ? new TextEncoder().encode(rawInput)
          : await new Response(rawInput).arrayBuffer();

  const parser = new PostalMime();
  const parsed = await parser.parse(buffer);

  const fromAddress = parsed.from?.address ?? "";
  const fromName = parsed.from?.name ?? "";
  const subject = (parsed.subject ?? "").trim();
  const plainText = (parsed.text ?? "").trim();
  const htmlText = stripHtml(parsed.html);
  const bodyText = plainText || htmlText;

  const combinedForRelevance = `${fromName} ${fromAddress} ${subject} ${bodyText}`;
  if (!HK_EXPRESS_RELEVANCE_REGEX.test(combinedForRelevance)) {
    return {
      relevant: false,
      reason: "Email does not appear to be related to HK Express",
    };
  }

  const title = subject || "HK Express Email Offer";
  const summarySource = bodyText.replace(/\s+/g, " ").trim();
  const summary =
    summarySource.length > 400
      ? `${summarySource.slice(0, 397)}...`
      : summarySource || title;

  const combinedText = `${title} ${summarySource}`;
  const { minPriceHkd, minPriceLabel } = extractMinPrice(combinedText);
  const promoCode = extractPromoCode(combinedText);
  const fareTierHint = extractFareTierHint(combinedText);
  const destinationIatas = extractDestinationIatas(combinedText);
  const travelWindowText = extractTravelWindowText(combinedText);

  const url =
    extractFirstValidHttpUrl(`${parsed.html ?? ""} ${plainText}`) ??
    options.sourceUrl ??
    "https://www.hkexpress.com/zh-cn/offers";

  const category = promoCode
    ? "promo_code"
    : minPriceHkd !== null
      ? "fare_sale"
      : "travel_notice";

  const publishedAtEpochMs = parsed.date
    ? Date.parse(parsed.date) || nowEpochMs
    : nowEpochMs;

  const contentHash = await sha256Hex(
    `email_forward|${title.toLowerCase()}|${promoCode ?? ""}|${minPriceHkd ?? ""}|${url}`
  );

  return {
    relevant: true,
    deal: {
      contentHash,
      platform: "email_forward",
      category,
      isPartner: false,
      title,
      summary,
      url,
      imageUrl: null,
      minPriceLabel,
      minPriceHkd,
      fareTierHint,
      promoCode,
      destinationIatas,
      saleStartEpochMs: null,
      saleEndEpochMs: null,
      travelWindowText,
      publishedAtEpochMs,
    },
  };
}
