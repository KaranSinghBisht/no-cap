import { PoolShapeError, trendingPools, widestBuyers } from "../coingecko/poolTrades.js";
import { AppError, upstreamError } from "../lib/errors.js";
import { logError } from "../lib/log.js";
import { cacheControl } from "../lib/cache.js";
import { listWalletTrades, type ListedTrades } from "./trades.js";

const DAY_SECONDS = 86400;
const FRESH_SECONDS = 6 * 60 * 60;
const STALE_SECONDS = 24 * 60 * 60;
const TRADE_WINDOW_SECONDS = 14 * DAY_SECONDS;
const SAMPLE_PAGES = 4;
const LOOKS_AT_ONCE = 5;
const BROWSER_MAX_AGE = 300;

export const SAMPLE_WALLET_RULE =
  "From CoinGecko's 10 trending Solana pools, we take wallets that bought once and didn't sell (each pool's newest trades over $50 from the last 24 hours), and keep the 20 that did so in the most pools (ties by larger buy, then address). This is the one of those 20 that bought the most different coins in its latest 300 trades from the 14 days before yesterday.";

export interface SampleWalletBody extends ListedTrades {
  sample: true;
  rule: string;
  pickedAt: number;
}

interface Stored {
  body: SampleWalletBody;
  at: number;
}

let stored: Stored | null = null;
let freshUntil = 0;
let flight: Promise<SampleWalletBody> | null = null;

/** Drops the in-memory sample wallet. Tests use this so one case cannot leak into the next. */
export function clearSampleWalletCache(): void {
  stored = null;
  freshUntil = 0;
  flight = null;
}

const notFound = () => new AppError(404, "not_found", "No sample wallet right now.");

export async function sampleWalletResponse(nowSec = Math.floor(Date.now() / 1000)): Promise<{
  body: SampleWalletBody;
  cacheControl: string;
}> {
  const answer = await loadSampleWallet(nowSec);
  const header = answer.fresh ? cacheControl(FRESH_SECONDS, BROWSER_MAX_AGE) : "public, max-age=0, must-revalidate";
  return { body: answer.body, cacheControl: header };
}

async function loadSampleWallet(nowSec: number): Promise<{ body: SampleWalletBody; fresh: boolean }> {
  if (stored && nowSec < freshUntil) return { body: stored.body, fresh: true };
  try {
    const body = await (flight ?? startRefresh(nowSec));
    return { body, fresh: true };
  } catch (err) {
    if (stored && nowSec - stored.at < STALE_SECONDS) return { body: stored.body, fresh: false };
    throw err;
  }
}

function startRefresh(nowSec: number): Promise<SampleWalletBody> {
  const run = refresh(nowSec)
    .then((body) => {
      stored = { body, at: nowSec };
      freshUntil = nowSec + FRESH_SECONDS;
      return body;
    })
    .finally(() => {
      flight = null;
    });
  flight = run;
  return run;
}

async function refresh(nowSec: number): Promise<SampleWalletBody> {
  try {
    return await pick(nowSec);
  } catch (err) {
    if (err instanceof PoolShapeError) {
      logError("pool trade shape", err.field);
      throw upstreamError();
    }
    throw err;
  }
}

async function pick(nowSec: number): Promise<SampleWalletBody> {
  const pools = await trendingPools();
  if (pools.length === 0) throw notFound();
  const buyers = await widestBuyers(pools, nowSec);
  // The window ends a day ago, so every buy shown is old enough to have its day-later price.
  const to = nowSec - DAY_SECONDS;
  const from = to - TRADE_WINDOW_SECONDS;
  const best = await mostVaried(buyers, from, to);
  if (!best) throw notFound();
  const listed = best.truncated ? await listWalletTrades(best.address, from, to, SAMPLE_PAGES) : best;
  return { sample: true, rule: SAMPLE_WALLET_RULE, pickedAt: nowSec, ...listed };
}

/** The buyer whose newest page of trades holds the most different coins bought. The earlier buyer wins a tie. */
async function mostVaried(buyers: string[], from: number, to: number): Promise<ListedTrades | null> {
  let best: ListedTrades | null = null;
  let bestCoins = 0;
  for (let i = 0; i < buyers.length; i += LOOKS_AT_ONCE) {
    const group = buyers.slice(i, i + LOOKS_AT_ONCE);
    const looks = await Promise.all(group.map((buyer) => listWalletTrades(buyer, from, to, 1)));
    for (const look of looks) {
      const coins = new Set(look.trades.filter((t) => t.side === "buy").map((t) => t.mint)).size;
      if (coins > bestCoins) {
        best = look;
        bestCoins = coins;
      }
    }
  }
  return best;
}
