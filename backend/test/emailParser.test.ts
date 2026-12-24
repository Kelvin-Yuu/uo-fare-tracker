import { describe, expect, it } from "vitest";
import { parseEmailToDeal } from "../src/emailParser";

describe("emailParser", () => {
  it("parses HK Express promotional MIME email via ReadableStream", async () => {
    const rawMime = [
      "From: HK Express <news@hkexpress.com>",
      "To: deals@uo-radar.example.com",
      "Subject: HK Express Flash Sale: Tokyo & Osaka from HKD 198",
      "Date: Thu, 24 Dec 2026 10:00:00 +0800",
      "Content-Type: text/plain; charset=utf-8",
      "",
      "Book now with Promo Code: UOXMAS26 for flights to NRT and KIX.",
      "Travel period: 2027-01-10 to 2027-03-31.",
      "Details: https://www.hkexpress.com/zh-cn/plan/special-offers/xmas",
    ].join("\r\n");

    const stream = new ReadableStream<Uint8Array>({
      start(controller) {
        controller.enqueue(new TextEncoder().encode(rawMime));
        controller.close();
      },
    });

    const result = await parseEmailToDeal(stream, { nowEpochMs: 1735000000000 });
    expect(result.relevant).toBe(true);
    expect(result.deal).toBeDefined();
    expect(result.deal?.platform).toBe("email_forward");
    expect(result.deal?.category).toBe("promo_code");
    expect(result.deal?.minPriceHkd).toBe(198);
    expect(result.deal?.minPriceLabel).toBe("HKD 198");
    expect(result.deal?.promoCode).toBe("UOXMAS26");
    expect(result.deal?.destinationIatas).toEqual(["NRT", "KIX", "HND"]);
    expect(result.deal?.url).toBe(
      "https://www.hkexpress.com/zh-cn/plan/special-offers/xmas"
    );
    expect(result.deal?.travelWindowText).toContain("2027-01-10");
  });

  it("rejects non-HK Express emails", async () => {
    const rawMime = [
      "From: Random Store <promo@example.com>",
      "Subject: 50% off winter jackets",
      "Content-Type: text/plain; charset=utf-8",
      "",
      "Shop our winter collection today!",
    ].join("\r\n");

    const result = await parseEmailToDeal(rawMime);
    expect(result.relevant).toBe(false);
    expect(result.deal).toBeUndefined();
  });
});
