import { Hono } from "hono";
import { cgGet } from "../coingecko/client.js";
import type { CgMulti } from "../coingecko/types.js";
import { TtlCache, cacheControl } from "../lib/cache.js";
import { parseAddressList } from "../lib/validate.js";

export interface PriceItem {
  mint: string;
  priceUsd: number | null;
  liquidityUsd: number | null;
}

interface Answer {
  body: { items: PriceItem[]; asOf: number };
}

const CACHE_SECONDS = 60;
const cache = new TtlCache<Answer>(500);

export const clearPricesCache = () => cache.clear();

const num = (v: unknown): number | null => {
  const n = typeof v === "string" || typeof v === "number" ? Number(v) : NaN;
  return Number.isFinite(n) ? n : null;
};

const str = (v: unknown): string | null =>
  typeof v === "string" && v ? v : null;

async function fetchPrices(mints: string[]): Promise<Map<string, PriceItem>> {
  const out = new Map<string, PriceItem>();
  if (mints.length === 0) return out;
  const res = await cgGet<CgMulti>(
    `/onchain/networks/solana/tokens/multi/${mints.map(encodeURIComponent).join(",")}`,
    {},
  );
  for (const t of res?.data ?? []) {
    const addr = str(t.attributes.address);
    if (!addr) continue;
    out.set(addr, {
      mint: addr,
      priceUsd: num(t.attributes.price_usd),
      liquidityUsd: num(t.attributes.total_reserve_in_usd),
    });
  }
  return out;
}

export const pricesRoute = new Hono();

pricesRoute.get("/", async (c) => {
  const mints = parseAddressList(c.req.query("mints") ?? undefined);
  const key = mints.join(",");
  let answer = cache.get(key);
  if (!answer) {
    const found = await fetchPrices(mints);
    const items = mints.map(
      (mint) => found.get(mint) ?? { mint, priceUsd: null, liquidityUsd: null },
    );
    answer = { body: { items, asOf: Math.floor(Date.now() / 1000) } };
    cache.set(key, answer, CACHE_SECONDS);
  }
  c.header("Cache-Control", cacheControl(CACHE_SECONDS, CACHE_SECONDS));
  return c.json(answer.body);
});
