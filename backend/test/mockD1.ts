/**
 * Lightweight in-memory D1Database mock for Vitest route & persistence tests.
 */

interface DealRecord {
  id: number;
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
  created_at_epoch_ms: number;
  updated_at_epoch_ms: number;
}

interface FareCacheRecord {
  cache_key: string;
  origin: string;
  destination: string;
  trip_type: string;
  depart_date: string;
  return_date: string | null;
  flight_number: string | null;
  currency: string;
  price_minor: number;
  price: number;
  booking_url: string | null;
  provider: string;
  fetched_at_epoch_ms: number;
  expires_at_epoch_ms: number;
}

export class MockD1Database {
  public deals: DealRecord[] = [];
  public fareCache = new Map<string, FareCacheRecord>();
  public quotaLedger = new Map<string, { used_count: number; updated_at_epoch_ms: number }>();
  public syncRuns: Array<Record<string, unknown>> = [];
  private nextDealId = 1;

  prepare(sql: string) {
    const db = this;
    const normalizedSql = sql.replace(/\s+/g, " ").trim();

    const createStatement = (params: unknown[] = []) => ({
      bind(...bound: unknown[]) {
        return createStatement(bound);
      },
      async first<T = unknown>(): Promise<T | null> {
        const rows = await this.all<T>();
        return rows.results[0] ?? null;
      },
      async all<T = unknown>(): Promise<{ results: T[]; success: boolean }> {
        if (normalizedSql.startsWith("SELECT content_hash, title, summary")) {
          const hash = params[0] as string;
          const found = db.deals.find((d) => d.content_hash === hash);
          return { results: (found ? [found] : []) as T[], success: true };
        }

        if (normalizedSql.includes("FROM cloud_deals")) {
          const hasPartnerFilter = normalizedSql.includes("is_partner = 0");
          const since = (params[0] as number) ?? 0;
          const limit = (params[1] as number) ?? 50;
          const filtered = db.deals
            .filter(
              (d) =>
                (!hasPartnerFilter || d.is_partner === 0) &&
                d.updated_at_epoch_ms > since
            )
            .sort(
              (a, b) =>
                b.published_at_epoch_ms - a.published_at_epoch_ms ||
                b.updated_at_epoch_ms - a.updated_at_epoch_ms
            )
            .slice(0, limit);
          return { results: filtered as T[], success: true };
        }

        if (normalizedSql.includes("FROM cloud_fare_cache")) {
          const key = params[0] as string;
          const row = db.fareCache.get(key);
          return { results: (row ? [row] : []) as T[], success: true };
        }

        if (normalizedSql.includes("FROM cloud_quota_ledger")) {
          const provider = params[0] as string;
          const monthKey = params[1] as string;
          const row = db.quotaLedger.get(`${provider}:${monthKey}`);
          return {
            results: (row ? [{ used_count: row.used_count }] : []) as T[],
            success: true,
          };
        }

        return { results: [], success: true };
      },
      async run(): Promise<{ success: boolean }> {
        if (normalizedSql.startsWith("INSERT INTO cloud_deals")) {
          db.deals.push({
            id: db.nextDealId++,
            content_hash: params[0] as string,
            platform: params[1] as string,
            category: params[2] as string,
            is_partner: params[3] as number,
            title: params[4] as string,
            summary: params[5] as string,
            url: params[6] as string,
            image_url: (params[7] as string | null) ?? null,
            min_price_label: (params[8] as string | null) ?? null,
            min_price_hkd: (params[9] as number | null) ?? null,
            fare_tier_hint: (params[10] as string | null) ?? null,
            promo_code: (params[11] as string | null) ?? null,
            destination_iatas_json: (params[12] as string) ?? "[]",
            sale_start_epoch_ms: (params[13] as number | null) ?? null,
            sale_end_epoch_ms: (params[14] as number | null) ?? null,
            travel_window_text: (params[15] as string | null) ?? null,
            published_at_epoch_ms: params[16] as number,
            created_at_epoch_ms: params[17] as number,
            updated_at_epoch_ms: params[18] as number,
          });
          return { success: true };
        }

        if (normalizedSql.startsWith("UPDATE cloud_deals")) {
          const hash = params[0] as string;
          const target = db.deals.find((d) => d.content_hash === hash);
          if (target) {
            target.platform = params[1] as string;
            target.category = params[2] as string;
            target.is_partner = params[3] as number;
            target.title = params[4] as string;
            target.summary = params[5] as string;
            target.url = params[6] as string;
            target.image_url = (params[7] as string | null) ?? null;
            target.min_price_label = (params[8] as string | null) ?? null;
            target.min_price_hkd = (params[9] as number | null) ?? null;
            target.fare_tier_hint = (params[10] as string | null) ?? null;
            target.promo_code = (params[11] as string | null) ?? null;
            target.destination_iatas_json = (params[12] as string) ?? "[]";
            target.sale_start_epoch_ms = (params[13] as number | null) ?? null;
            target.sale_end_epoch_ms = (params[14] as number | null) ?? null;
            target.travel_window_text = (params[15] as string | null) ?? null;
            target.updated_at_epoch_ms = params[16] as number;
          }
          return { success: true };
        }

        if (normalizedSql.startsWith("INSERT INTO cloud_fare_cache")) {
          const record: FareCacheRecord = {
            cache_key: params[0] as string,
            origin: params[1] as string,
            destination: params[2] as string,
            trip_type: params[3] as string,
            depart_date: params[4] as string,
            return_date: (params[5] as string | null) ?? null,
            flight_number: (params[6] as string | null) ?? null,
            currency: params[7] as string,
            price_minor: params[8] as number,
            price: params[9] as number,
            booking_url: (params[10] as string | null) ?? null,
            provider: params[11] as string,
            fetched_at_epoch_ms: params[12] as number,
            expires_at_epoch_ms: params[13] as number,
          };
          db.fareCache.set(record.cache_key, record);
          return { success: true };
        }

        if (normalizedSql.startsWith("INSERT INTO cloud_quota_ledger")) {
          const key = `${params[0]}:${params[1]}`;
          const existing = db.quotaLedger.get(key);
          db.quotaLedger.set(key, {
            used_count: (existing?.used_count ?? 0) + 1,
            updated_at_epoch_ms: params[2] as number,
          });
          return { success: true };
        }

        if (normalizedSql.startsWith("INSERT INTO cloud_sync_runs")) {
          db.syncRuns.push({
            trigger_type: params[0],
            started_at_epoch_ms: params[1],
            finished_at_epoch_ms: params[2],
            sources_checked: params[3],
            sources_succeeded: params[4],
            new_deals: params[5],
            updated_deals: params[6],
            errors_json: params[7],
          });
          return { success: true };
        }

        return { success: true };
      },
    });

    return createStatement();
  }
}

export function createTestEnv(overrides: Record<string, unknown> = {}): Env {
  const db = new MockD1Database();
  return {
    DB: db as unknown as D1Database,
    FARE_CACHE_TTL_SECONDS: "10800",
    MONTHLY_SERPAPI_LIMIT: "220",
    MONTHLY_SEARCHAPI_LIMIT: "90",
    API_BEARER_TOKEN: "test-secret-token-123",
    ...overrides,
  } as unknown as Env;
}
