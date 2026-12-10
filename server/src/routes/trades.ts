import { Hono } from "hono";
import { isQuote, normalizeMint } from "../coingecko/quotes.js";
import { fetchTradesPage, type RawTrade } from "../coingecko/trades.js";
import { badRequest } from "../lib/errors.js";
import { requireSession, type SessionVariables } from "../lib/session.js";

const MAX_DAYS = 90;
const DAY_SECONDS = 86400;
const MAX_WINDOW_SECONDS = 30 * DAY_SECONDS;
const MAX_PAGES = 20;

interface OutTrade {
  tx: string;
  at: number;
  side: "buy" | "sell";
  mint: string;
  tokenAmount: string;
  usd: number;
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

export const tradesRoute = new Hono<SessionVariables>();

tradesRoute.get("/trades", requireSession, async (c) => {
  const address = c.get("address");
  const from = parseUnixSeconds(c.req.query("from"));
  const to = parseUnixSeconds(c.req.query("to"));
  const now = Math.floor(Date.now() / 1000);
  if (from === null || to === null) throw badRequest("Invalid window.");
  if (from >= to) throw badRequest("The window is empty.");
  if (to > now) throw badRequest("The window ends in the future.");
  if (to - from > MAX_DAYS * DAY_SECONDS) throw badRequest("The window is at most 90 days.");

  const trades: OutTrade[] = [];
  const seen = new Set<string>();
  let skipped = 0;
  let truncated = false;
  let pages = 0;

  for (let start = from; start < to && !truncated; start += MAX_WINDOW_SECONDS) {
    const end = Math.min(start + MAX_WINDOW_SECONDS, to);
    let cursor: string | undefined;
    while (!truncated) {
      if (pages >= MAX_PAGES) {
        truncated = true;
        break;
      }
      const page = await fetchTradesPage(address, start, end, cursor);
      pages += 1;
      for (const raw of page.trades) {
        if (seen.has(raw.id)) continue;
        seen.add(raw.id);
        const mapped = mapTrade(raw);
        if (!mapped) continue;
        if ("skip" in mapped) {
          skipped += 1;
          continue;
        }
        trades.push(mapped.trade);
      }
      const next = page.nextCursor;
      if (!next) break;
      cursor = next;
    }
  }

  trades.sort((a, b) => a.at - b.at);
  c.header("Cache-Control", "private, no-store");
  return c.json({ address, from, to, truncated, skipped, trades });
});
