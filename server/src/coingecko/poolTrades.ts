import { cgGet } from "./client.js";
import type { CgMulti } from "./types.js";

const DAY_SECONDS = 86400;

/** A pool-trade field this parser requires was missing or not a buy/sell. Callers map it to 502. */
export class PoolShapeError extends Error {
  constructor(readonly field: string) {
    super(field);
    this.name = "PoolShapeError";
  }
}

interface Tally {
  pools: Set<string>;
  usd: number;
}

/** How many trending pools are looked at. The rule sentence names this number. */
export const POOLS_CONSIDERED = 10;
const AT_ONCE = 5;

/**
 * CoinGecko's trending Solana pools, most trending first. These are where people trade: a page of their
 * trades holds a hundred or more wallets. (The most traded new pools hold a dozen bots.)
 * Empty when CoinGecko lists none. Throws [PoolShapeError] when a pool has no address.
 */
export async function trendingPools(): Promise<string[]> {
  const res = await cgGet<CgMulti>("/onchain/networks/solana/trending_pools", {
    page: 1,
  });
  if (!res) return [];
  if (!Array.isArray(res.data)) throw new PoolShapeError("data");
  return res.data.slice(0, POOLS_CONSIDERED).map((pool) => {
    const address = pool.attributes?.address;
    if (typeof address !== "string" || !address)
      throw new PoolShapeError("address");
    return address;
  });
}

/** How many of the widest buyers are compared. The rule sentence names this number. */
export const BUYERS_COMPARED = 20;

/**
 * Addresses that bought exactly once and didn't sell in a pool's newest page of trades from the last 24
 * hours, ranked by how many of these pools they did that in. Ties go to the larger total bought, then the
 * address that sorts first. One buy and no sell is how a person trades; the bots that fill these pools
 * trade the same pool hundreds of times and drop out.
 */
export async function widestBuyers(
  pools: string[],
  nowSec: number,
): Promise<string[]> {
  const counts = new Map<string, Tally>();
  for (let i = 0; i < pools.length; i += AT_ONCE) {
    const group = pools.slice(i, i + AT_ONCE);
    const pages = await Promise.all(group.map(fetchPoolTrades));
    pages.forEach((trades, at) => noteSingleBuyers(counts, group[at]!, trades, nowSec));
  }
  return rank(counts).slice(0, BUYERS_COMPARED);
}

async function fetchPoolTrades(pool: string): Promise<unknown[]> {
  const res = await cgGet<{ data?: unknown }>(
    `/onchain/networks/solana/pools/${encodeURIComponent(pool)}/trades`,
    { trade_volume_in_usd_greater_than: 50 },
  );
  if (!res) return [];
  if (!Array.isArray(res.data)) throw new PoolShapeError("data");
  return res.data;
}

interface PoolActivity {
  buys: number;
  sells: number;
  usd: number;
}

function noteSingleBuyers(
  counts: Map<string, Tally>,
  pool: string,
  trades: unknown[],
  nowSec: number,
): void {
  const seen = new Map<string, PoolActivity>();
  for (const trade of trades) {
    const read = readTrade(trade, nowSec);
    if (!read) continue;
    const activity = seen.get(read.address) ?? { buys: 0, sells: 0, usd: 0 };
    if (read.buy) {
      activity.buys += 1;
      activity.usd += read.usd;
    } else {
      activity.sells += 1;
    }
    seen.set(read.address, activity);
  }
  for (const [address, activity] of seen) {
    if (activity.buys !== 1 || activity.sells !== 0) continue;
    const tally = counts.get(address) ?? { pools: new Set<string>(), usd: 0 };
    tally.pools.add(pool);
    tally.usd += activity.usd;
    counts.set(address, tally);
  }
}

/** A buy or a sell inside the last 24 hours, or null for an older trade. */
function readTrade(
  trade: unknown,
  nowSec: number,
): { address: string; buy: boolean; usd: number } | null {
  const attrs = attributes(trade);
  const at = tradeTime(attrs.block_timestamp);
  if (at < nowSec - DAY_SECONDS || at > nowSec) return null;
  if (attrs.kind !== "buy" && attrs.kind !== "sell")
    throw new PoolShapeError("kind");
  if (typeof attrs.tx_from_address !== "string" || !attrs.tx_from_address)
    throw new PoolShapeError("tx_from_address");
  const usd = Number(attrs.volume_in_usd);
  if (!Number.isFinite(usd) || usd < 0)
    throw new PoolShapeError("volume_in_usd");
  return { address: attrs.tx_from_address, buy: attrs.kind === "buy", usd };
}

function attributes(trade: unknown): Record<string, unknown> {
  if (!trade || typeof trade !== "object") throw new PoolShapeError("trade");
  const attrs = (trade as { attributes?: unknown }).attributes;
  if (!attrs || typeof attrs !== "object")
    throw new PoolShapeError("attributes");
  return attrs as Record<string, unknown>;
}

function tradeTime(value: unknown): number {
  if (typeof value !== "string" || !value)
    throw new PoolShapeError("block_timestamp");
  const ms = Date.parse(value);
  if (Number.isNaN(ms)) throw new PoolShapeError("block_timestamp");
  return Math.floor(ms / 1000);
}

function rank(counts: Map<string, Tally>): string[] {
  return [...counts]
    .map(([address, tally]) => ({ address, pools: tally.pools.size, usd: tally.usd }))
    .sort((a, b) => b.pools - a.pools || b.usd - a.usd || (a.address < b.address ? -1 : 1))
    .map((row) => row.address);
}
