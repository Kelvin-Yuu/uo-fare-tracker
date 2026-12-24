import { getCachedFare, getQuotaUsage, incrementQuotaUsage, putCachedFare } from "./db";
import type { FareQuery, FareSuccessResponse } from "./types";
import { getEnvSecret } from "./utils";

const DESTINATION_ALIASES: Record<string, string[]> = {
  TYO: ["NRT", "HND"],
  BKK_ALL: ["BKK", "DMK"],
};

export function normalizeDestinationAirports(destination: string): string[] {
  const upper = destination.trim().toUpperCase();
  if (DESTINATION_ALIASES[upper]) {
    return DESTINATION_ALIASES[upper];
  }
  return upper
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
}

export function normalizeFlightNumber(
  flightNumber: string | null | undefined
): string | null {
  if (!flightNumber) return null;
  const normalized = flightNumber.trim().toUpperCase().replace(/\s+/g, "");
  return normalized.length > 0 ? normalized : null;
}

export function buildFareCacheKey(query: FareQuery): string {
  const origin = query.origin.trim().toUpperCase();
  const airports = normalizeDestinationAirports(query.destination).join(",");
  const tripType = query.tripType.trim().toLowerCase() || "round_trip";
  const departDate = query.departDate.trim();
  const returnDate = query.returnDate?.trim() || "OW";
  const flight = normalizeFlightNumber(query.flightNumber) ?? "ANY";
  const currency = query.currency.trim().toUpperCase() || "HKD";
  return `v1:${origin}:${airports}:${tripType}:${departDate}:${returnDate}:${flight}:${currency}`;
}

export function getUtcMonthKey(nowEpochMs = Date.now()): string {
  const d = new Date(nowEpochMs);
  const year = d.getUTCFullYear();
  const month = String(d.getUTCMonth() + 1).padStart(2, "0");
  return `${year}-${month}`;
}

interface FlightCandidate {
  price: number;
  flightNumber: string | null;
  bookingUrl: string | null;
}

interface GoogleFlightsLeg {
  flight_number?: string;
  airline?: string;
}

interface GoogleFlightsOption {
  price?: number;
  flights?: GoogleFlightsLeg[];
  booking_token?: string;
}

function pickBestGoogleFlightsCandidate(
  payload: Record<string, unknown>,
  targetFlightNumber: string | null
): FlightCandidate | null {
  const best = Array.isArray(payload.best_flights)
    ? (payload.best_flights as GoogleFlightsOption[])
    : [];
  const other = Array.isArray(payload.other_flights)
    ? (payload.other_flights as GoogleFlightsOption[])
    : [];
  const all = [...best, ...other];

  const meta =
    payload.search_metadata && typeof payload.search_metadata === "object"
      ? (payload.search_metadata as Record<string, unknown>)
      : null;
  const fallbackUrl =
    meta && typeof meta.google_flights_url === "string"
      ? meta.google_flights_url
      : null;

  let chosen: FlightCandidate | null = null;
  for (const option of all) {
    if (typeof option.price !== "number" || !Number.isFinite(option.price) || option.price <= 0) {
      continue;
    }
    const legs = Array.isArray(option.flights) ? option.flights : [];
    const legNumbers = legs
      .map((leg) => normalizeFlightNumber(leg.flight_number))
      .filter((v): v is string => v !== null);

    if (targetFlightNumber) {
      const matchesFlight = legNumbers.some((fn) => fn === targetFlightNumber);
      if (!matchesFlight) continue;
    }

    const firstFlight = legNumbers[0] ?? targetFlightNumber;
    if (!chosen || option.price < chosen.price) {
      chosen = {
        price: option.price,
        flightNumber: firstFlight,
        bookingUrl: fallbackUrl,
      };
    }
  }
  return chosen;
}

async function fetchFromSerpApi(
  apiKey: string,
  query: FareQuery,
  destAirport: string,
  fetchFn: typeof fetch
): Promise<FlightCandidate | null> {
  const params = new URLSearchParams({
    engine: "google_flights",
    api_key: apiKey,
    departure_id: query.origin.toUpperCase(),
    arrival_id: destAirport,
    outbound_date: query.departDate,
    currency: query.currency.toUpperCase(),
    type: query.returnDate ? "1" : "2",
  });
  if (query.returnDate) {
    params.set("return_date", query.returnDate);
  }
  const resp = await fetchFn(`https://serpapi.com/search.json?${params.toString()}`);
  if (!resp.ok) {
    return null;
  }
  const data = (await resp.json()) as Record<string, unknown>;
  return pickBestGoogleFlightsCandidate(
    data,
    normalizeFlightNumber(query.flightNumber)
  );
}

async function fetchFromSearchApi(
  apiKey: string,
  query: FareQuery,
  destAirport: string,
  fetchFn: typeof fetch
): Promise<FlightCandidate | null> {
  const params = new URLSearchParams({
    engine: "google_flights",
    api_key: apiKey,
    departure_id: query.origin.toUpperCase(),
    arrival_id: destAirport,
    outbound_date: query.departDate,
    currency: query.currency.toUpperCase(),
    flight_type: query.returnDate ? "round_trip" : "one_way",
  });
  if (query.returnDate) {
    params.set("return_date", query.returnDate);
  }
  const resp = await fetchFn(
    `https://www.searchapi.io/api/v1/search?${params.toString()}`
  );
  if (!resp.ok) {
    return null;
  }
  const data = (await resp.json()) as Record<string, unknown>;
  return pickBestGoogleFlightsCandidate(
    data,
    normalizeFlightNumber(query.flightNumber)
  );
}

