import { isAuthorizedRequest, unauthorizedResponse } from "./auth";
import { queryDeals, recordSyncRun, upsertDeal } from "./db";
import { parseEmailToDeal } from "./emailParser";
import { lookupFareWithCacheAndQuota } from "./fareProxy";
import { parseSitecorePages, type SitecorePageInput } from "./sitecoreParser";
import type { DealItem, DealsResponse, FareQuery, SyncResult } from "./types";
import {
  extractDestinationIatas,
  extractFareTierHint,
  extractMinPrice,
  extractPromoCode,
  extractTravelWindowText,
  getEnvSecret,
  jsonResponse,
  parseNullableDateEpochMs,
  sha256Hex,
  stripHtml,
} from "./utils";

const SERVICE_NAME = "uo-radar-cloud";
const SERVICE_VERSION = "1.4.0";

const SITECORE_SOURCES: Array<{ locale: "zh-cn" | "zh-hk"; url: string }> = [
  {
    locale: "zh-cn",
    url: "https://www.hkexpress.com/zh-cn/offers",
  },
  {
    locale: "zh-cn",
    url: "https://www.hkexpress.com/zh-cn",
  },
  {
    locale: "zh-hk",
    url: "https://www.hkexpress.com/zh-hk/offers",
  },
  {
    locale: "zh-cn",
    url: "https://www.hkexpress.com/zh-cn/plan-your-trip/travel-alerts",
  },
];

function logJson(
  level: "info" | "warn" | "error",
  event: string,
  fields: Record<string, unknown> = {}
): void {
  const payload = {
    ts: new Date().toISOString(),
    level,
    service: SERVICE_NAME,
    event,
    ...fields,
  };
  if (level === "error") {
    console.error(JSON.stringify(payload));
  } else if (level === "warn") {
    console.warn(JSON.stringify(payload));
  } else {
    console.log(JSON.stringify(payload));
  }
}

export async function syncSitecoreDeals(
  env: Env,
  triggerType: "manual" | "cron" = "manual",
  fetchFn: typeof fetch = fetch
): Promise<SyncResult> {
  const startedAt = Date.now();
  const pages: SitecorePageInput[] = [];
  const errors: string[] = [];
  let sourcesSucceeded = 0;

  for (const source of SITECORE_SOURCES) {
    try {
      const resp = await fetchFn(source.url, {
        redirect: "follow",
        headers: {
          "User-Agent": "UoFareTracker/1.4 (Android; Cloud Companion)",
          Accept: "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
          "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
        },
      });
      if (!resp.ok) {
        errors.push(`${source.locale}: HTTP ${resp.status}`);
        continue;
      }
      const html = await resp.text();
      pages.push({ locale: source.locale, pageUrl: source.url, html });
      sourcesSucceeded++;
    } catch (err) {
      errors.push(
        `${source.locale}: ${err instanceof Error ? err.message : String(err)}`
      );
    }
  }

  let newDeals = 0;
  let updatedDeals = 0;
  if (pages.length > 0) {
    const deals = await parseSitecorePages(pages, startedAt);
    for (const deal of deals) {
      const outcome = await upsertDeal(env.DB, deal, startedAt);
      if (outcome.inserted) newDeals++;
      if (outcome.updated) updatedDeals++;
    }
  }

  const result: SyncResult = {
    ok: true,
    sourcesChecked: SITECORE_SOURCES.length,
    sourcesSucceeded,
    newDeals,
    updatedDeals,
    errors,
  };

  await recordSyncRun(env.DB, triggerType, startedAt, result, Date.now());
  logJson("info", "sync_completed", {
    triggerType,
    sourcesChecked: result.sourcesChecked,
    sourcesSucceeded: result.sourcesSucceeded,
    newDeals,
    updatedDeals,
    errorCount: errors.length,
  });

  return result;
}

