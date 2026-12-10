import { generateKeyPairSync, type KeyObject } from "node:crypto";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { generateKeyPairSigner } from "@solana/kit";
import {
  getBase64EncodedWireTransaction,
  getTransactionDecoder,
  partiallySignTransaction,
} from "@solana/transactions";
import { createApp } from "../src/app.js";
import { resetFeePayerCache } from "../src/lib/receipts/config.js";
import { resetReceiptLimits } from "../src/lib/receipts/limits.js";
import { buildReceiptMemo } from "../src/lib/receipts/memoText.js";
import {
  RECEIPT_TICKET_TTL_SEC,
  issueReceiptTicket,
} from "../src/lib/receipts/ticket.js";
import { issueSessionToken } from "../src/lib/siws.js";
import { mockSolanaRpc } from "./solanaRpc.js";

const SECRET = "test-session-secret";
const FEE_PAYER_KEY =
  "[149,182,151,96,27,70,82,255,248,188,55,58,127,146,78,169,33,196,250,79,2,91,66,199,224,51,206,5,222,206,122,8,13,118,36,38,26,250,1,156,10,156,5,175,70,54,186,53,147,193,165,19,236,111,213,89,20,215,79,157,171,17,18,172]";
const FEE_PAYER = "uYnWugeooPJAAaxvPAGQDt2yqYQVrFYicfsr9EE7XAB";
const BLOCKHASH = "11111111111111111111111111111111";

const ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz";

function base58Encode(bytes: Uint8Array): string {
  let zeros = 0;
  while (zeros < bytes.length && bytes[zeros] === 0) zeros++;
  const digits: number[] = [];
  for (const byte of bytes) {
    let carry = byte;
    for (let i = 0; i < digits.length; i++) {
      carry += digits[i]! * 256;
      digits[i] = carry % 58;
      carry = (carry / 58) | 0;
    }
    while (carry > 0) {
      digits.push(carry % 58);
      carry = (carry / 58) | 0;
    }
  }
  let out = "1".repeat(zeros);
  for (let i = digits.length - 1; i >= 0; i--) out += ALPHABET[digits[i]!];
  return out;
}

function keyPair(): { address: string; privateKey: KeyObject } {
  const { publicKey, privateKey } = generateKeyPairSync("ed25519");
  const jwk = publicKey.export({ format: "jwk" });
  return {
    address: base58Encode(Buffer.from(jwk.x as string, "base64url")),
    privateKey,
  };
}

const jsonHeaders = { "content-type": "application/json" };

function authHeader(address: string) {
  return {
    authorization: `Bearer ${issueSessionToken(address, SECRET, Math.floor(Date.now() / 1000)).token}`,
  };
}

function receiptRpcMock(
  opts: { balance?: number; airdropFails?: boolean; sendFails?: boolean } = {},
) {
  const balance = opts.balance ?? 1_000_000_000;
  let sentWire = "";
  mockSolanaRpc((method, params) => {
    if (method === "getLatestBlockhash") {
      return {
        context: { slot: 1 },
        value: { blockhash: BLOCKHASH, lastValidBlockHeight: 999 },
      };
    }
    if (method === "getBalance") {
      return { context: { slot: 1 }, value: BigInt(balance) };
    }
    if (method === "requestAirdrop") {
      if (opts.airdropFails) throw new Error("airdrop failed");
      return "AirdropSig111111111111111111111111111111111111111111111";
    }
    if (method === "sendTransaction") {
      if (opts.sendFails) throw new Error("send failed");
      sentWire = params[0] as string;
      return "OnChainSig1111111111111111111111111111111111111111111111";
    }
    if (method === "getSignatureStatuses") {
      const st = (params[0] as string[])[0];
      if (st?.startsWith("3"))
        return {
          context: { slot: 1 },
          value: [{ err: { InstructionError: [0, "Custom"] }, slot: 1 }],
        };
      if (st?.startsWith("2")) return { context: { slot: 1 }, value: [null] };
      return {
        context: { slot: 1 },
        value: [{ err: null, confirmationStatus: "confirmed", slot: 2 }],
      };
    }
    throw new Error(`unexpected rpc ${method}`);
  });
  return () => sentWire;
}

