import { createKeyPairSignerFromBytes, type KeyPairSigner } from "@solana/kit";
import { AppError } from "../errors.js";
import { base58Decode } from "../validate.js";
import { receiptCluster, type ReceiptCluster } from "../solana/rpc.js";

const LAMPORTS_PER_SOL = 1_000_000_000n;
export const DEVNET_MIN_BALANCE = 50_000_000n; // 0.05 SOL
export const DEVNET_AIRDROP = 1_000_000_000n; // 1 SOL
export const MIN_FEE_LAMPORTS = 5_000n;

let feePayerSigner: KeyPairSigner | null | undefined;

export function resetFeePayerCache(): void {
  feePayerSigner = undefined;
}

export function dailyCapTotal(): number {
  const raw = process.env.RECEIPT_DAILY_CAP;
  const n = raw ? Number(raw) : 300;
  return Number.isFinite(n) && n > 0 ? Math.floor(n) : 300;
}

function parseKeyBytes(raw: string): Uint8Array {
  const trimmed = raw.trim();
  if (trimmed.startsWith("[")) {
    let parsed: unknown;
    try {
      parsed = JSON.parse(trimmed);
    } catch {
      throw new AppError(503, "not_configured", "Receipts are not configured.");
    }
    if (!Array.isArray(parsed) || parsed.length !== 64) {
      throw new AppError(503, "not_configured", "Receipts are not configured.");
    }
    const out = new Uint8Array(64);
    for (let i = 0; i < 64; i++) {
      const v = parsed[i];
      if (typeof v !== "number" || v < 0 || v > 255) {
        throw new AppError(
          503,
          "not_configured",
          "Receipts are not configured.",
        );
      }
      out[i] = v;
    }
    return out;
  }
  const decoded = base58Decode(trimmed);
  if (!decoded || decoded.length !== 64) {
    throw new AppError(503, "not_configured", "Receipts are not configured.");
  }
  return decoded;
}

/** Throws 503 `not_configured` when FEE_PAYER_KEY is unset or invalid. */
export async function requireFeePayerSigner(): Promise<KeyPairSigner> {
  if (feePayerSigner !== undefined) return feePayerSigner as KeyPairSigner;
  const raw = process.env.FEE_PAYER_KEY;
  if (!raw) {
    feePayerSigner = null;
    throw new AppError(503, "not_configured", "Receipts are not configured.");
  }
  const bytes = parseKeyBytes(raw);
  feePayerSigner = await createKeyPairSignerFromBytes(bytes);
  return feePayerSigner;
}

export function isReceiptsConfigured(): boolean {
  return Boolean(process.env.FEE_PAYER_KEY?.trim());
}

export function explorerTxUrl(
  signature: string,
  cluster: ReceiptCluster,
): string {
  const base = `https://solscan.io/tx/${signature}`;
  return cluster === "devnet" ? `${base}?cluster=devnet` : base;
}

export { LAMPORTS_PER_SOL };
