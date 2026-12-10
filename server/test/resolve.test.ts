import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createApp } from "../src/app.js";
import { clearResolveCache } from "../src/routes/resolve.js";
import { BONK, FAKE_KEY, POOL, POOL_SOL_BASE, SOL, UNKNOWN, USDC, json, mockFetch, poolRes, tokenRes } from "./helpers.js";

const TOKEN_PATH = "/api/v3/onchain/networks/solana/tokens/multi/";
const POOLS_PATH = "/api/v3/onchain/networks/solana/pools/multi/";
const MEME = "6FkeSARWBC6NvL8gEdbL4kZ13A3EfvVbmvdGjz13pump";

beforeEach(() => {
  vi.stubEnv("COINGECKO_API_KEY", FAKE_KEY);
  clearResolveCache();
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("resolve", () => {
  it("rejects invalid, missing and too many addresses with 400", async () => {
    const app = createApp();
    expect((await app.request("/v1/resolve")).status).toBe(400);
    expect((await app.request("/v1/resolve?a=notanaddress")).status).toBe(400);
    expect((await app.request(`/v1/resolve?a=${BONK},0OIl`)).status).toBe(400);
    const many = Array.from({ length: 31 }, (_, i) => `${"1".repeat(31)}${"23456789ABCDEFGHJKLMNPQRSTUVWXYZ"[i]}`).join(",");
    expect((await app.request(`/v1/resolve?a=${many}`)).status).toBe(400);
  });

  it("maps a token and pulls createdAt from the top pool", async () => {
    mockFetch(() =>
      json({
        data: [tokenRes(BONK, "Bonk", "1309863.38958816229216238133676797468185", POOL)],
        included: [{ id: `solana_${POOL}`, type: "pool", attributes: { pool_created_at: "2026-05-01T00:00:04Z" } }],
      }),
    );
    const res = await createApp().request(`/v1/resolve?a=${BONK}`);
    const body = await res.json();
    expect(body.items).toEqual([
      {
        address: BONK, kind: "token", mint: BONK, symbol: "Bonk", name: "Bonk coin",
        logoUrl: "https://img/x.png", liquidityUsd: 1309863.3895881623, createdAt: 1777593604,
      },
    ]);
    expect(typeof body.asOf).toBe("number");
    expect(res.headers.get("cache-control")).toBe("public, s-maxage=86400, max-age=3600");
  });

  it("maps a pool to its base token, fetching token data in a second batch", async () => {
    const calls = mockFetch((url) => {
      if (url.pathname.startsWith(TOKEN_PATH + POOL)) return json({ data: [] });
      if (url.pathname.startsWith(POOLS_PATH)) return json({ data: [poolRes(POOL, MEME, SOL)], included: [] });
      return json({ data: [tokenRes(MEME, "MEME", "5000.5")] });
    });
    const body = await (await createApp().request(`/v1/resolve?a=${POOL}`)).json();
    expect(body.items[0]).toMatchObject({ address: POOL, kind: "pool", mint: MEME, symbol: "MEME", liquidityUsd: 5000.5 });
    expect(calls).toHaveLength(3);
    expect(calls[0]?.searchParams.get("include")).toBe("top_pools");
  });

  it("uses the quote side when the pool base is a quote coin", async () => {
    mockFetch((url) => {
      if (url.pathname.startsWith(POOLS_PATH)) return json({ data: [poolRes(POOL_SOL_BASE, SOL, MEME)] });
      if (url.pathname.includes(POOL_SOL_BASE)) return json({ data: [] });
      return json({ data: [tokenRes(MEME, "MEME", "10")] });
    });
    const body = await (await createApp().request(`/v1/resolve?a=${POOL_SOL_BASE}`)).json();
    expect(body.items[0]).toMatchObject({ kind: "pool", mint: MEME, symbol: "MEME" });
  });

  it("returns quote coins without calling upstream, and unknown with a 1 h cache", async () => {
    const calls = mockFetch(() => json({ data: [] }));
    const quote = await createApp().request(`/v1/resolve?a=${USDC},${SOL}`);
    const q = await quote.json();
    expect(q.items.map((i: { kind: string; symbol: string }) => [i.kind, i.symbol])).toEqual([["quote", "USDC"], ["quote", "SOL"]]);
    expect(calls).toHaveLength(0);

    const unk = await createApp().request(`/v1/resolve?a=${UNKNOWN}`);
    expect((await unk.json()).items[0]).toMatchObject({ kind: "unknown", mint: null });
    expect(unk.headers.get("cache-control")).toBe("public, s-maxage=3600, max-age=3600");
  });

  it("dedupes and sorts, and serves repeats from memory", async () => {
    const calls = mockFetch(() => json({ data: [tokenRes(BONK, "Bonk", "1")] }));
    const app = createApp();
    const a = await (await app.request(`/v1/resolve?a=${BONK},${BONK}`)).json();
    await app.request(`/v1/resolve?a=${BONK}`);
    expect(a.items).toHaveLength(1);
    expect(calls).toHaveLength(1);
  });
});
