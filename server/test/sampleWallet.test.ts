import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createApp } from "../src/app.js";
import {
  SAMPLE_WALLET_RULE,
  clearSampleWalletCache,
} from "../src/routes/sampleWallet.js";
import { BONK, FAKE_KEY, POOL, USDC, json, mockFetch } from "./helpers.js";

const USDT = "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB";
const OTHER = "OtherPool111111111111111111111111111111111";
const BUSY = "Busyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyy";
const RICH = "Richhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh";
const LOW = "Aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
const HIGH = "Zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz";
const SECRET = "upstream-secret-marker";
const DAY = 86400;

const recent = () => new Date(Date.now() - 60_000).toISOString();
const old = () => new Date(Date.now() - 30 * 3600_000).toISOString();

function hot(address: string) {
  return {
    id: `solana_${address}`,
    type: "pool",
    attributes: { address, name: "X / SOL" },
  };
}

function poolTrade(address: string, kind: string, usd: string, at = recent()) {
  return {
    id: `${address}-${kind}-${usd}-${at}`,
    type: "trade",
    attributes: {
      tx_from_address: address,
      kind,
      volume_in_usd: usd,
      block_timestamp: at,
      tx_hash: `pool-${address}`,
    },
  };
}

function walletPage() {
  return json({
    data: [
      {
        id: "solana_wallet-buy",
        type: "trade",
        attributes: {
          tx_hash: "wallet-buy",
          block_timestamp: "2026-11-01T12:00:00Z",
          from_token_address: USDC,
          to_token_address: BONK,
          from_token_amount: "100",
          to_token_amount: "5000",
          volume_in_usd: "100.5",
        },
      },
      {
        id: "solana_qq",
        type: "trade",
        attributes: {
          tx_hash: "qq",
          block_timestamp: "2026-11-01T12:05:00Z",
          from_token_address: USDC,
          to_token_address: USDT,
          from_token_amount: "1",
          to_token_amount: "1",
          volume_in_usd: "5",
        },
      },
    ],
    meta: { next_cursor: null },
  });
}

function upstream(trades: unknown[]) {
  return (url: URL) => {
    if (url.pathname.endsWith("/trending_pools"))
      return json({ data: [hot(POOL), hot(OTHER)] });
    if (url.pathname.includes("/pools/") && url.pathname.endsWith("/trades"))
      return json({ data: trades });
    if (url.pathname.includes("/wallets/")) return walletPage();
    return json({ error: SECRET }, 500);
  };
}

function upstreamBy(byPool: Record<string, unknown[]>) {
  return (url: URL) => {
    if (url.pathname.endsWith("/trending_pools"))
      return json({ data: Object.keys(byPool).map(hot) });
    const pool = Object.keys(byPool).find((address) =>
      url.pathname.includes(`/pools/${address}/trades`),
    );
    if (pool) return json({ data: byPool[pool] });
    if (url.pathname.includes("/wallets/")) return walletPage();
    return json({ error: SECRET }, 500);
  };
}

const buys = (address: string, n: number, usd: string, at = recent()) =>
  Array.from({ length: n }, () => poolTrade(address, "buy", usd, at));

