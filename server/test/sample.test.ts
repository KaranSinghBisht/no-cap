import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createApp } from "../src/app.js";
import { clearSampleCache, refreshSample } from "../src/routes/sample.js";
import { fetchCandidates, newBudget } from "../src/coingecko/newPools.js";
import { FAKE_KEY, json, mockFetch } from "./helpers.js";

const MINUTE = 60;
const nowSec = () => Math.floor(Date.now() / 1000);

const PUMP_MINT = "6FkeSARWBC6NvL8gEdbL4kZ13A3EfvVbmvdGjz13pump";
const PUMP_MINT_2 = "7GeabCRXDC2PwNdLcEdcM0A4B4FgwWbneVGk0Ak14pump";
const PUMP_MINT_3 = "8HfacDSEGD3QxOeMdF0B5C5GhwXcnoWHl1Bl15pump";
const SOL_MINT = "So11111111111111111111111111111111111111112";

function pool(opts: {
  mint: string;
  symbol?: string;
  dex?: string;
  createdSec?: number;
  h24?: number;
  address?: string;
}) {
  const created = opts.createdSec ?? nowSec() - 10 * MINUTE;
  const address = opts.address ?? opts.mint.slice(0, 8);
  return {
    id: `solana_${address}`,
    type: "pool",
    attributes: {
      name: `${opts.symbol ?? "T"} / SOL`,
      pool_created_at: new Date(created * 1000).toISOString(),
      volume_usd: { h24: String(opts.h24 ?? 50_000) },
    },
    relationships: {
      base_token: { data: { id: `solana_${opts.mint}`, type: "token" } },
      dex: { data: { id: opts.dex ?? "pump-fun", type: "dex" } },
    },
  };
}

function baseToken(mint: string, symbol: string, name: string) {
  return { id: `solana_${mint}`, type: "token", attributes: { address: mint, symbol, name } };
}

const megafilter = (data: unknown[], included: unknown[] = []) => json({ data, included });
const ohlcv = (rows: number[][]) => json({ data: { attributes: { ohlcv_list: rows } } });
const mintFrom = (url: URL) => decodeURIComponent(url.pathname.split("/tokens/")[1]!.split("/")[0]!);

