import { cgGet } from "./client.js";

export interface RawTrade {
  id: string;
  tx: string;
  at: string;
  fromToken: string;
  toToken: string;
  fromAmount: string;
  toAmount: string;
  usd: string;
}

export interface TradesPage {
  trades: RawTrade[];
  nextCursor: string | null;
}

interface CgTrade {
  id?: string;
  attributes?: {
    tx_hash?: string;
    block_timestamp?: string;
    from_token_address?: string;
    to_token_address?: string;
    from_token_amount?: string;
    to_token_amount?: string;
    volume_in_usd?: string;
    is_anomalous?: boolean;
  };
}

interface CgTradesResponse {
  data?: CgTrade[];
  meta?: { next_cursor?: string | null };
}


/** One page of a wallet's Solana trades. `from`/`to` are a window of at most 30 days. */
export async function fetchTradesPage(
  wallet: string,
  fromSec: number,
  toSec: number,
  cursor: string | undefined,
): Promise<TradesPage> {
  // CoinGecko takes Unix seconds here. Full ISO with seconds is rejected ("Invalid from"), checked live Dec 10.
  const query: Record<string, string | number> = { from: fromSec, to: toSec, per_page: 300 };
  if (cursor) query.cursor = cursor;
  const res = await cgGet<CgTradesResponse>(
    `/onchain/networks/solana/wallets/${encodeURIComponent(wallet)}/trades`,
    query,
  );
  const trades: RawTrade[] = [];
  for (const t of res?.data ?? []) {
    const a = t.attributes;
    if (!t.id || !a?.tx_hash || !a.block_timestamp || !a.from_token_address || !a.to_token_address) continue;
    if (a.is_anomalous === true) continue;
    trades.push({
      id: t.id,
      tx: a.tx_hash,
      at: a.block_timestamp,
      fromToken: a.from_token_address,
      toToken: a.to_token_address,
      fromAmount: a.from_token_amount ?? "",
      toAmount: a.to_token_amount ?? "",
      usd: a.volume_in_usd ?? "",
    });
  }
  return { trades, nextCursor: res?.meta?.next_cursor ?? null };
}
