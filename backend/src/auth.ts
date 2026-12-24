/**
 * Constant-time Bearer token verification using SHA-256 + crypto.subtle.timingSafeEqual.
 */

type SubtleWithTimingSafeEqual = SubtleCrypto & {
  timingSafeEqual?: (
    a: ArrayBuffer | ArrayBufferView,
    b: ArrayBuffer | ArrayBufferView
  ) => boolean;
};

function constantTimeEqualBytes(a: Uint8Array, b: Uint8Array): boolean {
  if (a.byteLength !== b.byteLength) {
    return false;
  }
  let diff = 0;
  for (let i = 0; i < a.byteLength; i++) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

export async function timingSafeTokenEqual(
  expected: string,
  provided: string
): Promise<boolean> {
  const encoder = new TextEncoder();
  const [expectedDigest, providedDigest] = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(expected)),
    crypto.subtle.digest("SHA-256", encoder.encode(provided)),
  ]);

  const subtle = crypto.subtle as SubtleWithTimingSafeEqual;
  if (typeof subtle.timingSafeEqual === "function") {
    return subtle.timingSafeEqual(expectedDigest, providedDigest);
  }
  return constantTimeEqualBytes(
    new Uint8Array(expectedDigest),
    new Uint8Array(providedDigest)
  );
}

export function extractBearerToken(request: Request): string | null {
  const authHeader = request.headers.get("Authorization");
  if (!authHeader) {
    return null;
  }
  const match = authHeader.trim().match(/^Bearer\s+(.+)$/i);
  if (!match) {
    return null;
  }
  const token = match[1].trim();
  return token.length > 0 ? token : null;
}

export async function isAuthorizedRequest(
  request: Request,
  expectedToken: string | undefined
): Promise<boolean> {
  if (!expectedToken || expectedToken.trim().length === 0) {
    return false;
  }
  const providedToken = extractBearerToken(request);
  if (!providedToken) {
    return false;
  }
  return timingSafeTokenEqual(expectedToken, providedToken);
}

export function unauthorizedResponse(): Response {
  return new Response(JSON.stringify({ ok: false, error: "Unauthorized" }), {
    status: 401,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}