const validBody = {
  kind: "group",
  label: "Alpha|crew",
  calls: 12,
  inUsd: 100,
  outUsd: 250,
  horizon: "7d",
  verdict: "no_cap",
  hash: "a".repeat(64),
};

beforeEach(() => {
  vi.stubEnv("SESSION_SECRET", SECRET);
  vi.stubEnv("FEE_PAYER_KEY", FEE_PAYER_KEY);
  vi.stubEnv("RECEIPT_CLUSTER", "devnet");
  vi.stubEnv("RECEIPT_RPC_URL", "https://api.devnet.solana.com");
  resetFeePayerCache();
  resetReceiptLimits();
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("receipt memo text", () => {
  it("formats each verdict and horizon", () => {
    const base = {
      kind: "picks" as const,
      label: "X",
      calls: 1,
      inUsd: 0,
      outUsd: 0,
      horizon: "1h" as const,
    };
    expect(buildReceiptMemo({ ...base, verdict: "no_cap" })).toContain(
      "| NO_CAP |",
    );
    expect(
      buildReceiptMemo({ ...base, horizon: "1d", verdict: "mid" }),
    ).toContain("(1d) | MID |");
    expect(
      buildReceiptMemo({ ...base, horizon: "7d", verdict: "cap" }),
    ).toContain("| CAP |");
    expect(buildReceiptMemo({ ...base, verdict: "too_few" })).toContain(
      "| TOO_FEW |",
    );
    expect(
      buildReceiptMemo({ ...base, verdict: "mid", hash: "b".repeat(64) }),
    ).toContain("bbbbbbbbbbbbbbbb");
    expect(buildReceiptMemo({ ...base, verdict: "no_cap" })).toContain("| -");
  });
});

describe("POST /v1/receipts/prepare", () => {
  it("503 when not configured", async () => {
    vi.stubEnv("FEE_PAYER_KEY", "");
    resetFeePayerCache();
    const res = await createApp().request("/v1/receipts/prepare", {
      method: "POST",
      headers: { ...jsonHeaders, ...authHeader(FEE_PAYER) },
      body: JSON.stringify(validBody),
    });
    expect(res.status).toBe(503);
    expect((await res.json()).error.code).toBe("not_configured");
  });

  it("cleans the label and returns a memo transaction", async () => {
    receiptRpcMock();
    const { address } = keyPair();
    const res = await createApp().request("/v1/receipts/prepare", {
      method: "POST",
      headers: { ...jsonHeaders, ...authHeader(address) },
      body: JSON.stringify(validBody),
    });
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body.memo).toBe(
      buildReceiptMemo({
        kind: "group",
        label: "Alphacrew",
        calls: 12,
        inUsd: 100,
        outUsd: 250,
        horizon: "7d",
        verdict: "no_cap",
        hash: "a".repeat(64),
      }),
    );
    expect(body.cluster).toBe("devnet");
    expect(body.transaction).toBeTypeOf("string");
    expect(body.ticket).toBeTypeOf("string");
  });

  it("rejects invalid fields", async () => {
    receiptRpcMock();
    const { address } = keyPair();
    const app = createApp();
    const headers = { ...jsonHeaders, ...authHeader(address) };
    const bad = async (payload: Record<string, unknown>) => {
      const res = await app.request("/v1/receipts/prepare", {
        method: "POST",
        headers,
        body: JSON.stringify(payload),
      });
      expect(res.status).toBe(400);
    };
    await bad({ ...validBody, label: "" });
    await bad({ ...validBody, label: "x".repeat(49) });
    await bad({ ...validBody, calls: 0 });
    await bad({ ...validBody, inUsd: -1 });
    await bad({ ...validBody, horizon: "2d" });
    await bad({ ...validBody, verdict: "nope" });
    await bad({ ...validBody, hash: "zz" });
  });

  it("429 after five receipts for one wallet in a day", async () => {
    receiptRpcMock();
    const { address } = keyPair();
    const app = createApp();
    const headers = { ...jsonHeaders, ...authHeader(address) };
    for (let i = 0; i < 5; i++) {
      const res = await app.request("/v1/receipts/prepare", {
        method: "POST",
        headers,
        body: JSON.stringify(validBody),
      });
      expect(res.status).toBe(200);
    }
    const sixth = await app.request("/v1/receipts/prepare", {
      method: "POST",
      headers,
      body: JSON.stringify(validBody),
    });
    expect(sixth.status).toBe(429);
  });

  it("429 when daily limits are exceeded", async () => {
    receiptRpcMock();
    vi.stubEnv("RECEIPT_DAILY_CAP", "1");
    const { address } = keyPair();
    const app = createApp();
    const headers = { ...jsonHeaders, ...authHeader(address) };
    const first = await app.request("/v1/receipts/prepare", {
      method: "POST",
      headers,
      body: JSON.stringify(validBody),
    });
    expect(first.status).toBe(200);
    const second = await app.request("/v1/receipts/prepare", {
      method: "POST",
      headers,
      body: JSON.stringify(validBody),
    });
    expect(second.status).toBe(429);
    expect((await second.json()).error.code).toBe("receipt_limit");
  });

  it("503 receipts_paused when fee payer cannot cover fees", async () => {
    receiptRpcMock({ balance: 0 });
    const { address } = keyPair();
    const res = await createApp().request("/v1/receipts/prepare", {
      method: "POST",
      headers: { ...jsonHeaders, ...authHeader(address) },
      body: JSON.stringify(validBody),
    });
    expect(res.status).toBe(503);
    expect((await res.json()).error.code).toBe("receipts_paused");
  });

  it("warns when devnet airdrop fails but still builds if balance is enough", async () => {
    let payerBalance = 1_000_000;
    mockSolanaRpc((method) => {
      if (method === "getLatestBlockhash") {
        return {
          context: { slot: 1 },
          value: { blockhash: BLOCKHASH, lastValidBlockHeight: 999 },
        };
      }
      if (method === "getBalance")
        return { context: { slot: 1 }, value: payerBalance };
      if (method === "requestAirdrop") throw new Error("airdrop failed");
      throw new Error(`unexpected ${method}`);
    });
    const { address } = keyPair();
    const res = await createApp().request("/v1/receipts/prepare", {
      method: "POST",
      headers: { ...jsonHeaders, ...authHeader(address) },
      body: JSON.stringify(validBody),
    });
    expect(res.status).toBe(200);
    expect((await res.json()).warning).toContain("airdrop failed");
  });
});

describe("POST /v1/receipts/submit", () => {
  async function preparedPair() {
    const wallet = await generateKeyPairSigner();
    receiptRpcMock();
    const prep = await createApp().request("/v1/receipts/prepare", {
      method: "POST",
      headers: { ...jsonHeaders, ...authHeader(wallet.address) },
      body: JSON.stringify(validBody),
    });
    const body = await prep.json();
    return { wallet, body };
  }

  it("submits a wallet-signed receipt with both signatures on the wire", async () => {
    const getSent = receiptRpcMock();
    const wallet = await generateKeyPairSigner();
    const prep = await createApp().request("/v1/receipts/prepare", {
      method: "POST",
      headers: { ...jsonHeaders, ...authHeader(wallet.address) },
      body: JSON.stringify(validBody),
    });
    const prepared = await prep.json();
    const unsigned = getTransactionDecoder().decode(
      Buffer.from(prepared.transaction, "base64"),
    );
    const signed = await partiallySignTransaction([wallet.keyPair], unsigned);
    const wire = getBase64EncodedWireTransaction(signed);

    const res = await createApp().request("/v1/receipts/submit", {
      method: "POST",
      headers: { ...jsonHeaders, ...authHeader(wallet.address) },
      body: JSON.stringify({ transaction: wire, ticket: prepared.ticket }),
    });
    expect(res.status).toBe(200);
    const out = await res.json();
    expect(out.explorerUrl).toContain("cluster=devnet");
    const sent = getTransactionDecoder().decode(
      Buffer.from(getSent(), "base64"),
    );
    expect(sent.signatures[wallet.address]).toBeTruthy();
    expect(
      sent.signatures[FEE_PAYER as keyof typeof sent.signatures],
    ).toBeTruthy();
  });

  it("400 bad_receipt for tampered memo, wrong wallet, expired ticket, wrong message, wrong session", async () => {
    const { wallet, body } = await preparedPair();
    const { pipe } = await import("@solana/functional");
    const { createNoopSigner } = await import("@solana/signers");
    const { getAddMemoInstruction, LEGACY_MEMO_PROGRAM_ADDRESS_V3 } =
      await import("@solana-program/memo");
    const {
      appendTransactionMessageInstruction,
      createTransactionMessage,
      decompileTransactionMessage,
      getCompiledTransactionMessageDecoder,
      setTransactionMessageFeePayer,
      setTransactionMessageLifetimeUsingBlockhash,
    } = await import("@solana/transaction-messages");
    const { compileTransaction } = await import("@solana/transactions");
    const { address } = await import("@solana/kit");

    const unsigned = getTransactionDecoder().decode(
      Buffer.from(body.transaction, "base64"),
    );
    const signed = await partiallySignTransaction([wallet.keyPair], unsigned);
    const wire = getBase64EncodedWireTransaction(signed);

    const submit = async (tx: string, ticket: string, who: string) =>
      createApp().request("/v1/receipts/submit", {
        method: "POST",
        headers: { ...jsonHeaders, ...authHeader(who) },
        body: JSON.stringify({ transaction: tx, ticket }),
      });

    const compiled = getCompiledTransactionMessageDecoder().decode(
      unsigned.messageBytes,
    );
    const decoded = decompileTransactionMessage(compiled);
    const alteredIx = getAddMemoInstruction(
      {
        memo: "NO CAP v1 | tampered",
        signers: [createNoopSigner(address(wallet.address))],
      },
      { programAddress: LEGACY_MEMO_PROGRAM_ADDRESS_V3 },
    );
    const tamperedMsg = pipe(
      createTransactionMessage({ version: "legacy" }),
      (m) => setTransactionMessageFeePayer(decoded.feePayer!.address, m),
      (m) =>
        setTransactionMessageLifetimeUsingBlockhash(
          decoded.lifetimeConstraint as never,
          m,
        ),
      (m) => appendTransactionMessageInstruction(alteredIx, m),
    );
    const tamperedTx = compileTransaction(tamperedMsg);
    const tamperedSigned = await partiallySignTransaction(
      [wallet.keyPair],
      tamperedTx,
    );
    const tamperedWire = getBase64EncodedWireTransaction(tamperedSigned);
    expect(
      (await submit(tamperedWire, body.ticket, wallet.address)).status,
    ).toBe(400);

    const decodedWire = getTransactionDecoder().decode(
      Buffer.from(wire, "base64"),
    );
    const wrongWire = getBase64EncodedWireTransaction({
      ...decodedWire,
      signatures: {
        ...decodedWire.signatures,
        [wallet.address]: new Uint8Array(64).fill(9),
      },
    });
    expect((await submit(wrongWire, body.ticket, wallet.address)).status).toBe(
      400,
    );

    const expiredTicket = issueReceiptTicket(
      SECRET,
      unsigned.messageBytes,
      wallet.address,
      1,
    );
    expect((await submit(wire, expiredTicket, wallet.address)).status).toBe(
      400,
    );

    const otherTicket = issueReceiptTicket(
      SECRET,
      tamperedTx.messageBytes,
      wallet.address,
      Math.floor(Date.now() / 1000) + RECEIPT_TICKET_TTL_SEC,
    );
    expect((await submit(wire, otherTicket, wallet.address)).status).toBe(400);

    const sessionOther = await generateKeyPairSigner();
    expect((await submit(wire, body.ticket, sessionOther.address)).status).toBe(
      400,
    );
  });
});

describe("GET /v1/receipts/status/:signature", () => {
  it("returns confirmed, pending, and failed", async () => {
    receiptRpcMock();
    const app = createApp();
    const confirmedSig =
      "5VERv8NRvkbJ4UmmkQrFmMfZxFGsq2W2KdTVShF5MF3i15kqEX9rJpnyiPd52B5CNRR4s2pQKiH3grvGksHnCxo9";
    const pendingSig = "2".repeat(88);
    const failSig = "3".repeat(88);
    const ok = await app.request(`/v1/receipts/status/${confirmedSig}`);
    expect((await ok.json()).status).toBe("confirmed");
    const pending = await app.request(`/v1/receipts/status/${pendingSig}`);
    expect((await pending.json()).status).toBe("pending");
    const failed = await app.request(`/v1/receipts/status/${failSig}`);
    expect((await failed.json()).status).toBe("failed");
  });
});
