import { describe, expect, it } from "vitest";
import { handleHttpRequest } from "../src/index";
import { createTestEnv } from "./mockD1";

function authHeaders(token = "test-secret-token-123"): Record<string, string> {
  return { Authorization: `Bearer ${token}` };
}

describe("HTTP routes & locked contract", () => {
  it("GET /health is public and returns expected payload", async () => {
    const env = createTestEnv();
    const resp = await handleHttpRequest(
      new Request("https://cloud.example.com/health"),
      env
    );
    expect(resp.status).toBe(200);
    expect(await resp.json()).toEqual({
      ok: true,
      service: "uo-radar-cloud",
      version: "1.4.0",
    });
  });

  it("rejects unauthenticated /v1/* requests with 401", async () => {
    const env = createTestEnv();
    const resp = await handleHttpRequest(
      new Request("https://cloud.example.com/v1/deals"),
      env
    );
    expect(resp.status).toBe(401);
    expect(await resp.json()).toEqual({ ok: false, error: "Unauthorized" });
  });

  it("ingests deal, queries /v1/deals, and honors ETag / 304", async () => {
    const env = createTestEnv();

    const ingestResp = await handleHttpRequest(
      new Request("https://cloud.example.com/v1/ingest/deal", {
        method: "POST",
        headers: {
          ...authHeaders(),
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          title: "Osaka Flash Sale HKD 218",
          summary: "Fly HKG to KIX from HKD 218 one way",
          url: "https://www.hkexpress.com/zh-cn/plan/osaka",
          destinationIatas: ["KIX"],
        }),
      }),
      env
    );
    expect(ingestResp.status).toBe(200);
    const ingestJson = (await ingestResp.json()) as {
      ok: boolean;
      inserted: boolean;
      contentHash: string;
    };
    expect(ingestJson.ok).toBe(true);
    expect(ingestJson.inserted).toBe(true);
    expect(ingestJson.contentHash).toMatch(/^[a-f0-9]{64}$/);

    const dealsResp = await handleHttpRequest(
      new Request("https://cloud.example.com/v1/deals?includePartner=0&limit=50", {
        headers: authHeaders(),
      }),
      env
    );
    expect(dealsResp.status).toBe(200);
    const etag = dealsResp.headers.get("ETag");
    expect(etag).toBeTruthy();

    const dealsJson = (await dealsResp.json()) as {
      ok: boolean;
      updatedAtEpochMs: number;
      count: number;
      items: Array<Record<string, unknown>>;
    };
    expect(dealsJson.ok).toBe(true);
    expect(dealsJson.count).toBe(1);
    expect(dealsJson.items[0].title).toBe("Osaka Flash Sale HKD 218");
    expect(dealsJson.items[0].minPriceHkd).toBe(218);
    expect(dealsJson.items[0].destinationIatas).toEqual(["KIX"]);

    const notModifiedResp = await handleHttpRequest(
      new Request("https://cloud.example.com/v1/deals?includePartner=0&limit=50", {
        headers: {
          ...authHeaders(),
          "If-None-Match": etag!,
        },
      }),
      env
    );
    expect(notModifiedResp.status).toBe(304);
  });

  it("POST /v1/sync parses Sitecore pages and persists deals", async () => {
    const env = createTestEnv();
    const nextDataHtml = `<html><script id="__NEXT_DATA__" type="application/json">${JSON.stringify({
      props: {
        pageProps: {
          layoutData: {
            sitecore: {
              route: {
                placeholders: {
                  main: [
                    {
                      componentName: "ThreeColumnPickingContent",
                      fields: {
                        items: [
                          {
                            id: "fuk-1",
                            fields: {
                              title: "福冈优惠 HKD 168",
                              description: "前往 FUK 轻便飞",
                              cta: { value: { href: "/zh-cn/plan/fuk" } },
                            },
                          },
                        ],
                      },
                    },
                  ],
                },
              },
            },
          },
        },
      },
    })}</script></html>`;

    const mockFetch = async () =>
      new Response(nextDataHtml, {
        status: 200,
        headers: { "Content-Type": "text/html" },
      });

    const syncResp = await handleHttpRequest(
      new Request("https://cloud.example.com/v1/sync", {
        method: "POST",
        headers: authHeaders(),
      }),
      env,
      mockFetch as unknown as typeof fetch
    );
    expect(syncResp.status).toBe(200);
    expect(await syncResp.json()).toEqual({
      ok: true,
      sourcesChecked: 4,
      sourcesSucceeded: 4,
      newDeals: 1,
      updatedDeals: 0,
      errors: [],
    });
  });

  it("GET /v1/fares validates required query params and returns mocked fare", async () => {
    const env = createTestEnv({ SERP_API_KEY: "serp-test" });

    const badResp = await handleHttpRequest(
      new Request("https://cloud.example.com/v1/fares?origin=HKG", {
        headers: authHeaders(),
      }),
      env
    );
    expect(badResp.status).toBe(400);

    const mockFetch = async () =>
      new Response(
        JSON.stringify({
          best_flights: [
            {
              price: 950,
              flights: [{ flight_number: "UO 800" }],
            },
          ],
        }),
        { status: 200 }
      );

    const okResp = await handleHttpRequest(
      new Request(
        "https://cloud.example.com/v1/fares?origin=HKG&destination=OKA&tripType=one_way&departDate=2027-04-01&currency=HKD",
        { headers: authHeaders() }
      ),
      env,
      mockFetch as unknown as typeof fetch
    );
    expect(okResp.status).toBe(200);
    expect(await okResp.json()).toEqual({
      ok: true,
      priceMinor: 95000,
      price: 950,
      currency: "HKD",
      flightNumber: "UO800",
      departDate: "2027-04-01",
      returnDate: null,
      bookingUrl: null,
      provider: "serpapi",
      cached: false,
    });
  });
});
