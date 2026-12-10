import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createApp } from "../src/app.js";
import { clearPricesCache } from "../src/routes/prices.js";
import { BONK, FAKE_KEY, json, mockFetch, tokenRes } from "./helpers.js";

const TOKEN_PATH = "/api/v3/onchain/networks/solana/tokens/multi/";

beforeEach(() => {
  vi.stubEnv("COINGECKO_API_KEY", FAKE_KEY);
  clearPricesCache();
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("prices", () => {
  it("rejects invalid, missing and too many mints with 400", async () => {
    const app = createApp();
    expect((await app.request("/v1/prices")).status).toBe(400);
    expect((await app.request("/v1/prices?mints=notanaddress")).status).toBe(
      400,
    );
    const many = Array.from(
      { length: 31 },
      (_, i) => `${"1".repeat(31)}${"23456789ABCDEFGHJKLMNPQRSTUVWXYZ"[i]}`,
    ).join(",");
    expect((await app.request(`/v1/prices?mints=${many}`)).status).toBe(400);
  });

  it("returns price and liquidity for known tokens and nulls for missing fields", async () => {
    mockFetch(() =>
      json({
        data: [
          tokenRes(BONK, "Bonk", "1309863.3895881623", undefined, "0.00001234"),
        ],
      }),
    );
    const res = await createApp().request(`/v1/prices?mints=${BONK}`);
    const body = await res.json();
    expect(body.items).toEqual([
      { mint: BONK, priceUsd: 0.00001234, liquidityUsd: 1309863.3895881623 },
    ]);
    expect(typeof body.asOf).toBe("number");
    expect(res.headers.get("cache-control")).toBe(
      "public, s-maxage=60, max-age=60",
    );
  });

  it("fills unknown mints with null prices", async () => {
    mockFetch(() => json({ data: [] }));
    const unknown = "11111111111111111111111111111112";
    const body = await (
      await createApp().request(`/v1/prices?mints=${unknown}`)
    ).json();
    expect(body.items).toEqual([
      { mint: unknown, priceUsd: null, liquidityUsd: null },
    ]);
  });

  it("caches identical mint lists for 60 seconds", async () => {
    const calls = mockFetch((url) => {
      if (url.pathname.startsWith(TOKEN_PATH))
        return json({ data: [tokenRes(BONK, "Bonk", "10", undefined)] });
      return json({ data: [] });
    });
    const app = createApp();
    await app.request(`/v1/prices?mints=${BONK}`);
    await app.request(`/v1/prices?mints=${BONK}`);
    expect(calls.filter((u) => u.pathname.startsWith(TOKEN_PATH))).toHaveLength(
      1,
    );
  });
});
