import { describe, expect, it } from "vitest";
import {
  extractBearerToken,
  isAuthorizedRequest,
  timingSafeTokenEqual,
  unauthorizedResponse,
} from "../src/auth";

describe("auth", () => {
  it("verifies equal and unequal tokens in constant time", async () => {
    expect(await timingSafeTokenEqual("secret-abc", "secret-abc")).toBe(true);
    expect(await timingSafeTokenEqual("secret-abc", "secret-abd")).toBe(false);
    expect(await timingSafeTokenEqual("secret-abc", "short")).toBe(false);
  });

  it("extracts Bearer tokens properly", () => {
    const req1 = new Request("https://example.com/v1/deals", {
      headers: { Authorization: "Bearer my-token-123" },
    });
    expect(extractBearerToken(req1)).toBe("my-token-123");

    const req2 = new Request("https://example.com/v1/deals", {
      headers: { Authorization: "bearer   spaced-token  " },
    });
    expect(extractBearerToken(req2)).toBe("spaced-token");

    const req3 = new Request("https://example.com/v1/deals", {
      headers: { Authorization: "Basic dXNlcjpwYXNz" },
    });
    expect(extractBearerToken(req3)).toBeNull();
  });

  it("rejects missing or mismatched tokens and returns 401 JSON", async () => {
    const badReq = new Request("https://example.com/v1/deals", {
      headers: { Authorization: "Bearer wrong" },
    });
    expect(await isAuthorizedRequest(badReq, "expected")).toBe(false);
    expect(await isAuthorizedRequest(badReq, undefined)).toBe(false);

    const goodReq = new Request("https://example.com/v1/deals", {
      headers: { Authorization: "Bearer expected" },
    });
    expect(await isAuthorizedRequest(goodReq, "expected")).toBe(true);

    const resp = unauthorizedResponse();
    expect(resp.status).toBe(401);
    expect(await resp.json()).toEqual({ ok: false, error: "Unauthorized" });
  });
});