beforeEach(() => {
  vi.stubEnv("COINGECKO_API_KEY", FAKE_KEY);
  clearSampleCache();
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("sample live", () => {
  it("calls at the end of the crossing minute; exactly $50,000 counts", async () => {
    const created = nowSec() - 30 * MINUTE;
    mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return Number(url.searchParams.get("page")) === 1
          ? megafilter([pool({ mint: PUMP_MINT, createdSec: created })], [baseToken(PUMP_MINT, "TST", "Test")])
          : megafilter([]);
      }
      return ohlcv([
        [created, 1, 2, 0.5, 1.5, 30_000],
        [created + MINUTE, 1, 2, 0.5, 1.5, 20_000],
      ]);
    });
    const res = await createApp().request("/v1/sample/live");
    const body = await res.json();
    expect(res.headers.get("cache-control")).toBe("public, s-maxage=600, max-age=300");
    expect(body.group).toEqual({
      id: -9001,
      title: "Early Birds (sample)",
      rule:
        "Among new pump.fun tokens CoinGecko lists, calls a token the minute its trading volume since launch passes $50,000, if that happens within its first hour.",
    });
    expect(body.calls).toHaveLength(1);
    expect(body.calls[0]).toMatchObject({
      mint: PUMP_MINT,
      symbol: "TST",
      name: "Test",
      pool: PUMP_MINT.slice(0, 8),
      calledAt: created + 2 * MINUTE,
      volumeUsd: 50_000,
    });
    expect(typeof body.asOf).toBe("number");
    expect(body.partial).toBeUndefined();
  });

  it("calls when the crossing minute ends exactly at the hour mark", async () => {
    const created = nowSec() - 70 * MINUTE;
    mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return Number(url.searchParams.get("page")) === 1
          ? megafilter([pool({ mint: PUMP_MINT, createdSec: created })], [baseToken(PUMP_MINT, "TST", "Test")])
          : megafilter([]);
      }
      return ohlcv([[created + 59 * MINUTE, 1, 2, 0.5, 1.5, 50_000]]);
    });
    const body = await (await createApp().request("/v1/sample/live")).json();
    expect(body.calls).toHaveLength(1);
    expect(body.calls[0].calledAt).toBe(created + 60 * MINUTE);
  });

  it("gives no call when the crossing falls after the first hour", async () => {
    const created = nowSec() - 70 * MINUTE;
    mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return Number(url.searchParams.get("page")) === 1
          ? megafilter([pool({ mint: PUMP_MINT, createdSec: created })], [baseToken(PUMP_MINT, "TST", "Test")])
          : megafilter([]);
      }
      return ohlcv([[created + 61 * MINUTE, 1, 2, 0.5, 1.5, 50_000]]);
    });
    const body = await (await createApp().request("/v1/sample/live")).json();
    expect(body.calls).toHaveLength(0);
  });

  it("keeps only pump.fun/pumpswap, 'pump'-suffixed, under-75-minute pools", async () => {
    const created = nowSec() - 5 * MINUTE;
    const mintA = PUMP_MINT; // pump-fun, valid
    const mintB = PUMP_MINT_2; // pumpswap, valid
    const mintC = PUMP_MINT_3; // raydium, filtered
    const mintOld = "9IgfdSEHE4RyPfNeMdG0C6D6HixYdopXIm2Bm16pump"; // too old, filtered

    const calls = mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return megafilter(
          [
            pool({ mint: mintC, dex: "raydium", createdSec: created }),
            pool({ mint: mintA, dex: "pump-fun", createdSec: created }),
            pool({ mint: SOL_MINT, dex: "pump-fun", createdSec: created }),
            pool({ mint: mintOld, dex: "pump-fun", createdSec: created - 90 * MINUTE }),
            pool({ mint: mintB, dex: "pumpswap", createdSec: created }),
          ],
          [
            baseToken(mintA, "AAA", "Aaa"),
            baseToken(mintB, "BBB", "Bbb"),
            baseToken(mintC, "CCC", "Ccc"),
            baseToken(SOL_MINT, "SOL", "Wrapped SOL"),
            baseToken(mintOld, "OLD", "Old"),
          ],
        );
      }
      const mint = mintFrom(url);
      if (mint === mintA || mint === mintB) return ohlcv([[created, 1, 2, 0.5, 1.5, 60_000]]);
      return ohlcv([]);
    });

    const body = await (await createApp().request("/v1/sample/live")).json();
    expect(body.calls.map((c: { mint: string }) => c.mint).sort()).toEqual([mintA, mintB].sort());

    const candleMints = calls.filter((u) => u.pathname.includes("/ohlcv/")).map(mintFrom);
    expect(candleMints.sort()).toEqual([mintA, mintB].sort());
  });

  it("dedupes a bonding-curve and a PumpSwap pool of the same mint", async () => {
    const created = nowSec() - 10 * MINUTE;
    const calls = mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return Number(url.searchParams.get("page")) === 1
          ? megafilter(
              [
                pool({ mint: PUMP_MINT, dex: "pump-fun", address: "bondingCurvePool", createdSec: created }),
                pool({ mint: PUMP_MINT, dex: "pumpswap", address: "pumpSwapPool", createdSec: created }),
              ],
              [baseToken(PUMP_MINT, "TST", "Test")],
            )
          : megafilter([]);
      }
      return ohlcv([[created, 1, 2, 0.5, 1.5, 60_000]]);
    });

    const body = await (await createApp().request("/v1/sample/live")).json();
    expect(body.calls).toHaveLength(1);
    expect(body.calls[0]).toMatchObject({ mint: PUMP_MINT, symbol: "TST", name: "Test" });
    const candleMints = calls.filter((u) => u.pathname.includes("/ohlcv/")).map(mintFrom);
    expect(candleMints).toEqual([PUMP_MINT]);
  });

  it("keeps pools created in the last 75 minutes and drops older ones", async () => {
    const now = nowSec();
    const within = now - 74 * MINUTE; // inside the 75-minute window
    const stale = now - 76 * MINUTE; // outside the 75-minute window
    mockFetch(() =>
      megafilter(
        [
          pool({ mint: PUMP_MINT, createdSec: within }),
          pool({ mint: PUMP_MINT_2, createdSec: stale }),
        ],
        [baseToken(PUMP_MINT, "AAA", "Aaa"), baseToken(PUMP_MINT_2, "BBB", "Bbb")],
      ),
    );

    const candidates = await fetchCandidates(newBudget(10), now);
    expect(candidates.map((c) => c.mint)).toEqual([PUMP_MINT]);
  });

  it("keeps only base tokens whose address ends in 'pump'", async () => {
    const created = nowSec() - 10 * MINUTE;
    const notPump = "EZjq4sM8rVxQ2kY9pN5cL7wT1bG6dH3fK0aRnSABCDEfg"; // does not end in 'pump'
    mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return megafilter(
          [
            pool({ mint: PUMP_MINT, createdSec: created }),
            pool({ mint: notPump, createdSec: created }),
          ],
          [baseToken(PUMP_MINT, "AAA", "Aaa"), baseToken(notPump, "NON", "NotPump")],
        );
      }
      const mint = mintFrom(url);
      if (mint === PUMP_MINT) return ohlcv([[created, 1, 2, 0.5, 1.5, 60_000]]);
      return ohlcv([]);
    });

    const body = await (await createApp().request("/v1/sample/live")).json();
    expect(body.calls.map((c: { mint: string }) => c.mint)).toEqual([PUMP_MINT]);
  });

  it("takes symbol and name from the pool name when included is missing", async () => {
    const created = nowSec() - 10 * MINUTE;
    mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return megafilter([pool({ mint: PUMP_MINT, symbol: "PEPE", createdSec: created })]);
      }
      return ohlcv([[created, 1, 2, 0.5, 1.5, 60_000]]);
    });

    const body = await (await createApp().request("/v1/sample/live")).json();
    expect(body.calls).toHaveLength(1);
    expect(body.calls[0].symbol).toBe("PEPE");
    expect(body.calls[0].name).toBe("PEPE");
  });

  it("answers only calls from the last 60 minutes, newest first", async () => {
    const now = nowSec();
    const oldCreated = now - 70 * MINUTE; // crosses minute 5 -> calledAt 65 minutes ago
    const aCreated = now - 30 * MINUTE; // crosses minute 2 -> calledAt 28 minutes ago
    const bCreated = now - 10 * MINUTE; // crosses minute 2 -> calledAt 8 minutes ago

    mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return megafilter(
          [
            pool({ mint: PUMP_MINT_3, createdSec: bCreated }),
            pool({ mint: PUMP_MINT_2, createdSec: aCreated }),
            pool({ mint: PUMP_MINT, createdSec: oldCreated }),
          ],
          [
            baseToken(PUMP_MINT, "OLD", "Old"),
            baseToken(PUMP_MINT_2, "AAA", "Aaa"),
            baseToken(PUMP_MINT_3, "BBB", "Bbb"),
          ],
        );
      }
      const mint = mintFrom(url);
      if (mint === PUMP_MINT) return ohlcv([[oldCreated + 4 * MINUTE, 1, 2, 0.5, 1.5, 50_000]]);
      if (mint === PUMP_MINT_2) {
        return ohlcv([
          [aCreated, 1, 2, 0.5, 1.5, 30_000],
          [aCreated + MINUTE, 1, 2, 0.5, 1.5, 20_000],
        ]);
      }
      return ohlcv([[bCreated + MINUTE, 1, 2, 0.5, 1.5, 60_000]]);
    });

    const body = await (await createApp().request("/v1/sample/live")).json();
    expect(body.calls.map((c: { mint: string }) => c.mint)).toEqual([PUMP_MINT_3, PUMP_MINT_2]);
  });

  it("caches the answer for 10 minutes; the second request makes no upstream calls", async () => {
    const created = nowSec() - 10 * MINUTE;
    const calls = mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return Number(url.searchParams.get("page")) === 1
          ? megafilter([pool({ mint: PUMP_MINT, createdSec: created })], [baseToken(PUMP_MINT, "TST", "Test")])
          : megafilter([]);
      }
      return ohlcv([[created, 1, 2, 0.5, 1.5, 60_000]]);
    });
    const app = createApp();
    const first = await (await app.request("/v1/sample/live")).json();
    const second = await (await app.request("/v1/sample/live")).json();
    expect(second).toEqual(first);
    expect(calls).toHaveLength(3); // two megafilter pages + one candle, once
  });

  it("stops at the budget and answers with partial", async () => {
    const now = nowSec();
    const created = now - 5 * MINUTE;
    const mints = [PUMP_MINT, PUMP_MINT_2, PUMP_MINT_3];
    const calls = mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return Number(url.searchParams.get("page")) === 1
          ? megafilter(
              mints.map((m) => pool({ mint: m, createdSec: created })),
              mints.map((m) => baseToken(m, m, m)),
            )
          : megafilter([]);
      }
      return ohlcv([[created, 1, 2, 0.5, 1.5, 60_000]]);
    });

    // Budget 4: two megafilter pages + two candle fetches; the third candidate is skipped.
    const answer = await refreshSample(now, 4);
    expect(answer.partial).toBe(true);
    expect(answer.calls).toHaveLength(2);
    expect(calls.filter((u) => u.pathname.includes("/ohlcv/"))).toHaveLength(2);
    expect(calls).toHaveLength(4);
  });

  it("marks partial when a 429 stops a refresh mid-way", async () => {
    vi.useFakeTimers();
    const created = nowSec() - 10 * MINUTE;
    mockFetch((url) => {
      if (url.pathname.endsWith("/megafilter")) {
        return Number(url.searchParams.get("page")) === 1
          ? megafilter([pool({ mint: PUMP_MINT, createdSec: created })], [baseToken(PUMP_MINT, "TST", "Test")])
          : megafilter([]);
      }
      return json({}, 429);
    });
    const pending = createApp().request("/v1/sample/live");
    await vi.advanceTimersByTimeAsync(7100);
    const res = await pending;
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body.partial).toBe(true);
    expect(body.calls).toEqual([]);
  });
});
