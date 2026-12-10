import { Hono } from "hono";
import {
  budgetExhausted,
  cgGetBudgeted,
  fetchCandidates,
  newBudget,
  type Budget,
  type Candidate,
} from "../coingecko/newPools.js";
import type { Candle, CgOhlcv } from "../coingecko/types.js";
import { TtlCache, cacheControl } from "../lib/cache.js";
import { AppError } from "../lib/errors.js";
import { sampleWalletResponse } from "./sampleWallet.js";

const GROUP = {
  id: -9001,
  title: "Early Birds (sample)",
  rule: "Among new pump.fun tokens CoinGecko lists, calls a token the minute its trading volume since launch passes $10,000, if that happens within its first hour.",
};

const BUDGET = 35;
const ANSWER_WINDOW_SECONDS = 3600;
const FIRST_HOUR_SECONDS = 3600;
const CACHE_TTL_SECONDS = 600;
const BROWSER_MAX_AGE = 300;
const VOLUME_THRESHOLD_USD = 10_000;
const CANDLE_LIMIT = 120;
const KEY = "live";

export interface SampleCall {
  mint: string;
  symbol: string | null;
  name: string | null;
  pool: string;
  calledAt: number;
  volumeUsd: number;
}

export interface SampleAnswer {
  group: { id: number; title: string; rule: string };
  calls: SampleCall[];
  asOf: number;
  partial?: true;
}

interface Entry {
  body: SampleAnswer;
  sMaxAge: number;
}

const cache = new TtlCache<Entry>(2000);
const found = new Map<string, SampleCall>();

/** Clears the answer cache and remembered calls; used by tests. */
export const clearSampleCache = () => {
  cache.clear();
  found.clear();
};

const isRateLimited = (e: unknown): boolean =>
  e instanceof AppError && e.code === "rate_limited";

function toCandles(res: CgOhlcv | null): Candle[] {
  const list = res?.data?.attributes?.ohlcv_list;
  if (!Array.isArray(list)) return [];
  const out: Candle[] = [];
  for (const row of list) {
    if (!Array.isArray(row) || row.length < 6) continue;
    const nums = row.slice(0, 6).map(Number);
    if (nums.every(Number.isFinite)) out.push(nums as Candle);
  }
  return out.sort((a, b) => a[0] - b[0]);
}

/**
 * The first minute whose running volume reaches $10,000. Returns the call at the
 * end of that minute, or null when the crossing falls after the token's first hour.
 */
function findCall(
  candles: Candle[],
  createdAtSec: number,
): { calledAt: number; volumeUsd: number } | null {
  let total = 0;
  for (const k of candles) {
    total += k[5];
    if (total >= VOLUME_THRESHOLD_USD) {
      const end = k[0] + 60;
      return end - createdAtSec <= FIRST_HOUR_SECONDS
        ? { calledAt: end, volumeUsd: total }
        : null;
    }
  }
  return null;
}

const ohlcvPath = (mint: string) =>
  `/onchain/networks/solana/tokens/${encodeURIComponent(mint)}/ohlcv/minute`;

async function fetchCandles(budget: Budget, mint: string): Promise<Candle[]> {
  const res = await cgGetBudgeted<CgOhlcv>(budget, ohlcvPath(mint), {
    aggregate: 1,
    limit: CANDLE_LIMIT,
    currency: "usd",
  });
  return toCandles(res);
}

function pruneStale(nowSec: number): void {
  for (const [mint, k] of found) {
    if (k.calledAt < nowSec - ANSWER_WINDOW_SECONDS) found.delete(mint);
  }
}

/** Runs one refresh against CoinGecko. Exported so tests can pass a small budget. */
export async function refreshSample(
  nowSec: number,
  budgetLimit = BUDGET,
): Promise<SampleAnswer> {
  pruneStale(nowSec);
  const partial = await fillCalls(newBudget(budgetLimit), nowSec);
  const calls = [...found.values()]
    .filter((k) => k.calledAt >= nowSec - ANSWER_WINDOW_SECONDS)
    .sort((a, b) => b.calledAt - a.calledAt);
  return {
    group: GROUP,
    calls,
    asOf: nowSec,
    ...(partial ? { partial: true } : {}),
  };
}

async function fillCalls(budget: Budget, nowSec: number): Promise<boolean> {
  let partial = false;
  let candidates: Candidate[];
  try {
    candidates = await fetchCandidates(budget, nowSec);
  } catch (e) {
    if (!isRateLimited(e)) throw e;
    candidates = [];
    partial = true;
  }
  for (const cand of candidates) {
    if (found.has(cand.mint)) continue;
    if (budgetExhausted(budget)) return true;
    const failed = await rememberCall(budget, cand);
    if (failed === "rate") return true;
    if (failed === "partial") partial = true;
  }
  return partial;
}

/** "rate" stops the scan. "partial" skips this token and keeps going. */
async function rememberCall(
  budget: Budget,
  cand: Candidate,
): Promise<"ok" | "partial" | "rate"> {
  try {
    const hit = findCall(
      await fetchCandles(budget, cand.mint),
      cand.createdAtSec,
    );
    if (hit) found.set(cand.mint, called(cand, hit));
    return "ok";
  } catch (e) {
    // One token failing upstream must not cost every phone its live calls.
    return isRateLimited(e) ? "rate" : "partial";
  }
}

function called(
  cand: Candidate,
  hit: { calledAt: number; volumeUsd: number },
): SampleCall {
  return {
    mint: cand.mint,
    symbol: cand.symbol,
    name: cand.name,
    pool: cand.pool,
    calledAt: hit.calledAt,
    volumeUsd: hit.volumeUsd,
  };
}

export const sampleRoute = new Hono();

sampleRoute.get("/live", async (c) => {
  const nowSec = Math.floor(Date.now() / 1000);
  let entry = cache.get(KEY);
  if (!entry) {
    entry = { body: await refreshSample(nowSec), sMaxAge: CACHE_TTL_SECONDS };
    cache.set(KEY, entry, CACHE_TTL_SECONDS);
  }
  c.header("Cache-Control", cacheControl(CACHE_TTL_SECONDS, BROWSER_MAX_AGE));
  return c.json(entry.body);
});

sampleRoute.get("/wallet", async (c) => {
  const answer = await sampleWalletResponse();
  c.header("Cache-Control", answer.cacheControl);
  return c.json(answer.body);
});
