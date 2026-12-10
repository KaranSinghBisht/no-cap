import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createApp } from "../src/app.js";
import { issueSessionToken } from "../src/lib/siws.js";
import { BONK, FAKE_KEY, USDC, json, mockFetch } from "./helpers.js";

const SECRET = "test-session-secret";
const USDT = "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB";
const MEME_A = "6FkeSARWBC6NvL8gEdbL4kZ13A3EfvVbmvdGjz13pump";
const MEME_B = "5zpyutJu9ee6jFymDGoK7F6S5Kczqtc9FomP3ueKuyA9";

const FROM = 1735689600; // 2025-01-01T00:00:00Z
const DAY = 86400;
// CoinGecko takes Unix seconds for from/to (full ISO with seconds is rejected).
const unix = (sec: number) => String(sec);

const tradeRes = (attrs: Record<string, unknown>) => ({
  id: `solana_${attrs.tx_hash ?? "tx"}`,
  type: "trade",
  attributes: {
    tx_hash: "tx1",
    block_timestamp: "2026-01-10T12:00:00Z",
    from_token_address: USDC,
    to_token_address: BONK,
    from_token_amount: "100",
    to_token_amount: "5000",
    volume_in_usd: "100.5",
    is_anomalous: false,
    ...attrs,
  },
});

const token = (address: string) => issueSessionToken(address, SECRET, Math.floor(Date.now() / 1000)).token;
const authHeaders = (address: string) => ({ authorization: `Bearer ${token(address)}` });
const path = (from: number, to: number) => `/v1/wallet/trades?from=${from}&to=${to}`;

beforeEach(() => {
  vi.stubEnv("SESSION_SECRET", SECRET);
  vi.stubEnv("COINGECKO_API_KEY", FAKE_KEY);
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("wallet trades", () => {
  it("401 without a session, 503 without SESSION_SECRET", async () => {
    const noToken = await createApp().request(path(FROM, FROM + DAY));
    expect(noToken.status).toBe(401);
    expect((await noToken.json()).error.code).toBe("unauthorized");

    vi.stubEnv("SESSION_SECRET", "");
    const noSecret = await createApp().request(path(FROM, FROM + DAY));
    expect(noSecret.status).toBe(503);
    expect((await noSecret.json()).error.code).toBe("not_configured");
  });

  it("rejects a window over 90 days and a future `to`", async () => {
    const app = createApp();
    const over = await app.request(path(FROM, FROM + 91 * DAY), { headers: authHeaders(BONK) });
    expect(over.status).toBe(400);
    expect((await over.json()).error.code).toBe("bad_request");

    const future = Math.floor(Date.now() / 1000) + 1000;
    const fut = await app.request(path(FROM, future), { headers: authHeaders(BONK) });
    expect(fut.status).toBe(400);
  });

  it("splits a 90-day window into 30-day upstream calls", async () => {
    const calls = mockFetch(() => json({ data: [], meta: { next_cursor: null } }));
    const to = FROM + 90 * DAY;
    const res = await createApp().request(path(FROM, to), { headers: authHeaders(BONK) });
    expect(res.status).toBe(200);
    expect(calls).toHaveLength(3);
    const expected = [0, 30 * DAY, 60 * DAY].map((d) => [unix(FROM + d), unix(FROM + d + 30 * DAY)]);
    calls.forEach((u, i) => {
      expect(u.searchParams.get("from")).toBe(expected[i]![0]);
      expect(u.searchParams.get("to")).toBe(expected[i]![1]);
      expect(u.searchParams.get("per_page")).toBe("300");
      expect(u.searchParams.get("cursor")).toBeNull();
    });
  });

  it("follows the cursor to the next page", async () => {
    let n = 0;
    const calls = mockFetch(() => {
      n += 1;
      return n === 1
        ? json({ data: [tradeRes({ tx_hash: "one" })], meta: { next_cursor: "cursor-1" } })
        : json({ data: [], meta: { next_cursor: null } });
    });
    const res = await createApp().request(path(FROM, FROM + 30 * DAY), { headers: authHeaders(BONK) });
    expect(res.status).toBe(200);
    expect(calls).toHaveLength(2);
    expect(calls[0]!.searchParams.get("cursor")).toBeNull();
    expect(calls[1]!.searchParams.get("cursor")).toBe("cursor-1");
  });

  it("stops after 20 pages and marks truncated", async () => {
    const calls = mockFetch(() => json({ data: [tradeRes({ tx_hash: "loop" })], meta: { next_cursor: "loop" } }));
    const res = await createApp().request(path(FROM, FROM + 30 * DAY), { headers: authHeaders(BONK) });
    const body = await res.json();
    expect(res.status).toBe(200);
    expect(calls).toHaveLength(20);
    expect(body.truncated).toBe(true);
  });

  it("maps buy and sell from the non-quote side, oldest first", async () => {
    mockFetch(() =>
      json({
        data: [
          tradeRes({ tx_hash: "buy1", block_timestamp: "2026-01-10T12:00:00Z", from_token_address: USDC, to_token_address: BONK, from_token_amount: "100", to_token_amount: "5000", volume_in_usd: "100.5" }),
          tradeRes({ tx_hash: "sell1", block_timestamp: "2026-01-09T12:00:00Z", from_token_address: BONK, to_token_address: USDC, from_token_amount: "2000", to_token_amount: "40", volume_in_usd: "40.25" }),
        ],
        meta: { next_cursor: null },
      }),
    );
    const res = await createApp().request(path(FROM, FROM + 30 * DAY), { headers: authHeaders(BONK) });
    const body = await res.json();
    expect(body.trades).toEqual([
      { tx: "sell1", at: Date.parse("2026-01-09T12:00:00Z") / 1000, side: "sell", mint: BONK, tokenAmount: "2000", usd: 40.25 },
      { tx: "buy1", at: Date.parse("2026-01-10T12:00:00Z") / 1000, side: "buy", mint: BONK, tokenAmount: "5000", usd: 100.5 },
    ]);
    expect(body.skipped).toBe(0);
    expect(body.address).toBe(BONK);
    expect(res.headers.get("cache-control")).toBe("private, no-store");
  });

  it("drops anomalous trades without counting them", async () => {
    mockFetch(() => json({ data: [tradeRes({ tx_hash: "anom", is_anomalous: true })], meta: { next_cursor: null } }));
    const res = await createApp().request(path(FROM, FROM + 30 * DAY), { headers: authHeaders(BONK) });
    const body = await res.json();
    expect(body.trades).toEqual([]);
    expect(body.skipped).toBe(0);
  });

  it("skips quote-quote and non-quote-non-quote trades", async () => {
    mockFetch(() =>
      json({
        data: [
          tradeRes({ tx_hash: "qq", from_token_address: USDC, to_token_address: USDT, volume_in_usd: "5" }),
          tradeRes({ tx_hash: "nn", from_token_address: MEME_A, to_token_address: MEME_B, volume_in_usd: "6" }),
        ],
        meta: { next_cursor: null },
      }),
    );
    const res = await createApp().request(path(FROM, FROM + 30 * DAY), { headers: authHeaders(BONK) });
    const body = await res.json();
    expect(body.trades).toEqual([]);
    expect(body.skipped).toBe(2);
  });
});
