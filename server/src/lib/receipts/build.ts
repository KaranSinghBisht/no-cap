import { pipe } from "@solana/functional";
import { address, lamports, type KeyPairSigner, type Rpc } from "@solana/kit";
import { getAddMemoInstruction, LEGACY_MEMO_PROGRAM_ADDRESS_V3 } from "@solana-program/memo";
import { createNoopSigner } from "@solana/signers";
import type { GetBalanceApi, GetLatestBlockhashApi, RequestAirdropApi } from "@solana/rpc-api";
import {
  appendTransactionMessageInstruction,
  createTransactionMessage,
  setTransactionMessageFeePayer,
  setTransactionMessageLifetimeUsingBlockhash,
} from "@solana/transaction-messages";
import { compileTransaction, getBase64EncodedWireTransaction, type Transaction } from "@solana/transactions";
import { AppError, solanaUpstreamError } from "../errors.js";
import { createReceiptRpc, receiptCluster } from "../solana/rpc.js";
import { DEVNET_AIRDROP, DEVNET_MIN_BALANCE, MIN_FEE_LAMPORTS, requireFeePayerSigner } from "./config.js";

type PrepareRpc = Rpc<GetLatestBlockhashApi & GetBalanceApi & RequestAirdropApi>;

export interface BuiltReceiptTx {
  transaction: Transaction;
  wireBase64: string;
  cluster: "devnet" | "mainnet";
  feePayer: KeyPairSigner;
  warning?: string;
}

export async function buildMemoReceiptTransaction(
  walletAddress: string,
  memo: string,
  rpc: PrepareRpc = createReceiptRpc() as PrepareRpc,
): Promise<BuiltReceiptTx> {
  const feePayer = await requireFeePayerSigner();
  const cluster = receiptCluster();
  const balanceResult = await loadFeePayerBalance(rpc, feePayer.address, cluster);
  if (balanceResult.balance < MIN_FEE_LAMPORTS) {
    throw new AppError(503, "receipts_paused", "Receipts are temporarily unavailable.");
  }

  let latest;
  try {
    latest = await rpc.getLatestBlockhash({ commitment: "confirmed" }).send();
  } catch {
    throw solanaUpstreamError();
  }

  const walletNoop = createNoopSigner(address(walletAddress));
  const instruction = getAddMemoInstruction(
    { memo, signers: [walletNoop] },
    { programAddress: LEGACY_MEMO_PROGRAM_ADDRESS_V3 },
  );
  const message = pipe(
    createTransactionMessage({ version: "legacy" }),
    (m) => setTransactionMessageFeePayer(feePayer.address, m),
    (m) =>
      setTransactionMessageLifetimeUsingBlockhash(
        {
          blockhash: latest.value.blockhash,
          lastValidBlockHeight: latest.value.lastValidBlockHeight,
        },
        m,
      ),
    (m) => appendTransactionMessageInstruction(instruction, m),
  );
  const transaction = compileTransaction(message);
  return {
    transaction,
    wireBase64: getBase64EncodedWireTransaction(transaction),
    cluster,
    feePayer,
    warning: balanceResult.warning,
  };
}

async function loadFeePayerBalance(
  rpc: PrepareRpc,
  feePayerAddress: string,
  cluster: "devnet" | "mainnet",
): Promise<{ balance: bigint; warning?: string }> {
  let balance: bigint;
  try {
    const res = await rpc.getBalance(address(feePayerAddress), { commitment: "confirmed" }).send();
    balance = res.value;
  } catch {
    throw solanaUpstreamError();
  }
  let warning: string | undefined;
  if (cluster === "devnet" && balance < DEVNET_MIN_BALANCE) {
    try {
      await rpc.requestAirdrop(address(feePayerAddress), lamports(DEVNET_AIRDROP)).send();
      warning = "Fee payer balance was low; devnet airdrop was requested.";
    } catch {
      warning = "Fee payer balance was low; devnet airdrop failed.";
    }
    try {
      const res = await rpc.getBalance(address(feePayerAddress), { commitment: "confirmed" }).send();
      balance = res.value;
    } catch {
      throw solanaUpstreamError();
    }
  }
  return { balance, warning };
}