import { Hono } from "hono";
import { AppError } from "../lib/errors.js";
import { requireSession, type SessionVariables } from "../lib/session.js";
import { requireSecret } from "../lib/siws.js";
import { buildMemoReceiptTransaction } from "../lib/receipts/build.js";
import { dailyCapTotal, explorerTxUrl, isReceiptsConfigured, requireFeePayerSigner } from "../lib/receipts/config.js";
import { receiptCluster } from "../lib/solana/rpc.js";
import { takeReceiptSlot } from "../lib/receipts/limits.js";
import { buildReceiptMemo, parsePrepareBody } from "../lib/receipts/memoText.js";
import { sendSignedReceipt } from "../lib/receipts/send.js";
import { fetchReceiptStatus, parseTxSignature } from "../lib/receipts/status.js";
import { RECEIPT_TICKET_TTL_SEC, issueReceiptTicket } from "../lib/receipts/ticket.js";
import { verifySubmittedReceipt } from "../lib/receipts/verify.js";

export const receiptsRoute = new Hono<SessionVariables>();

function notConfigured(): never {
  throw new AppError(503, "not_configured", "Receipts are not configured.");
}

receiptsRoute.post("/prepare", requireSession, async (c) => {
  if (!isReceiptsConfigured()) notConfigured();
  const secret = requireSecret();
  const wallet = c.get("address");
  const body = parsePrepareBody(await c.req.json().catch(() => null));
  const nowMs = Date.now();
  if (!takeReceiptSlot(wallet, dailyCapTotal(), nowMs)) {
    throw new AppError(429, "receipt_limit", "Daily receipt limit reached.");
  }
  const memo = buildReceiptMemo(body);
  const built = await buildMemoReceiptTransaction(wallet, memo);
  const expSec = Math.floor(nowMs / 1000) + RECEIPT_TICKET_TTL_SEC;
  const ticket = issueReceiptTicket(secret, built.transaction.messageBytes, wallet, expSec);
  const payload: Record<string, unknown> = {
    transaction: built.wireBase64,
    memo,
    cluster: built.cluster,
    ticket,
    expiresAt: new Date(expSec * 1000).toISOString(),
  };
  if (built.warning) payload.warning = built.warning;
  return c.json(payload);
});

receiptsRoute.post("/submit", requireSession, async (c) => {
  if (!isReceiptsConfigured()) notConfigured();
  const secret = requireSecret();
  const wallet = c.get("address");
  const raw = (await c.req.json().catch(() => null)) as { transaction?: unknown; ticket?: unknown } | null;
  const wire = typeof raw?.transaction === "string" ? raw.transaction : "";
  const ticket = typeof raw?.ticket === "string" ? raw.ticket : "";
  if (!wire || !ticket) {
    throw new AppError(400, "bad_receipt", "Invalid receipt.");
  }
  const nowSec = Math.floor(Date.now() / 1000);
  const validated = await verifySubmittedReceipt(secret, wallet, wire, ticket, nowSec);
  if (!validated) throw new AppError(400, "bad_receipt", "Invalid receipt.");
  const feePayer = await requireFeePayerSigner();
  const signature = await sendSignedReceipt(validated, feePayer);
  const cluster = receiptCluster();
  return c.json({
    signature,
    cluster,
    explorerUrl: explorerTxUrl(signature, cluster),
  });
});

receiptsRoute.get("/status/:signature", async (c) => {
  const signature = parseTxSignature(c.req.param("signature"));
  const status = await fetchReceiptStatus(signature);
  return c.json({ status });
});