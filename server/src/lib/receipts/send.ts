import { getBase64EncodedWireTransaction, partiallySignTransaction } from "@solana/transactions";
import { getSignatureFromTransaction, type Transaction } from "@solana/transactions";
import type { KeyPairSigner, Rpc } from "@solana/kit";
import type { SendTransactionApi } from "@solana/rpc-api";
import { solanaUpstreamError } from "../errors.js";
import { createReceiptRpc } from "../solana/rpc.js";

type SendRpc = Rpc<SendTransactionApi>;

export async function sendSignedReceipt(
  transaction: Transaction,
  feePayer: KeyPairSigner,
  rpc: SendRpc = createReceiptRpc() as SendRpc,
): Promise<string> {
  const signed = await partiallySignTransaction([feePayer.keyPair], transaction);
  const wire = getBase64EncodedWireTransaction(signed);
  try {
    await rpc
      .sendTransaction(wire, {
        encoding: "base64",
        skipPreflight: false,
        preflightCommitment: "confirmed",
      })
      .send();
  } catch {
    throw solanaUpstreamError();
  }
  return getSignatureFromTransaction(signed);
}