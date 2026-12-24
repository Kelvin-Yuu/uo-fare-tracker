import { describe, expect, it, vi } from "vitest";
import {
  buildFareCacheKey,
  lookupFareWithCacheAndQuota,
  normalizeDestinationAirports,
} from "../src/fareProxy";
import { createTestEnv } from "./mockD1";

describe("fareProxy", () => {
  it("normalizes TYO, BKK_ALL, and flightNumber in cache keys", () => {
    expect(normalizeDestinationAirports("TYO")).toEqual(["NRT", "HND"]);
    expect(normalizeDestinationAirports("bkk_all")).toEqual(["BKK", "DMK"]);

    const key = buildFareCacheKey({
      origin: "hkg",
      destination: "TYO",
      tripType: "round_trip",
      departDate: "2027-02-01",
      returnDate: "2027-02-05",
      flightNumber: " uo 624 ",
      currency: "hkd",
    });
    expect(key).toBe(
      "v1:HKG:NRT,HND:round_trip:2027-02-01:2027-02-05:UO624:HKD"
    );
  });

  it("fetches from upstream SerpApi, caches in D1, and serves subsequent hit from cache", async () => {
    const env = createTestEnv({ SERP_API_KEY: "serp-test-key" });
    const mockFetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.includes("arrival_id=NRT")) {
        return new Response(
          JSON.stringify({
            search_metadata: {
              google_flights_url: "https://www.google.com/flights?nrt",
            },
            best_flights: [
              {
                price: 1280,
                flights: [{ flight_number: "UO 624" }],
              },
            ],
          }),
          { status: 200 }
        );
      }
      return new Response(JSON.stringify({ best_flights: [] }), { status: 200 });
    });

    const query = {
      origin: "HKG",
      destination: "TYO",
      tripType: "round_trip",
      departDate: "2027-02-01",
      returnDate: "2027-02-05",
      flightNumber: "UO624",
      currency: "HKD",
    };

    const first = await lookupFareWithCacheAndQuota(env, query, {
      fetchFn: mockFetch as unknown as typeof fetch,
      nowEpochMs: 1735000000000,
    });
    expect(first.status).toBe(200);
    if (first.status === 200) {
      expect(first.body.cached).toBe(false);
      expect(first.body.price).toBe(1280);
      expect(first.body.priceMinor).toBe(128000);
      expect(first.body.provider).toBe("serpapi");
      expect(first.body.flightNumber).toBe("UO624");
    }
    expect(mockFetch).toHaveBeenCalledTimes(2); // NRT + HND

    const second = await lookupFareWithCacheAndQuota(env, query, {
      fetchFn: mockFetch as unknown as typeof fetch,
      nowEpochMs: 1735000060000,
    });
    expect(second.status).toBe(200);
    if (second.status === 200) {
      expect(second.body.cached).toBe(true);
      expect(second.body.priceMinor).toBe(128000);
    }
    expect(mockFetch).toHaveBeenCalledTimes(2); // no extra upstream call
  });

  it("returns 429 when monthly quota limit is reached", async () => {
    const env = createTestEnv({
      SERP_API_KEY: "serp-test-key",
      MONTHLY_SERPAPI_LIMIT: "1",
    });

    const mockFetch = vi.fn(async () =>
      new Response(JSON.stringify({ best_flights: [] }), { status: 200 })
    );

    const query = {
      origin: "HKG",
      destination: "KIX",
      tripType: "one_way",
      departDate: "2027-03-01",
      returnDate: null,
      flightNumber: null,
      currency: "HKD",
    };

    const first = await lookupFareWithCacheAndQuota(env, query, {
      fetchFn: mockFetch as unknown as typeof fetch,
      nowEpochMs: 1735000000000,
    });
    expect(first.status).toBe(404);

    const second = await lookupFareWithCacheAndQuota(env, query, {
      fetchFn: mockFetch as unknown as typeof fetch,
      nowEpochMs: 1735000001000,
    });
    expect(second.status).toBe(429);
  });
});
