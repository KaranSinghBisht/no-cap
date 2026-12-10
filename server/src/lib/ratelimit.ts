import type { MiddlewareHandler } from "hono";
import { AppError } from "./errors.js";

const WINDOW_MS = 60_000;
const MAX_TRACKED = 10_000;

interface Bucket {
  count: number;
  resetAt: number;
}

export function clientIp(headers: Headers): string {
  const fwd = headers.get("x-forwarded-for")?.split(",")[0]?.trim();
  return fwd || headers.get("x-real-ip") || "unknown";
}

/** Best-effort fixed-window limit per IP. Memory is per server instance. */
export function rateLimit(limit = 120): MiddlewareHandler {
  const buckets = new Map<string, Bucket>();
  return async (c, next) => {
    const now = Date.now();
    if (buckets.size > MAX_TRACKED) {
      for (const [k, b] of buckets) if (b.resetAt <= now) buckets.delete(k);
      if (buckets.size > MAX_TRACKED) buckets.clear();
    }
    const ip = clientIp(c.req.raw.headers);
    let bucket = buckets.get(ip);
    if (!bucket || bucket.resetAt <= now) {
      bucket = { count: 0, resetAt: now + WINDOW_MS };
      buckets.set(ip, bucket);
    }
    bucket.count += 1;
    if (bucket.count > limit) {
      c.header("Retry-After", String(Math.ceil((bucket.resetAt - now) / 1000)));
      throw new AppError(429, "rate_limited", "Too many requests. Slow down.");
    }
    await next();
  };
}
