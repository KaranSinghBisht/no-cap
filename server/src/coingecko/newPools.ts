import { cgGet } from "./client.js";
import type { CgMulti, CgRef, CgResource } from "./types.js";

/** Pool dexes the Early Birds rule watches. These are the CoinGecko `relationships.dex.data.id` values. */
const PUMP_DEXES = new Set(["pump-fun", "pumpswap"]);

/** Candidates are pools created in the last 75 minutes. */
export const CANDIDATE_WINDOW_SECONDS = 75 * 60;

/** At most this many candidates are graded per refresh. */
export const MAX_CANDIDATES = 30;

export interface Candidate {
  mint: string;
  symbol: string | null;
  name: string | null;
  pool: string;
  createdAtSec: number;
}

/** Running tally of upstream calls in one refresh; a refresh stops at `limit`. */
export interface Budget {
  limit: number;
  used: number;
}

export function newBudget(limit: number): Budget {
  return { limit, used: 0 };
}

export function budgetExhausted(budget: Budget): boolean {
  return budget.used >= budget.limit;
}

const str = (v: unknown): string | null => (typeof v === "string" && v ? v : null);
const one = (d: CgRef | CgRef[] | null | undefined): CgRef | undefined =>
  Array.isArray(d) ? d[0] : (d ?? undefined);
const unprefix = (id: string | undefined): string | null =>
  id?.startsWith("solana_") ? id.slice("solana_".length) : null;

/** One CoinGecko GET, charging the refresh budget first. */
export async function cgGetBudgeted<T>(
  budget: Budget,
  path: string,
  query: Record<string, string | number>,
): Promise<T | null> {
  budget.used += 1;
  return cgGet<T>(path, query);
}

function parseCreated(v: unknown): number | null {
  if (typeof v !== "string" || !v) return null;
  const ms = Date.parse(v);
  return Number.isNaN(ms) ? null : Math.floor(ms / 1000);
}

/** The symbol part of a pool name like "TST / SOL"; null when there is none. */
function poolNameSymbol(name: unknown): string | null {
  if (typeof name !== "string" || !name) return null;
  const idx = name.indexOf(" / ");
  const symbol = idx === -1 ? name : name.slice(0, idx);
  const trimmed = symbol.trim();
  return trimmed || null;
}

function toCandidate(pool: CgResource, included: Map<string, CgResource>, nowSec: number): Candidate | null {
  const dexId = one(pool.relationships?.dex?.data)?.id;
  if (!dexId || !PUMP_DEXES.has(dexId)) return null;
  const baseId = one(pool.relationships?.base_token?.data)?.id;
  const mint = unprefix(baseId);
  if (!mint || !mint.endsWith("pump")) return null;
  const createdAtSec = parseCreated(pool.attributes.pool_created_at);
  if (createdAtSec === null) return null;
  if (createdAtSec > nowSec || createdAtSec < nowSec - CANDIDATE_WINDOW_SECONDS) return null;
  const base = baseId ? included.get(baseId) : undefined;
  const a = base?.attributes ?? {};
  const fromName = poolNameSymbol(pool.attributes.name);
  return {
    mint,
    symbol: str(a.symbol) ?? fromName,
    name: str(a.name) ?? fromName,
    pool: str(pool.attributes.address) ?? unprefix(pool.id) ?? "",
    createdAtSec,
  };
}

/**
 * Fetches pages 1 and 2 of the Solana pool megafilter and keeps recent
 * pump.fun / PumpSwap candidates, deduped by base-token mint.
 */
export async function fetchCandidates(budget: Budget, nowSec: number): Promise<Candidate[]> {
  const candidates: Candidate[] = [];
  const seen = new Set<string>();
  for (const page of [1, 2]) {
    if (budgetExhausted(budget)) break;
    // The $20,000 pool-volume floor is below the rule's $50,000 on purpose: a
    // token's volume can be split across its bonding-curve and PumpSwap pools,
    // and the rule is graded on the token's own candles afterwards.
    const res = await cgGetBudgeted<CgMulti>(budget, "/onchain/pools/megafilter", {
      networks: "solana",
      dexes: "pump-fun,pumpswap",
      pool_created_hour_max: 2,
      h24_volume_usd_min: 20_000,
      sort: "pool_created_at_desc",
      page,
    });
    if (!res) continue;
    const included = new Map((res.included ?? []).map((r) => [r.id, r]));
    for (const pool of res.data ?? []) {
      const c = toCandidate(pool, included, nowSec);
      if (c && !seen.has(c.mint)) {
        seen.add(c.mint);
        candidates.push(c);
      }
    }
  }
  candidates.sort((a, b) => b.createdAtSec - a.createdAtSec);
  return candidates.slice(0, MAX_CANDIDATES);
}
