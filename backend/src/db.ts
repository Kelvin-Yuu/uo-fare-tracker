import type { DealItem, DealWireItem, FareQuery, FareSuccessResponse, SyncResult } from "./types";

interface DealRow {
  content_hash: string;
  platform: string;
  category: string;
  is_partner: number;
  title: string;
  summary: string;
  url: string;
  image_url: string | null;
  min_price_label: string | null;
  min_price_hkd: number | null;
  fare_tier_hint: string | null;
  promo_code: string | null;
  destination_iatas_json: string;
  sale_start_epoch_ms: number | null;
  sale_end_epoch_ms: number | null;
  travel_window_text: string | null;
  published_at_epoch_ms: number;
  updated_at_epoch_ms: number;
}

interface FareCacheRow {
  price_minor: number;
  price: number;
  currency: string;
  flight_number: string | null;
  depart_date: string;
  return_date: string | null;
  booking_url: string | null;
  provider: string;
  expires_at_epoch_ms: number;
}

function parseJsonStringArray(raw: string | null | undefined): string[] {
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed)
      ? parsed.filter((v): v is string => typeof v === "string")
      : [];
  } catch {
    return [];
  }
}

export async function upsertDeal(
  db: D1Database,
  deal: DealItem,
  nowEpochMs = Date.now()
): Promise<{ inserted: boolean; updated: boolean; contentHash: string }> {
  const existing = await db
    .prepare(
      "SELECT content_hash, title, summary, min_price_hkd, promo_code, sale_end_epoch_ms FROM cloud_deals WHERE content_hash = ?1"
    )
    .bind(deal.contentHash)
    .first<{
      content_hash: string;
      title: string;
      summary: string;
      min_price_hkd: number | null;
      promo_code: string | null;
      sale_end_epoch_ms: number | null;
    }>();

  const iatasJson = JSON.stringify(deal.destinationIatas);

  if (!existing) {
    await db
      .prepare(
        `INSERT INTO cloud_deals (
          content_hash, platform, category, is_partner, title, summary, url, image_url,
          min_price_label, min_price_hkd, fare_tier_hint, promo_code, destination_iatas_json,
          sale_start_epoch_ms, sale_end_epoch_ms, travel_window_text,
          published_at_epoch_ms, created_at_epoch_ms, updated_at_epoch_ms
        ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17, ?18, ?19)`
      )
      .bind(
        deal.contentHash,
        deal.platform,
        deal.category,
        deal.isPartner ? 1 : 0,
        deal.title,
        deal.summary,
        deal.url,
        deal.imageUrl,
        deal.minPriceLabel,
        deal.minPriceHkd,
        deal.fareTierHint,
        deal.promoCode,
        iatasJson,
        deal.saleStartEpochMs,
        deal.saleEndEpochMs,
        deal.travelWindowText,
        deal.publishedAtEpochMs,
        nowEpochMs,
        nowEpochMs
      )
      .run();

    return { inserted: true, updated: false, contentHash: deal.contentHash };
  }

  const changed =
    existing.title !== deal.title ||
    existing.summary !== deal.summary ||
    existing.min_price_hkd !== deal.minPriceHkd ||
    existing.promo_code !== deal.promoCode ||
    existing.sale_end_epoch_ms !== deal.saleEndEpochMs;

  if (!changed) {
    return { inserted: false, updated: false, contentHash: deal.contentHash };
  }

  await db
    .prepare(
      `UPDATE cloud_deals SET
        platform = ?2,
        category = ?3,
        is_partner = ?4,
        title = ?5,
        summary = ?6,
        url = ?7,
        image_url = ?8,
        min_price_label = ?9,
        min_price_hkd = ?10,
        fare_tier_hint = ?11,
        promo_code = ?12,
        destination_iatas_json = ?13,
        sale_start_epoch_ms = ?14,
        sale_end_epoch_ms = ?15,
        travel_window_text = ?16,
        updated_at_epoch_ms = ?17
      WHERE content_hash = ?1`
    )
    .bind(
      deal.contentHash,
      deal.platform,
      deal.category,
      deal.isPartner ? 1 : 0,
      deal.title,
      deal.summary,
      deal.url,
      deal.imageUrl,
      deal.minPriceLabel,
      deal.minPriceHkd,
      deal.fareTierHint,
      deal.promoCode,
      iatasJson,
      deal.saleStartEpochMs,
      deal.saleEndEpochMs,
      deal.travelWindowText,
      nowEpochMs
    )
    .run();

  return { inserted: false, updated: true, contentHash: deal.contentHash };
}