beforeEach(() => {
  vi.stubEnv("COINGECKO_API_KEY", FAKE_KEY);
  clearSampleWalletCache();
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("sample wallet", () => {
  it("picks among wallets that bought once and held, widest first, and returns the wallet-trade shape", async () => {
    const stale = "Olddddddddddddddddddddddddddddddddddddddddddd";
    const calls = mockFetch(
      upstreamBy({
        [POOL]: [
          ...buys(RICH, 1, "5000"),
          ...buys(LOW, 3, "900"),
          poolTrade(HIGH, "buy", "900"),
          poolTrade(HIGH, "sell", "900"),
          ...buys(BUSY, 1, "60"),
          ...buys(stale, 1, "60", old()),
        ],
        [OTHER]: [...buys(BUSY, 1, "60"), ...buys(stale, 1, "60", old())],
      }),
    );
    const res = await createApp().request("/v1/sample/wallet");
    const body = await res.json();

    expect(res.status).toBe(200);
    expect(res.headers.get("cache-control")).toBe(
      "public, s-maxage=21600, max-age=300",
    );
    expect(body.sample).toBe(true);
    expect(body.rule).toBe(SAMPLE_WALLET_RULE);
    expect(body.address).toBe(BUSY);
    expect(body.to - body.from).toBe(14 * DAY);
    expect(body.pickedAt - body.to).toBe(DAY);
    expect(body.truncated).toBe(false);
    expect(body.skipped).toBe(1);
    expect(body.trades).toEqual([
      {
        tx: "wallet-buy",
        at: Date.parse("2026-11-01T12:00:00Z") / 1000,
        side: "buy",
        mint: BONK,
        tokenAmount: "5000",
        usd: 100.5,
      },
    ]);

    const trending = calls.filter((u) => u.pathname.endsWith("/trending_pools"));
    expect(trending).toHaveLength(1);
    expect(trending[0]!.pathname).toContain("/networks/solana/");
    const poolCalls = calls.filter(
      (u) => u.pathname.includes("/pools/") && u.pathname.endsWith("/trades"),
    );
    expect(poolCalls).toHaveLength(2);
    expect(
      poolCalls.every(
        (u) => u.searchParams.get("trade_volume_in_usd_greater_than") === "50",
      ),
    ).toBe(true);
    const wallets = calls.filter((u) => u.pathname.includes("/wallets/"));
    expect(wallets).toHaveLength(2);
    expect(wallets[0]!.pathname).toContain(`/wallets/${BUSY}/`);
    expect(wallets[1]!.pathname).toContain(`/wallets/${RICH}/`);
    expect(
      Number(wallets[0]!.searchParams.get("to")) -
        Number(wallets[0]!.searchParams.get("from")),
    ).toBe(14 * DAY);
  });

  it("of the widest buyers, the one that bought the most different coins is the sample", async () => {
    const coin = (n: number) => `Coin${n}${"1".repeat(39)}`;
    const page = (coins: number) =>
      json({
        data: Array.from({ length: coins }, (_, i) => ({
          id: `t${i}`,
          type: "trade",
          attributes: {
            tx_hash: `tx${i}`,
            block_timestamp: "2026-11-01T12:00:00Z",
            from_token_address: USDC,
            to_token_address: coin(i),
            from_token_amount: "100",
            to_token_amount: "5000",
            volume_in_usd: "100",
          },
        })),
        meta: { next_cursor: null },
      });
    mockFetch((url) => {
      if (url.pathname.endsWith("/trending_pools")) return json({ data: [hot(POOL), hot(OTHER)] });
      if (url.pathname.includes("/pools/"))
        return json({ data: [...buys(BUSY, 1, "900"), ...buys(LOW, 1, "60")] });
      if (url.pathname.includes(`/wallets/${BUSY}/`)) return page(1);
      if (url.pathname.includes(`/wallets/${LOW}/`)) return page(12);
      return json({ error: SECRET }, 500);
    });
    const body = await (await createApp().request("/v1/sample/wallet")).json();
    expect(body.address).toBe(LOW);
    expect(body.trades).toHaveLength(12);
  });

  it("breaks a pool-count tie by the larger buy, then by the address that sorts first", async () => {
    const byVolume = mockFetch(
      upstream([...buys(LOW, 1, "60"), ...buys(HIGH, 1, "400")]),
    );
    const volume = await (
      await createApp().request("/v1/sample/wallet")
    ).json();
    expect(volume.address).toBe(HIGH);
    expect(byVolume.some((u) => u.pathname.includes(`/wallets/${HIGH}/`))).toBe(
      true,
    );

    clearSampleWalletCache();
    mockFetch(upstream([...buys(HIGH, 1, "100"), ...buys(LOW, 1, "100")]));
    const address = await (
      await createApp().request("/v1/sample/wallet")
    ).json();
    expect(address.address).toBe(LOW);
  });

  it("serves the cache, then a stale answer, then 502 once that answer is 24 hours old", async () => {
    vi.useFakeTimers({ toFake: ["Date"] });
    const start = new Date("2026-06-01T00:00:00.000Z");
    vi.setSystemTime(start);
    const calls = mockFetch(upstream(buys(BUSY, 1, "80")));
    const first = await (await createApp().request("/v1/sample/wallet")).json();
    const used = calls.length;

    vi.setSystemTime(start.getTime() + (6 * 3600 - 1) * 1000);
    const cached = await createApp().request("/v1/sample/wallet");
    expect(cached.status).toBe(200);
    expect(await cached.json()).toEqual(first);
    expect(calls).toHaveLength(used);

    vi.setSystemTime(start.getTime() + (6 * 3600 + 1) * 1000);
    const failed = mockFetch(() => json({ error: SECRET }, 500));
    const stale = await createApp().request("/v1/sample/wallet");
    expect(stale.status).toBe(200);
    expect(await stale.json()).toEqual(first);
    expect(failed.length).toBeGreaterThan(0);

    vi.setSystemTime(start.getTime() + 24 * 3600 * 1000);
    mockFetch(() => json({ error: SECRET }, 500));
    const expired = await createApp().request("/v1/sample/wallet");
    const text = await expired.text();
    expect(expired.status).toBe(502);
    expect(JSON.parse(text).error.code).toBe("upstream");
    expect(text).not.toContain(SECRET);
  });

  it("shares one refresh when two requests overlap", async () => {
    let waiting = 0;
    let release: () => void = () => {};
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });
    const calls = mockFetch(async (url) => {
      if (url.pathname.endsWith("/trending_pools")) {
        waiting += 1;
        await gate;
      }
      return upstream(buys(BUSY, 1, "70"))(url);
    });
    const app = createApp();
    const first = app.request("/v1/sample/wallet");
    const second = app.request("/v1/sample/wallet");
    expect(waiting).toBe(1);
    release();
    expect((await first).status).toBe(200);
    expect((await second).status).toBe(200);
    expect(
      calls.filter((u) => u.pathname.endsWith("/trending_pools")),
    ).toHaveLength(1);
  });

  it("404 when no pool or no buyer is found", async () => {
    mockFetch(() => json({ data: [] }));
    const noPool = await createApp().request("/v1/sample/wallet");
    expect(noPool.status).toBe(404);
    expect((await noPool.json()).error.code).toBe("not_found");

    clearSampleWalletCache();
    mockFetch(upstream([poolTrade(RICH, "sell", "500")]));
    const noBuyer = await createApp().request("/v1/sample/wallet");
    expect(noBuyer.status).toBe(404);
    expect((await noBuyer.json()).error.code).toBe("not_found");
  });

  it("reads one page from each of the 10 most traded pools, and no more", async () => {
    const pools = Array.from({ length: 12 }, (_, i) => `Pool${String(i).padStart(2, "0")}${"1".repeat(38)}`);
    const calls = mockFetch((url) => {
      if (url.pathname.endsWith("/trending_pools"))
        return json({ data: pools.map(hot) });
      if (url.pathname.includes("/pools/"))
        return json({
          data: [poolTrade(BUSY, "buy", "80")],
          meta: { next_cursor: "more" },
        });
      if (url.pathname.includes("/wallets/")) return walletPage();
      return json({ error: SECRET }, 500);
    });
    const res = await createApp().request("/v1/sample/wallet");
    expect(res.status).toBe(200);
    expect((await res.json()).address).toBe(BUSY);
    const poolCalls = calls.filter((u) => u.pathname.includes("/pools/") && u.pathname.endsWith("/trades"));
    expect(poolCalls).toHaveLength(10);
    expect(poolCalls.some((u) => u.searchParams.has("cursor"))).toBe(false);
    expect(poolCalls.some((u) => u.pathname.includes(pools[10]!) || u.pathname.includes(pools[11]!))).toBe(false);
  });

  it("502 when a pool trade is missing kind, without upstream text", async () => {
    const broken = poolTrade(BUSY, "buy", "80");
    delete (broken.attributes as { kind?: string }).kind;
    (broken as { note?: string }).note = SECRET;
    mockFetch(upstream([broken]));
    const res = await createApp().request("/v1/sample/wallet");
    const text = await res.text();
    expect(res.status).toBe(502);
    expect(JSON.parse(text).error.code).toBe("upstream");
    expect(text).not.toContain(SECRET);
  });

  it("502 when CoinGecko fails and nothing is cached", async () => {
    mockFetch(() => json({ error: SECRET }, 500));
    const res = await createApp().request("/v1/sample/wallet");
    const text = await res.text();
    expect(res.status).toBe(502);
    expect(JSON.parse(text).error.code).toBe("upstream");
    expect(text).not.toContain(SECRET);
  });

  it("503 when CoinGecko is rate limited and nothing is cached", async () => {
    vi.useFakeTimers();
    mockFetch(() => json({ error: SECRET }, 429));
    const pending = createApp().request("/v1/sample/wallet");
    await vi.advanceTimersByTimeAsync(8000);
    const res = await pending;
    const text = await res.text();
    expect(res.status).toBe(503);
    expect(JSON.parse(text).error.code).toBe("rate_limited");
    expect(text).not.toContain(SECRET);
  });

  it("rate limits per IP before the sample is built", async () => {
    mockFetch(upstream(buys(BUSY, 1, "70")));
    const app = createApp(1);
    const headers = { "x-forwarded-for": "9.9.9.9" };
    expect((await app.request("/v1/sample/wallet", { headers })).status).toBe(
      200,
    );
    const limited = await app.request("/v1/sample/wallet", { headers });
    expect(limited.status).toBe(429);
    expect((await limited.json()).error.code).toBe("rate_limited");
  });
});