function etagMatches(ifNoneMatch: string | null, etag: string): boolean {
  if (!ifNoneMatch) return false;
  return ifNoneMatch
    .split(",")
    .map((part) => part.trim().replace(/^W\//, ""))
    .some((part) => part === "*" || part === etag.replace(/^W\//, ""));
}

async function handleGetDeals(request: Request, env: Env): Promise<Response> {
  const url = new URL(request.url);
  const sinceParam = url.searchParams.get("since");
  const includePartnerParam = url.searchParams.get("includePartner");
  const limitParam = url.searchParams.get("limit");

  const sinceEpochMs = sinceParam ? Number.parseInt(sinceParam, 10) : 0;
  const includePartner =
    includePartnerParam === "1" || includePartnerParam === "true";
  const limit = limitParam ? Number.parseInt(limitParam, 10) || 50 : 50;

  const { updatedAtEpochMs, items } = await queryDeals(env.DB, {
    sinceEpochMs: Number.isFinite(sinceEpochMs) ? sinceEpochMs : 0,
    includePartner,
    limit,
  });

  const body: DealsResponse = {
    ok: true,
    updatedAtEpochMs,
    count: items.length,
    items,
  };
  const serialized = JSON.stringify(body);
  const etag = `"${await sha256Hex(serialized)}"`;

  if (etagMatches(request.headers.get("If-None-Match"), etag)) {
    return new Response(null, {
      status: 304,
      headers: {
        ETag: etag,
        "Cache-Control": "private, max-age=60",
      },
    });
  }

  return new Response(serialized, {
    status: 200,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ETag: etag,
      "Cache-Control": "private, max-age=60",
    },
  });
}

async function handleGetFares(
  request: Request,
  env: Env,
  fetchFn: typeof fetch
): Promise<Response> {
  const url = new URL(request.url);
  const origin = url.searchParams.get("origin")?.trim().toUpperCase() ?? "";
  const destination =
    url.searchParams.get("destination")?.trim().toUpperCase() ?? "";
  const departDate = url.searchParams.get("departDate")?.trim() ?? "";

  if (!origin || !destination || !departDate) {
    return jsonResponse(
      {
        ok: false,
        error: "Missing required parameters: origin, destination, departDate",
      },
      400
    );
  }

  const query: FareQuery = {
    origin,
    destination,
    tripType: url.searchParams.get("tripType")?.trim() || "round_trip",
    departDate,
    returnDate: url.searchParams.get("returnDate")?.trim() || null,
    flightNumber: url.searchParams.get("flightNumber")?.trim() || null,
    currency: url.searchParams.get("currency")?.trim().toUpperCase() || "HKD",
  };

  const outcome = await lookupFareWithCacheAndQuota(env, query, { fetchFn });
  return jsonResponse(outcome.body, outcome.status);
}

async function handleIngestDeal(request: Request, env: Env): Promise<Response> {
  let payload: Record<string, unknown>;
  try {
    payload = (await request.json()) as Record<string, unknown>;
  } catch {
    return jsonResponse({ ok: false, error: "Invalid JSON body" }, 400);
  }

  const title = stripHtml(typeof payload.title === "string" ? payload.title : "");
  const url = typeof payload.url === "string" ? payload.url.trim() : "";
  if (!title || !url) {
    return jsonResponse(
      { ok: false, error: "Missing required fields: title, url" },
      400
    );
  }

  const now = Date.now();
  const summary =
    stripHtml(typeof payload.summary === "string" ? payload.summary : "") ||
    title;
  const combinedText = `${title} ${summary}`;
  const extractedPrice = extractMinPrice(combinedText);

  const minPriceHkd =
    typeof payload.minPriceHkd === "number" && Number.isFinite(payload.minPriceHkd)
      ? Math.trunc(payload.minPriceHkd)
      : extractedPrice.minPriceHkd;
  const minPriceLabel =
    typeof payload.minPriceLabel === "string" && payload.minPriceLabel.trim()
      ? payload.minPriceLabel.trim()
      : minPriceHkd !== null
        ? `HKD ${minPriceHkd}`
        : extractedPrice.minPriceLabel;

  const destinationIatas = Array.isArray(payload.destinationIatas)
    ? payload.destinationIatas.filter((v): v is string => typeof v === "string")
    : extractDestinationIatas(combinedText);

  const contentHash =
    typeof payload.contentHash === "string" && payload.contentHash.trim()
      ? payload.contentHash.trim()
      : await sha256Hex(`manual_ingest|${title}|${url}`);

  const platform =
    typeof payload.platform === "string" && payload.platform.trim()
      ? payload.platform.trim()
      : "WEBSITE";
  const category =
    typeof payload.category === "string" && payload.category.trim()
      ? payload.category.trim()
      : "FLASH_SALE";

  const deal: DealItem = {
    contentHash,
    platform,
    category,
    isPartner: Boolean(payload.isPartner) || category === "PARTNER_OTHER",
    title,
    summary,
    url,
    imageUrl: typeof payload.imageUrl === "string" ? payload.imageUrl : null,
    minPriceLabel,
    minPriceHkd,
    fareTierHint:
      typeof payload.fareTierHint === "string"
        ? payload.fareTierHint
        : extractFareTierHint(combinedText),
    promoCode:
      typeof payload.promoCode === "string"
        ? payload.promoCode
        : extractPromoCode(combinedText),
    destinationIatas,
    saleStartEpochMs: parseNullableDateEpochMs(
      payload.saleStartEpochMs as string | number | null | undefined
    ),
    saleEndEpochMs: parseNullableDateEpochMs(
      payload.saleEndEpochMs as string | number | null | undefined
    ),
    travelWindowText:
      typeof payload.travelWindowText === "string"
        ? payload.travelWindowText
        : extractTravelWindowText(combinedText),
    publishedAtEpochMs:
      parseNullableDateEpochMs(
        payload.publishedAtEpochMs as string | number | null | undefined
      ) ?? now,
  };

  const outcome = await upsertDeal(env.DB, deal, now);
  return jsonResponse({
    ok: true,
    inserted: outcome.inserted || outcome.updated,
    contentHash: outcome.contentHash,
  });
}

async function handleIngestEmail(request: Request, env: Env): Promise<Response> {
  const contentType = request.headers.get("Content-Type") ?? "";
  let rawMime: ArrayBuffer | string;

  if (contentType.includes("application/json")) {
    let body: Record<string, unknown>;
    try {
      body = (await request.json()) as Record<string, unknown>;
    } catch {
      return jsonResponse({ ok: false, error: "Invalid JSON body" }, 400);
    }
    if (typeof body.raw === "string" && body.raw.trim()) {
      rawMime = body.raw;
    } else {
      const from = typeof body.from === "string" ? body.from : "news@hkexpress.com";
      const subject = typeof body.subject === "string" ? body.subject : "";
      const text = typeof body.text === "string" ? body.text : "";
      rawMime = `From: ${from}\r\nSubject: ${subject}\r\nContent-Type: text/plain; charset=utf-8\r\n\r\n${text}`;
    }
  } else {
    rawMime = await request.arrayBuffer();
  }

  const parsed = await parseEmailToDeal(rawMime);
  if (!parsed.relevant || !parsed.deal) {
    return jsonResponse(
      { ok: false, error: parsed.reason ?? "Irrelevant email" },
      422
    );
  }

  const outcome = await upsertDeal(env.DB, parsed.deal);
  return jsonResponse({
    ok: true,
    inserted: outcome.inserted || outcome.updated,
    contentHash: outcome.contentHash,
  });
}

export async function handleHttpRequest(
  request: Request,
  env: Env,
  fetchFn: typeof fetch = fetch
): Promise<Response> {
  const url = new URL(request.url);
  const path = url.pathname;
  const method = request.method.toUpperCase();

  if (method === "GET" && path === "/health") {
    return jsonResponse({
      ok: true,
      service: SERVICE_NAME,
      version: SERVICE_VERSION,
    });
  }

  if (path.startsWith("/v1/")) {
    const authorized = await isAuthorizedRequest(
      request,
      getEnvSecret(env, "API_BEARER_TOKEN")
    );
    if (!authorized) {
      logJson("warn", "unauthorized_request", { method, path });
      return unauthorizedResponse();
    }
  }

  try {
    if (method === "GET" && path === "/v1/deals") {
      return await handleGetDeals(request, env);
    }
    if (method === "POST" && path === "/v1/sync") {
      const result = await syncSitecoreDeals(env, "manual", fetchFn);
      return jsonResponse(result);
    }
    if (method === "GET" && path === "/v1/fares") {
      return await handleGetFares(request, env, fetchFn);
    }
    if (method === "POST" && path === "/v1/ingest/deal") {
      return await handleIngestDeal(request, env);
    }
    if (method === "POST" && path === "/v1/ingest/email") {
      return await handleIngestEmail(request, env);
    }

    return jsonResponse({ ok: false, error: "Not Found" }, 404);
  } catch (err) {
    logJson("error", "unhandled_http_error", {
      method,
      path,
      error: err instanceof Error ? err.message : String(err),
    });
    return jsonResponse({ ok: false, error: "Internal Server Error" }, 500);
  }
}

export default {
  async fetch(request, env, _ctx) {
    return handleHttpRequest(request, env);
  },

  async scheduled(_controller, env, ctx) {
    ctx.waitUntil(syncSitecoreDeals(env, "cron"));
  },

  async email(message, env, _ctx) {
    const allowlistRaw = getEnvSecret(env, "ALLOWED_FORWARD_EMAIL");
    if (allowlistRaw && allowlistRaw.trim()) {
      const allowed = allowlistRaw
        .split(",")
        .map((s) => s.trim().toLowerCase())
        .filter(Boolean);
      if (
        allowed.length > 0 &&
        !allowed.includes(message.from.trim().toLowerCase())
      ) {
        logJson("warn", "email_rejected_sender", { from: message.from });
        message.setReject("Sender not in ALLOWED_FORWARD_EMAIL allowlist");
        return;
      }
    }

    const rawBuffer = await new Response(message.raw).arrayBuffer();
    const parsed = await parseEmailToDeal(rawBuffer);
    if (!parsed.relevant || !parsed.deal) {
      logJson("info", "email_ignored_irrelevant", {
        from: message.from,
        reason: parsed.reason,
      });
      return;
    }

    const outcome = await upsertDeal(env.DB, parsed.deal);
    logJson("info", "email_ingested", {
      from: message.from,
      contentHash: outcome.contentHash,
      inserted: outcome.inserted,
      updated: outcome.updated,
    });
  },
} satisfies ExportedHandler<Env>;
