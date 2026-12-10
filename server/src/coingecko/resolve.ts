import { cgGet } from "./client.js";
import type { CgMulti, CgRef, CgResource } from "./types.js";

const PREFIX = "solana_";

export interface TokenInfo {
  symbol: string | null;
  name: string | null;
  logoUrl: string | null;
  liquidityUsd: number | null;
  createdAt: number | null;
}

export interface PoolInfo {
  baseMint: string | null;
  quoteMint: string | null;
  fallback: Map<string, TokenInfo>;
}

const str = (v: unknown): string | null => (typeof v === "string" && v ? v : null);
const num = (v: unknown): number | null => {
  const n = typeof v === "string" || typeof v === "number" ? Number(v) : NaN;
  return Number.isFinite(n) ? n : null;
};
const unprefix = (id: string | undefined): string | null =>
  id?.startsWith(PREFIX) ? id.slice(PREFIX.length) : null;
const one = (d: CgRef | CgRef[] | null | undefined): CgRef | undefined => (Array.isArray(d) ? d[0] : (d ?? undefined));

function toTokenInfo(t: CgResource, created: number | null): TokenInfo {
  const a = t.attributes;
  return {
    symbol: str(a.symbol),
    name: str(a.name),
    logoUrl: str(a.image_url),
    liquidityUsd: num(a.total_reserve_in_usd),
    createdAt: created,
  };
}

/** Batch of up to 30 token addresses. Returns the ones CoinGecko knows. */
export async function fetchTokens(addrs: string[]): Promise<Map<string, TokenInfo>> {
  const out = new Map<string, TokenInfo>();
  if (addrs.length === 0) return out;
  const res = await cgGet<CgMulti>(`/onchain/networks/solana/tokens/multi/${addrs.map(encodeURIComponent).join(",")}`, {
    include: "top_pools",
  });
  const pools = new Map((res?.included ?? []).map((p) => [p.id, p]));
  for (const t of res?.data ?? []) {
    const addr = str(t.attributes.address);
    if (!addr) continue;
    const topId = one(t.relationships?.top_pools?.data)?.id;
    const created = topId ? str(pools.get(topId)?.attributes.pool_created_at) : null;
    const seconds = created ? Math.floor(Date.parse(created) / 1000) : NaN;
    out.set(addr, toTokenInfo(t, Number.isFinite(seconds) ? seconds : null));
  }
  return out;
}

/** Batch of up to 30 pool addresses with their base and quote tokens. */
export async function fetchPools(addrs: string[]): Promise<Map<string, PoolInfo>> {
  const out = new Map<string, PoolInfo>();
  if (addrs.length === 0) return out;
  const res = await cgGet<CgMulti>(`/onchain/networks/solana/pools/multi/${addrs.map(encodeURIComponent).join(",")}`, {
    include: "base_token,quote_token",
  });
  const fallback = new Map<string, TokenInfo>();
  for (const t of res?.included ?? []) {
    const addr = str(t.attributes.address);
    if (addr) fallback.set(addr, toTokenInfo(t, null));
  }
  for (const p of res?.data ?? []) {
    const addr = str(p.attributes.address);
    if (!addr) continue;
    out.set(addr, {
      baseMint: unprefix(one(p.relationships?.base_token?.data)?.id),
      quoteMint: unprefix(one(p.relationships?.quote_token?.data)?.id),
      fallback,
    });
  }
  return out;
}