export async function queryDeals(
  db: D1Database,
  opts: { sinceEpochMs?: number | null; includePartner: boolean; limit: number }
): Promise<{ updatedAtEpochMs: number; items: DealWireItem[] }> {
  const safeLimit = Math.min(Math.max(Math.trunc(opts.limit), 1), 200);
  const since = opts.sinceEpochMs ?? 0;

  const sql = opts.includePartner
    ? `SELECT content_hash, platform, category, is_partner, title, summary, url, image_url,
              min_price_label, min_price_hkd, fare_tier_hint, promo_code, destination_iatas_json,
              sale_start_epoch_ms, sale_end_epoch_ms, travel_window_text,
              published_at_epoch_ms, updated_at_epoch_ms
       FROM cloud_deals
       WHERE updated_at_epoch_ms > ?1
       ORDER BY published_at_epoch_ms DESC, updated_at_epoch_ms DESC
       LIMIT ?2`
    : `SELECT content_hash, platform, category, is_partner, title, summary, url, image_url,
              min_price_label, min_price_hkd, fare_tier_hint, promo_code, destination_iatas_json,
              sale_start_epoch_ms, sale_end_epoch_ms, travel_window_text,
              published_at_epoch_ms, updated_at_epoch_ms
       FROM cloud_deals
       WHERE is_partner = 0 AND updated_at_epoch_ms > ?1
       ORDER BY published_at_epoch_ms DESC, updated_at_epoch_ms DESC
       LIMIT ?2`;

  const res = await db.prepare(sql).bind(since, safeLimit).all<DealRow>();
  const rows = res.results ?? [];

  let maxUpdated = 0;
  const items: DealWireItem[] = rows.map((row) => {
    if (row.updated_at_epoch_ms > maxUpdated) {
      maxUpdated = row.updated_at_epoch_ms;
    }
    return {
      contentHash: row.content_hash,
      platform: row.platform,
      category: row.category,
      title: row.title,
      summary: row.summary,
      url: row.url,
      imageUrl: row.image_url,
      minPriceLabel: row.min_price_label,
      minPriceHkd: row.min_price_hkd,
      fareTierHint: row.fare_tier_hint,
      promoCode: row.promo_code,
      destinationIatas: parseJsonStringArray(row.destination_iatas_json),
      saleStartEpochMs: row.sale_start_epoch_ms,
      saleEndEpochMs: row.sale_end_epoch_ms,
      travelWindowText: row.travel_window_text,
      publishedAtEpochMs: row.published_at_epoch_ms,
    };
  });

  return {
    updatedAtEpochMs: maxUpdated,
    items,
  };
}

export async function getCachedFare(
  db: D1Database,
  cacheKey: string,
  nowEpochMs = Date.now()
): Promise<FareSuccessResponse | null> {
  const row = await db
    .prepare(
      `SELECT price_minor, price, currency, flight_number, depart_date, return_date,
              booking_url, provider, expires_at_epoch_ms
       FROM cloud_fare_cache
       WHERE cache_key = ?1`
    )
    .bind(cacheKey)
    .first<FareCacheRow>();

  if (!row || row.expires_at_epoch_ms <= nowEpochMs) {
    return null;
  }

  return {
    ok: true,
    priceMinor: row.price_minor,
    price: row.price,
    currency: row.currency,
    flightNumber: row.flight_number,
    departDate: row.depart_date,
    returnDate: row.return_date,
    bookingUrl: row.booking_url,
    provider: row.provider,
    cached: true,
  };
}

export async function putCachedFare(
  db: D1Database,
  cacheKey: string,
  query: FareQuery,
  fare: FareSuccessResponse,
  ttlSeconds: number,
  nowEpochMs = Date.now()
): Promise<void> {
  const expiresAtEpochMs = nowEpochMs + Math.max(ttlSeconds, 60) * 1000;
  await db
    .prepare(
      `INSERT INTO cloud_fare_cache (
        cache_key, origin, destination, trip_type, depart_date, return_date,
        flight_number, currency, price_minor, price, booking_url, provider,
        fetched_at_epoch_ms, expires_at_epoch_ms
      ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14)
      ON CONFLICT(cache_key) DO UPDATE SET
        price_minor = excluded.price_minor,
        price = excluded.price,
        booking_url = excluded.booking_url,
        provider = excluded.provider,
        fetched_at_epoch_ms = excluded.fetched_at_epoch_ms,
        expires_at_epoch_ms = excluded.expires_at_epoch_ms`
    )
    .bind(
      cacheKey,
      query.origin,
      query.destination,
      query.tripType,
      query.departDate,
      query.returnDate,
      fare.flightNumber,
      fare.currency,
      fare.priceMinor,
      fare.price,
      fare.bookingUrl,
      fare.provider,
      nowEpochMs,
      expiresAtEpochMs
    )
    .run();
}

export async function getQuotaUsage(
  db: D1Database,
  provider: string,
  monthKey: string
): Promise<number> {
  const row = await db
    .prepare(
      "SELECT used_count FROM cloud_quota_ledger WHERE provider = ?1 AND month_key = ?2"
    )
    .bind(provider, monthKey)
    .first<{ used_count: number }>();
  return row?.used_count ?? 0;
}

export async function incrementQuotaUsage(
  db: D1Database,
  provider: string,
  monthKey: string,
  nowEpochMs = Date.now()
): Promise<void> {
  await db
    .prepare(
      `INSERT INTO cloud_quota_ledger (provider, month_key, used_count, updated_at_epoch_ms)
       VALUES (?1, ?2, 1, ?3)
       ON CONFLICT(provider, month_key) DO UPDATE SET
         used_count = cloud_quota_ledger.used_count + 1,
         updated_at_epoch_ms = excluded.updated_at_epoch_ms`
    )
    .bind(provider, monthKey, nowEpochMs)
    .run();
}

export async function recordSyncRun(
  db: D1Database,
  triggerType: string,
  startedAtEpochMs: number,
  result: SyncResult,
  finishedAtEpochMs = Date.now()
): Promise<void> {
  await db
    .prepare(
      `INSERT INTO cloud_sync_runs (
        trigger_type, started_at_epoch_ms, finished_at_epoch_ms,
        sources_checked, sources_succeeded, new_deals, updated_deals, errors_json
      ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)`
    )
    .bind(
      triggerType,
      startedAtEpochMs,
      finishedAtEpochMs,
      result.sourcesChecked,
      result.sourcesSucceeded,
      result.newDeals,
      result.updatedDeals,
      JSON.stringify(result.errors)
    )
    .run();
}
