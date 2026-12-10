import { Hono } from "hono";
import { cgGet } from "../coingecko/client.js";
import type { CgOhlcv, Candle } from "../coingecko/types.js";
import { TtlCache, cacheControl } from "../lib/cache.js";
import { parseMint, parseMinute } from "../lib/validate.js";

const WEEK_AND_2H = 7 * 86400 + 2 * 3600;

interface Answer {
  body: {
    mint: string;
    postMinute: number;
    minute: Candle[];
    hour: Candle[];
    lastTradeAt: number | null;
    asOf: number;
  };
  sMaxAge: number;
  maxAge: number;
}

const cache = new TtlCache<Answer>(2000);
export const clearCandlesCache = () => cache.clear();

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

const ohlcvPath = (mint: string, frame: "minute" | "hour") =>
  `/onchain/networks/solana/tokens/${encodeURIComponent(mint)}/ohlcv/${frame}`;

async function load(mint: string, minute: number, nowSec: number): Promise<Answer> {
  const [min, hr, last] = await Promise.all([
    cgGet<CgOhlcv>(ohlcvPath(mint, "minute"), {
      aggregate: 1,
      before_timestamp: (minute + 126) * 60,
      limit: 126,
      currency: "usd",
    }),
    cgGet<CgOhlcv>(ohlcvPath(mint, "hour"), {
      aggregate: 1,
      before_timestamp: minute * 60 + WEEK_AND_2H,
      limit: 172,
      currency: "usd",
    }),
    cgGet<CgOhlcv>(ohlcvPath(mint, "minute"), { aggregate: 1, limit: 1, currency: "usd" }),
  ]);
  const minuteCandles = toCandles(min).filter((k) => k[0] >= (minute + 1) * 60 && k[0] < (minute + 126) * 60);
  const hourCandles = toCandles(hr).filter((k) => k[0] >= minute * 60 - 3600);
  const lastTradeAt = toCandles(last).at(-1)?.[0] ?? null;
  const final = minute * 60 + WEEK_AND_2H <= nowSec;
  return {
    body: { mint, postMinute: minute, minute: minuteCandles, hour: hourCandles, lastTradeAt, asOf: nowSec },
    sMaxAge: final ? 86400 : 300,
    maxAge: final ? 3600 : 60,
  };
}

export const candlesRoute = new Hono();

candlesRoute.get("/:mint/:minute", async (c) => {
  const mint = parseMint(c.req.param("mint"));
  const minute = parseMinute(c.req.param("minute"));
  const key = `${mint}/${minute}`;
  let answer = cache.get(key);
  if (!answer) {
    answer = await load(mint, minute, Math.floor(Date.now() / 1000));
    cache.set(key, answer, answer.sMaxAge);
  }
  c.header("Cache-Control", cacheControl(answer.sMaxAge, answer.maxAge));
  return c.json(answer.body);
});
