import { logError } from "../lib/log.js";
import { upstreamError, upstreamRateLimited } from "../lib/errors.js";

const BASE = "https://pro-api.coingecko.com/api/v3";
const TIMEOUT_MS = 10_000;
const RETRY_DELAYS_MS = [1000, 2000, 4000];

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

/**
 * GET one CoinGecko path. `path` must be built from fixed templates with
 * validated values. Returns null on 404. Upstream text is never surfaced.
 */
export async function cgGet<T>(path: string, query: Record<string, string | number>): Promise<T | null> {
  const key = process.env.COINGECKO_API_KEY;
  if (!key) {
    logError("coingecko key missing");
    throw upstreamError();
  }
  const qs = new URLSearchParams(Object.entries(query).map(([k, v]): [string, string] => [k, String(v)]));
  const url = `${BASE}${path}?${qs}`;
  for (let attempt = 0; ; attempt++) {
    const res = await fetchOnce(url, key);
    if (res.status === 429) {
      const delay = RETRY_DELAYS_MS[attempt];
      if (delay === undefined) throw upstreamRateLimited();
      await sleep(delay);
      continue;
    }
    if (res.status === 404) return null;
    if (!res.ok) {
      logError("coingecko status", String(res.status));
      throw upstreamError();
    }
    return parseJson<T>(res);
  }
}

async function fetchOnce(url: string, key: string): Promise<Response> {
  try {
    return await fetch(url, {
      headers: { "x-cg-pro-api-key": key, accept: "application/json" },
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
  } catch {
    logError("coingecko fetch failed");
    throw upstreamError();
  }
}

async function parseJson<T>(res: Response): Promise<T> {
  try {
    return (await res.json()) as T;
  } catch {
    logError("coingecko bad json");
    throw upstreamError();
  }
}
