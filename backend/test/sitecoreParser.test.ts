import { describe, expect, it } from "vitest";
import { parseSitecorePages } from "../src/sitecoreParser";

function wrapNextData(route: unknown): string {
  const payload = {
    props: {
      pageProps: {
        layoutData: {
          sitecore: {
            route,
          },
        },
      },
    },
  };
  return `<!doctype html><html><body><script id="__NEXT_DATA__" type="application/json">${JSON.stringify(payload)}</script></body></html>`;
}

describe("sitecoreParser", () => {
  it("parses ThreeColumnPickingContent, HeroBannerCarousel, and FaqSectionAccordion, strips HTML, nulls 0001-01-01, blocks social/footer, and prefers zh-cn", async () => {
    const zhHkHtml = wrapNextData({
      placeholders: {
        main: [
          {
            componentName: "HeroBannerCarousel",
            fields: {
              items: [
                {
                  id: "offer-tokyo-1",
                  fields: {
                    title: "<p>東京限時優惠 <b>HKD 188</b> 起</p>",
                    description: "<div>暢遊成田 NRT / 羽田 HND &amp; 輕便飛</div>",
                    cta: { value: { href: "/zh-hk/plan/tokyo-sale" } },
                    startDate: { value: "2026-12-20T00:00:00Z" },
                    endDate: { value: "0001-01-01T00:00:00Z" },
                  },
                },
              ],
            },
          },
          {
            componentName: "ThreeColumnPickingContent",
            fields: {
              items: [
                {
                  id: "social-fb",
                  fields: {
                    title: "Follow us on Facebook",
                    cta: { value: { href: "https://www.facebook.com/HKExpress" } },
                  },
                },
              ],
            },
          },
        ],
      },
    });

    const zhCnHtml = wrapNextData({
      placeholders: {
        main: [
          {
            componentName: "HeroBannerCarousel",
            fields: {
              items: [
                {
                  id: "offer-tokyo-1",
                  fields: {
                    title: "<p>东京限时优惠 <b>HKD 188</b> 起</p>",
                    description:
                      "<div>畅游成田 NRT / 羽田 HND，优惠码: UOWINTER</div>",
                    cta: { value: { href: "/zh-cn/plan/tokyo-sale" } },
                    startDate: { value: "2026-12-20T00:00:00Z" },
                    endDate: { value: "0001-01-01T00:00:00Z" },
                  },
                },
              ],
            },
          },
          {
            componentName: "FaqSectionAccordion",
            fields: {
              items: [
                {
                  id: "faq-baggage",
                  fields: {
                    question: "曼谷航线 Ultra Lite 票价说明",
                    answer: "<p>适用于 BKK / DMK，HKD 128 起。</p>",
                    cta: { value: { href: "/zh-cn/plan/faq-bkk" } },
                  },
                },
              ],
            },
          },
        ],
      },
    });

    const deals = await parseSitecorePages(
      [
        {
          locale: "zh-hk",
          pageUrl: "https://www.hkexpress.com/zh-hk/plan/special-offers",
          html: zhHkHtml,
        },
        {
          locale: "zh-cn",
          pageUrl: "https://www.hkexpress.com/zh-cn/plan/special-offers",
          html: zhCnHtml,
        },
      ],
      1735000000000
    );

    expect(deals).toHaveLength(2);

    const tokyo = deals.find((d) => d.url.includes("tokyo-sale"));
    expect(tokyo).toBeDefined();
    expect(tokyo?.title).toBe("东京限时优惠 HKD 188 起");
    expect(tokyo?.minPriceHkd).toBe(188);
    expect(tokyo?.minPriceLabel).toBe("HKD 188");
    expect(tokyo?.promoCode).toBe("UOWINTER");
    expect(tokyo?.platform).toBe("WEBSITE");
    expect(tokyo?.category).toBe("FLASH_SALE");
    expect(tokyo?.destinationIatas).toEqual(["NRT", "HND"]);
    expect(tokyo?.saleStartEpochMs).toBe(Date.parse("2026-12-20T00:00:00Z"));
    expect(tokyo?.saleEndEpochMs).toBeNull();

    const bkkFaq = deals.find((d) => d.url.includes("faq-bkk"));
    expect(bkkFaq).toBeDefined();
    expect(bkkFaq?.category).toBe("TRAVEL_ALERT");
    expect(bkkFaq?.fareTierHint).toBe("Ultra Lite");
    expect(bkkFaq?.destinationIatas).toEqual(["BKK", "DMK"]);
    expect(bkkFaq?.minPriceHkd).toBe(128);
  });
});
