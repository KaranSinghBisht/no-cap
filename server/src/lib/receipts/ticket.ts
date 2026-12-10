import { createHmac, timingSafeEqual } from "node:crypto";
import type { TransactionMessageBytes } from "@solana/transactions";

const MAC_LEN = 32;
const EXPIRY_LEN = 8;

function hmac(secret: string, data: Uint8Array): Buffer {
  return createHmac("sha256", secret).update(data).digest();
}

function messageBuffer(messageBytes: TransactionMessageBytes): Buffer {
  return Buffer.from(new Uint8Array(messageBytes));
}

function ticketMac(
  secret: string,
  messageBytes: TransactionMessageBytes,
  address: string,
  expSec: number,
): Buffer {
  const exp = Buffer.alloc(EXPIRY_LEN);
  exp.writeBigUInt64BE(BigInt(expSec));
  const addr = Buffer.from(address, "utf8");
  return hmac(secret, Buffer.concat([messageBuffer(messageBytes), addr, exp]));
}

export function issueReceiptTicket(
  secret: string,
  messageBytes: TransactionMessageBytes,
  address: string,
  expSec: number,
): string {
  const exp = Buffer.alloc(EXPIRY_LEN);
  exp.writeBigUInt64BE(BigInt(expSec));
  const mac = ticketMac(secret, messageBytes, address, expSec);
  return Buffer.concat([exp, mac]).toString("base64url");
}

export function verifyReceiptTicket(
  secret: string,
  ticket: string,
  messageBytes: TransactionMessageBytes,
  address: string,
  nowSec: number,
): boolean {
  let raw: Buffer;
  try {
    raw = Buffer.from(ticket, "base64url");
  } catch {
    return false;
  }
  if (raw.length !== EXPIRY_LEN + MAC_LEN) return false;
  const expSec = Number(raw.subarray(0, EXPIRY_LEN).readBigUInt64BE());
  if (!Number.isFinite(expSec) || expSec <= nowSec) return false;
  const mac = raw.subarray(EXPIRY_LEN);
  const expected = ticketMac(secret, messageBytes, address, expSec);
  return mac.length === expected.length && timingSafeEqual(mac, expected);
}

export const RECEIPT_TICKET_TTL_SEC = 120;
