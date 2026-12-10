import {
  address,
  getPublicKeyFromAddress,
  verifySignature,
  type Address,
} from "@solana/kit";
import {
  LEGACY_MEMO_PROGRAM_ADDRESS_V3,
  parseAddMemoInstruction,
} from "@solana-program/memo";
import { isSignerRole } from "@solana/instructions";
import {
  decompileTransactionMessage,
  getCompiledTransactionMessageDecoder,
} from "@solana/transaction-messages";
import { getTransactionDecoder, type Transaction } from "@solana/transactions";
import { requireFeePayerSigner } from "./config.js";
import { verifyReceiptTicket } from "./ticket.js";

const NULL_SIG = new Uint8Array(64);

function bytesEqual(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  for (let i = 0; i < a.length; i++) {
    if (a[i] !== b[i]) return false;
  }
  return true;
}

function isRealSignature(
  sig: Uint8Array | null | undefined,
): sig is Uint8Array {
  return sig != null && sig.length === 64 && !bytesEqual(sig, NULL_SIG);
}

export function decodeWireTransaction(wireBase64: string): Transaction | null {
  try {
    const bytes = Buffer.from(wireBase64, "base64");
    return getTransactionDecoder().decode(bytes);
  } catch {
    return null;
  }
}

export async function verifySubmittedReceipt(
  secret: string,
  sessionWallet: string,
  wireBase64: string,
  ticket: string,
  nowSec: number,
): Promise<Transaction | null> {
  const tx = decodeWireTransaction(wireBase64);
  if (!tx) return null;
  if (
    !verifyReceiptTicket(secret, ticket, tx.messageBytes, sessionWallet, nowSec)
  )
    return null;
  if (!(await validateMemoSigner(tx, sessionWallet))) return null;
  if (!(await validateWalletSignature(tx, sessionWallet))) return null;
  const feePayer = await requireFeePayerSigner();
  if (tx.signatures[feePayer.address] != null) return null;
  return tx;
}

async function validateMemoSigner(
  tx: Transaction,
  sessionWallet: string,
): Promise<boolean> {
  let compiled;
  try {
    compiled = getCompiledTransactionMessageDecoder().decode(tx.messageBytes);
  } catch {
    return false;
  }
  let decompiled;
  try {
    decompiled = decompileTransactionMessage(compiled);
  } catch {
    return false;
  }
  const feePayer = await requireFeePayerSigner();
  if (decompiled.feePayer?.address !== feePayer.address) return false;
  if (decompiled.instructions.length !== 1) return false;
  const ix = decompiled.instructions[0];
  if (!ix || ix.programAddress !== LEGACY_MEMO_PROGRAM_ADDRESS_V3 || !ix.data)
    return false;
  let memo;
  try {
    memo = parseAddMemoInstruction({ ...ix, data: ix.data });
  } catch {
    return false;
  }
  if (!memo.data.memo.startsWith("NO CAP v1 |")) return false;
  const signers = (ix.accounts ?? []).filter((a) => isSignerRole(a.role));
  if (signers.length !== 1 || signers[0]?.address !== sessionWallet)
    return false;
  return true;
}

async function validateWalletSignature(
  tx: Transaction,
  sessionWallet: string,
): Promise<boolean> {
  const sig = tx.signatures[sessionWallet as Address];
  if (!isRealSignature(sig)) return false;
  const publicKey = await getPublicKeyFromAddress(address(sessionWallet));
  try {
    return await verifySignature(publicKey, sig, tx.messageBytes);
  } catch {
    return false;
  }
}
