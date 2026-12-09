/** Well-known Solana quote coins: never graded as calls, and the money side of a trade. The one list the server uses. */
export const SOL_MINT = "So11111111111111111111111111111111111111112";
export const USDC_MINT = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v";
export const USDT_MINT = "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB";

export const QUOTES: Readonly<Record<string, { symbol: string; name: string }>> = {
  [SOL_MINT]: { symbol: "SOL", name: "Wrapped SOL" },
  [USDC_MINT]: { symbol: "USDC", name: "USD Coin" },
  [USDT_MINT]: { symbol: "USDT", name: "Tether USD" },
};

export function isQuote(mint: string): boolean {
  return Object.hasOwn(QUOTES, mint);
}

/** Strips a CoinGecko `solana_` id prefix if present; raw addresses pass through unchanged. */
export function normalizeMint(address: string): string {
  return address.startsWith("solana_") ? address.slice("solana_".length) : address;
}
