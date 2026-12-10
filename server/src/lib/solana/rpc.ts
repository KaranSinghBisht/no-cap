import { createSolanaRpc } from "@solana/kit";
import {
  devnet,
  mainnet,
  type DevnetUrl,
  type MainnetUrl,
} from "@solana/rpc-types";

const DEFAULT_MAINNET = "https://api.mainnet-beta.solana.com";
const DEFAULT_DEVNET = "https://api.devnet.solana.com";
const DEFAULT_MAINNET_RECEIPT = "https://api.mainnet-beta.solana.com";

export type ReceiptCluster = "devnet" | "mainnet";

export function mainnetRpcUrl(): string {
  return process.env.SOLANA_RPC_URL || DEFAULT_MAINNET;
}

export function receiptCluster(): ReceiptCluster {
  const raw = (process.env.RECEIPT_CLUSTER || "devnet").toLowerCase();
  return raw === "mainnet" ? "mainnet" : "devnet";
}

export function receiptRpcUrl(): string {
  if (process.env.RECEIPT_RPC_URL) return process.env.RECEIPT_RPC_URL;
  return receiptCluster() === "mainnet"
    ? DEFAULT_MAINNET_RECEIPT
    : DEFAULT_DEVNET;
}

export function createMainnetRpc() {
  return createSolanaRpc(mainnet(mainnetRpcUrl()) as MainnetUrl);
}

export function createReceiptRpc() {
  const url = receiptRpcUrl();
  return receiptCluster() === "mainnet"
    ? createSolanaRpc(mainnet(url) as MainnetUrl)
    : createSolanaRpc(devnet(url) as DevnetUrl);
}
