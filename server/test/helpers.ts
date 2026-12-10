import { vi } from "vitest";

export const FAKE_KEY = "test-key-not-real-0000";
export const BONK = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263";
export const SOL = "So11111111111111111111111111111111111111112";
export const USDC = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v";
export const POOL = "5zpyutJu9ee6jFymDGoK7F6S5Kczqtc9FomP3ueKuyA9";
export const POOL_SOL_BASE = "4attA51Kz2DH9dZA9upJ1yWi5h12CdZaNJja1icNb7AY";
export const UNKNOWN = "11111111111111111111111111111112";

export type Handler = (url: URL) => Response | Promise<Response>;

/** Mocks global fetch; returns the list of requested URLs. */
export function mockFetch(handler: Handler): URL[] {
  const calls: URL[] = [];
  vi.stubGlobal("fetch", async (input: string | URL) => {
    const url = new URL(String(input));
    calls.push(url);
    return handler(url);
  });
  return calls;
}

export const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });

export const tokenRes = (
  addr: string,
  symbol: string,
  reserve: string | null,
  poolId?: string,
  priceUsd?: string | null,
) => ({
  id: `solana_${addr}`,
  type: "token",
  attributes: {
    address: addr,
    name: `${symbol} coin`,
    symbol,
    image_url: "https://img/x.png",
    total_reserve_in_usd: reserve,
    ...(priceUsd !== undefined ? { price_usd: priceUsd } : {}),
  },
  relationships: poolId
    ? { top_pools: { data: [{ id: `solana_${poolId}`, type: "pool" }] } }
    : {},
});

export const poolRes = (addr: string, base: string, quote: string) => ({
  id: `solana_${addr}`,
  type: "pool",
  attributes: { address: addr, pool_created_at: "2026-05-01T00:00:04Z" },
  relationships: {
    base_token: { data: { id: `solana_${base}`, type: "token" } },
    quote_token: { data: { id: `solana_${quote}`, type: "token" } },
  },
});

declare global {
  interface Response {
    json(): Promise<any>;
  }
}
