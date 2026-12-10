import { Hono } from "hono";
import { QUOTES } from "../coingecko/quotes.js";
import { fetchPools, fetchTokens, type PoolInfo, type TokenInfo } from "../coingecko/resolve.js";
import { TtlCache, cacheControl } from "../lib/cache.js";
import { parseAddressList } from "../lib/validate.js";

export type Kind = "token" | "pool" | "quote" | "unknown";

export interface ResolveItem extends TokenInfo {
  address: string;
  kind: Kind;
  mint: string | null;
}

interface Answer {
  body: { items: ResolveItem[]; asOf: number };
  sMaxAge: number;
}

const EMPTY: TokenInfo = { symbol: null, name: null, logoUrl: null, liquidityUsd: null, createdAt: null };
const cache = new TtlCache<Answer>(2000);

export const clearResolveCache = () => cache.clear();

/** For a pool, the base token unless the base is a quote coin, then the quote token. */
function poolMint(p: PoolInfo): string | null {
  if (p.baseMint && !QUOTES[p.baseMint]) return p.baseMint;
  return p.quoteMint ?? p.baseMint;
}

async function buildItems(addrs: string[]): Promise<ResolveItem[]> {
  const tokens = await fetchTokens(addrs.filter((a) => !QUOTES[a]));
  const pools = await fetchPools(addrs.filter((a) => !QUOTES[a] && !tokens.has(a)));
  const mints = new Map<string, string | null>();
  for (const [addr, p] of pools) mints.set(addr, poolMint(p));
  const extra = [...new Set([...mints.values()].filter((m): m is string => !!m && !tokens.has(m) && !QUOTES[m]))];
  const more = await fetchTokens(extra);

  return addrs.map((address): ResolveItem => {
    const quote = QUOTES[address];
    if (quote) {
      return { address, kind: "quote", mint: address, ...EMPTY, ...quote };
    }
    const direct = tokens.get(address);
    if (direct) return { address, kind: "token", mint: address, ...direct };
    const pool = pools.get(address);
    if (!pool) return { address, kind: "unknown", mint: null, ...EMPTY };
    const mint = mints.get(address) ?? null;
    const info = (mint && (tokens.get(mint) ?? more.get(mint) ?? pool.fallback.get(mint))) || EMPTY;
    return { address, kind: "pool", mint, ...info };
  });
}

export const resolveRoute = new Hono();

resolveRoute.get("/", async (c) => {
  const addrs = parseAddressList(c.req.query("a"));
  const key = addrs.join(",");
  let answer = cache.get(key);
  if (!answer) {
    const items = await buildItems(addrs);
    const sMaxAge = items.some((i) => i.kind === "unknown") ? 3600 : 86400;
    answer = { body: { items, asOf: Math.floor(Date.now() / 1000) }, sMaxAge };
    cache.set(key, answer, sMaxAge);
  }
  c.header("Cache-Control", cacheControl(answer.sMaxAge, 3600));
  return c.json(answer.body);
});
