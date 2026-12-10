import { Hono } from "hono";
import { isQuote, normalizeMint } from "../coingecko/quotes.js";
import { fetchTradesPage, type RawTrade } from "../coingecko/trades.js";
import { badRequest } from "../lib/errors.js";
import { requireSession, type SessionVariables } from "../lib/session.js";

const MAX_DAYS = 90;
const DAY_SECONDS = 86400;
const MAX_WINDOW_SECONDS = 30 * DAY_SECONDS;
const MAX_PAGES = 20;

export interface OutTrade {
  tx: string;
  at: number;
  side: "buy" | "sell";
  mint: string;
  tokenAmount: string;
  usd: number;
}

export interface ListedTrades {
  address: string;
  from: number;
  to: number;
  truncated: boolean;
  skipped: number;
  trades: OutTrade[];
}

type MapResult = { trade: OutTrade } | { skip: true } | null;

/** Maps one CoinGecko trade. Returns null to drop, { skip } for quote-quote / non-quote-non-quote. */
function mapTrade(t: RawTrade): MapResult {
  const from = normalizeMint(t.fromToken);
  const to = normalizeMint(t.toToken);
  if (!from || !to) return null;
  const fromQuote = isQuote(from);
  const toQuote = isQuote(to);
  if (fromQuote === toQuote) return { skip: true };
  const usd = Number(t.usd);
  const at = Date.parse(t.at);
  if (!Number.isFinite(usd) || Number.isNaN(at)) return null;
  return {
    trade: {
      tx: t.tx,
      at: Math.floor(at / 1000),
      side: fromQuote ? "buy" : "sell",
      mint: fromQuote ? to : from,
      tokenAmount: fromQuote ? t.toAmount : t.fromAmount,
      usd,
    },
  };
}

function parseUnixSeconds(raw: string | undefined): number | null {
  if (!raw || !/^\d{1,10}$/.test(raw)) return null;
  return Number(raw);
}

/** The list `GET /v1/wallet/trades` returns. The sample wallet calls this rather than copying it. */
export async function listWalletTrades(
  address: string,
  from: number,
  to: number,
  maxPages = MAX_PAGES,
): Promise<ListedTrades> {
  const trades: OutTrade[] = [];
  const seen = new Set<string>();
  let skipped = 0;
  let truncated = false;
  let pages = 0;

  for (
    let start = from;
    start < to && !truncated;
    start += MAX_WINDOW_SECONDS
  ) {
    const end = Math.min(start + MAX_WINDOW_SECONDS, to);
    const read = await readWindow(
      address,
      start,
      end,
      trades,
      seen,
      pages,
      maxPages,
    );
    skipped += read.skipped;
    truncated = read.truncated;
    pages = read.pages;
  }

  trades.sort((a, b) => a.at - b.at);
  return { address, from, to, truncated, skipped, trades };
}

interface WindowRead {
  skipped: number;
  truncated: boolean;
  pages: number;
}

async function readWindow(
  address: string,
  start: number,
  end: number,
  trades: OutTrade[],
  seen: Set<string>,
  pagesIn: number,
  maxPages: number,
): Promise<WindowRead> {
  let skipped = 0;
  let pages = pagesIn;
  let cursor: string | undefined;
  while (pages < maxPages) {
    const page = await fetchTradesPage(address, start, end, cursor);
    pages += 1;
    skipped += collect(page.trades, trades, seen);
    if (!page.nextCursor) return { skipped, truncated: false, pages };
    cursor = page.nextCursor;
  }
  return { skipped, truncated: true, pages };
}

function collect(
  raws: RawTrade[],
  trades: OutTrade[],
  seen: Set<string>,
): number {
  let skipped = 0;
  for (const raw of raws) {
    if (seen.has(raw.id)) continue;
    seen.add(raw.id);
    const mapped = mapTrade(raw);
    if (!mapped) continue;
    if ("skip" in mapped) skipped += 1;
    else trades.push(mapped.trade);
  }
  return skipped;
}

function requireWindow(
  fromRaw: string | undefined,
  toRaw: string | undefined,
  now: number,
): { from: number; to: number } {
  const from = parseUnixSeconds(fromRaw);
  const to = parseUnixSeconds(toRaw);
  if (from === null || to === null) throw badRequest("Invalid window.");
  if (from >= to) throw badRequest("The window is empty.");
  if (to > now) throw badRequest("The window ends in the future.");
  if (to - from > MAX_DAYS * DAY_SECONDS)
    throw badRequest("The window is at most 90 days.");
  return { from, to };
}

export const tradesRoute = new Hono<SessionVariables>();

tradesRoute.get("/trades", requireSession, async (c) => {
  const address = c.get("address");
  const now = Math.floor(Date.now() / 1000);
  const window = requireWindow(c.req.query("from"), c.req.query("to"), now);
  const listed = await listWalletTrades(address, window.from, window.to);
  c.header("Cache-Control", "private, no-store");
  return c.json(listed);
});
