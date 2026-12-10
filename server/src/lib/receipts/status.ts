import { assertIsSignature, type Signature } from "@solana/keys";
import { type Rpc } from "@solana/kit";
import type { GetSignatureStatusesApi } from "@solana/rpc-api";
import { badRequest, solanaUpstreamError } from "../errors.js";
import { createReceiptRpc } from "../solana/rpc.js";

export type ReceiptChainStatus = "confirmed" | "pending" | "failed";

export function parseTxSignature(raw: string): Signature {
  try {
    assertIsSignature(raw);
    return raw;
  } catch {
    throw badRequest("Invalid signature.");
  }
}

export async function fetchReceiptStatus(
  signature: Signature,
  rpc: Rpc<GetSignatureStatusesApi> = createReceiptRpc() as Rpc<GetSignatureStatusesApi>,
): Promise<ReceiptChainStatus> {
  let response;
  try {
    response = await rpc.getSignatureStatuses([signature], { searchTransactionHistory: true }).send();
  } catch {
    throw solanaUpstreamError();
  }
  const slot = response.value[0];
  if (slot == null) return "pending";
  if (slot.err != null) return "failed";
  if (slot.confirmationStatus === "confirmed" || slot.confirmationStatus === "finalized") return "confirmed";
  return "pending";
}