async function fetchFromTravelpayouts(
  token: string,
  query: FareQuery,
  destAirport: string,
  fetchFn: typeof fetch
): Promise<FlightCandidate | null> {
  const params = new URLSearchParams({
    origin: query.origin.toUpperCase(),
    destination: destAirport,
    departure_at: query.departDate,
    currency: query.currency.toLowerCase(),
    sorting: "price",
    limit: "10",
  });
  if (query.returnDate) {
    params.set("return_at", query.returnDate);
  }
  const resp = await fetchFn(
    `https://api.travelpayouts.com/aviasales/v3/prices_for_dates?${params.toString()}`,
    {
      headers: { "X-Access-Token": token },
    }
  );
  if (!resp.ok) {
    return null;
  }
  const payload = (await resp.json()) as {
    data?: Array<{
      price?: number;
      airline?: string;
      flight_number?: string;
      link?: string;
    }>;
  };
  const targetFlight = normalizeFlightNumber(query.flightNumber);
  let best: FlightCandidate | null = null;
  for (const item of payload.data ?? []) {
    if (typeof item.price !== "number" || item.price <= 0) continue;
    const fn = item.flight_number
      ? normalizeFlightNumber(`${item.airline ?? ""}${item.flight_number}`)
      : null;
    if (targetFlight && fn !== targetFlight) continue;
    if (!best || item.price < best.price) {
      best = {
        price: item.price,
        flightNumber: fn ?? targetFlight,
        bookingUrl: item.link ? `https://www.aviasales.com${item.link}` : null,
      };
    }
  }
  return best;
}

export type FareLookupOutcome =
  | { status: 200; body: FareSuccessResponse }
  | { status: 404 | 429; body: { ok: false; error: string } };

export async function lookupFareWithCacheAndQuota(
  env: Env,
  query: FareQuery,
  options: { fetchFn?: typeof fetch; nowEpochMs?: number } = {}
): Promise<FareLookupOutcome> {
  const fetchFn = options.fetchFn ?? fetch;
  const nowEpochMs = options.nowEpochMs ?? Date.now();
  const cacheKey = buildFareCacheKey(query);

  const cached = await getCachedFare(env.DB, cacheKey, nowEpochMs);
  if (cached) {
    return { status: 200, body: cached };
  }

  const monthKey = getUtcMonthKey(nowEpochMs);
  const serpLimit = Number.parseInt(env.MONTHLY_SERPAPI_LIMIT || "220", 10) || 220;
  const searchApiLimit =
    Number.parseInt(env.MONTHLY_SEARCHAPI_LIMIT || "90", 10) || 90;
  const ttlSeconds =
    Number.parseInt(env.FARE_CACHE_TTL_SECONDS || "10800", 10) || 10800;

  const serpApiKey = getEnvSecret(env, "SERP_API_KEY")?.trim();
  const searchApiKey = getEnvSecret(env, "SEARCH_API_KEY")?.trim();
  const travelpayoutsToken = getEnvSecret(env, "TRAVELPAYOUTS_TOKEN")?.trim();

  const providers: Array<{
    name: string;
    configured: boolean;
    limit: number | null;
    fetcher: (destAirport: string) => Promise<FlightCandidate | null>;
  }> = [
    {
      name: "serpapi",
      configured: Boolean(serpApiKey),
      limit: serpLimit,
      fetcher: (dest) =>
        fetchFromSerpApi(serpApiKey!, query, dest, fetchFn),
    },
    {
      name: "searchapi",
      configured: Boolean(searchApiKey),
      limit: searchApiLimit,
      fetcher: (dest) =>
        fetchFromSearchApi(searchApiKey!, query, dest, fetchFn),
    },
    {
      name: "travelpayouts",
      configured: Boolean(travelpayoutsToken),
      limit: null,
      fetcher: (dest) =>
        fetchFromTravelpayouts(
          travelpayoutsToken!,
          query,
          dest,
          fetchFn
        ),
    },
  ];

  const configuredProviders = providers.filter((p) => p.configured);
  if (configuredProviders.length === 0) {
    return {
      status: 404,
      body: { ok: false, error: "No fare providers configured" },
    };
  }

  const destAirports = normalizeDestinationAirports(query.destination);
  const destJoined = destAirports.join(",");
  let quotaBlockedCount = 0;

  for (const provider of configuredProviders) {
    if (provider.limit !== null) {
      const used = await getQuotaUsage(env.DB, provider.name, monthKey);
      if (used >= provider.limit) {
        quotaBlockedCount++;
        continue;
      }
    }

    let bestCandidate: FlightCandidate | null = null;
    for (const airport of destAirports) {
      const candidate = await provider.fetcher(airport);
      if (candidate && (!bestCandidate || candidate.price < bestCandidate.price)) {
        bestCandidate = candidate;
      }
    }

    await incrementQuotaUsage(env.DB, provider.name, monthKey, nowEpochMs);

    if (bestCandidate) {
      const price = Math.round(bestCandidate.price * 100) / 100;
      const priceMinor = Math.round(price * 100);
      const response: FareSuccessResponse = {
        ok: true,
        priceMinor,
        price,
        currency: query.currency.toUpperCase(),
        flightNumber:
          bestCandidate.flightNumber ?? normalizeFlightNumber(query.flightNumber),
        departDate: query.departDate,
        returnDate: query.returnDate,
        bookingUrl: bestCandidate.bookingUrl,
        provider: provider.name,
        cached: false,
      };
      await putCachedFare(
        env.DB,
        cacheKey,
        { ...query, destination: destJoined },
        response,
        ttlSeconds,
        nowEpochMs
      );
      return { status: 200, body: response };
    }
  }

  if (quotaBlockedCount === configuredProviders.length) {
    return {
      status: 429,
      body: { ok: false, error: "Monthly fare lookup quota exceeded" },
    };
  }

  return {
    status: 404,
    body: { ok: false, error: "No matching fare found" },
  };
}
