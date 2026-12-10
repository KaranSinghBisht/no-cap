import { address, type Rpc } from "@solana/kit";
import { hasSeekerGenesisToken } from "@solana-mobile/skr-genesis-token";
import type {
  GetMultipleAccountsApi,
  GetTokenAccountsByOwnerApi,
} from "@solana/rpc-api";
import { createMainnetRpc } from "../solana/rpc.js";
import { fetchSkrBalance } from "../solana/skr.js";
import { solanaUpstreamError } from "../errors.js";

/** Seeker Genesis Token: https://docs.solanamobile.com/solana-mobile-stack/seeker-genesis-token */

const CACHE_TTL_MS = 10 * 60 * 1000;

type SeekerRpc = Rpc<GetMultipleAccountsApi & GetTokenAccountsByOwnerApi>;

export interface SeekerStatus {
  address: string;
  seekerGenesis: boolean;
  skr: number;
  asOf: string;
}

interface CacheEntry {
  at: number;
  value: SeekerStatus;
}

const cache = new Map<string, CacheEntry>();

export function clearSeekerStatusCache(): void {
  cache.clear();
}

function rpc(): SeekerRpc {
  return createMainnetRpc() as SeekerRpc;
}

async function loadStatus(addressStr: string): Promise<SeekerStatus> {
  const client = rpc();
  try {
    const [seekerGenesis, skr] = await Promise.all([
      hasSeekerGenesisToken(client, address(addressStr)),
      fetchSkrBalance(client, addressStr),
    ]);
    return {
      address: addressStr,
      seekerGenesis,
      skr,
      asOf: new Date().toISOString(),
    };
  } catch {
    throw solanaUpstreamError();
  }
}

export async function getSeekerStatus(
  addressStr: string,
  nowMs = Date.now(),
): Promise<SeekerStatus> {
  const hit = cache.get(addressStr);
  if (hit && nowMs - hit.at < CACHE_TTL_MS) return hit.value;
  const value = await loadStatus(addressStr);
  cache.set(addressStr, { at: nowMs, value });
  return value;
}
