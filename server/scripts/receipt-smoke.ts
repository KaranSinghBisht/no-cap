// Live check of sign-in, Seeker status and a receipt, against a running server, with a throwaway wallet.
//   npx tsx scripts/receipt-smoke.ts [base-url]
// It needs no secrets: it creates a key pair, signs in with it, and signs the receipt the server prepares.
import { generateKeyPairSync, sign as edSign } from "node:crypto";
import { getTransactionDecoder, getTransactionEncoder } from "@solana/transactions";
import type { Address, SignatureBytes } from "@solana/kit";

const base = process.argv[2] ?? "https://no-cap-server.vercel.app";
const ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz";

function base58(bytes: Uint8Array): string {
  let n = 0n;
  for (const b of bytes) n = (n << 8n) | BigInt(b);
  let out = "";
  while (n > 0n) {
    out = ALPHABET[Number(n % 58n)] + out;
    n /= 58n;
  }
  for (const b of bytes) {
    if (b !== 0) break;
    out = "1" + out;
  }
  return out;
}

async function call(method: string, path: string, body?: unknown, token?: string): Promise<any> {
  const res = await fetch(base + path, {
    method,
    headers: {
      ...(body ? { "content-type": "application/json" } : {}),
      ...(token ? { authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const json = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${JSON.stringify(json)}`);
  return json;
}

async function main(): Promise<void> {
  const { publicKey, privateKey } = generateKeyPairSync("ed25519");
  const pub = publicKey.export({ type: "spki", format: "der" }).subarray(-32);
  const wallet = base58(pub);
  process.stdout.write(`wallet ${wallet}\n`);

  const start = await call("POST", "/v1/auth/start", { address: wallet });
  const message = Buffer.from(start.message, "utf8");
  const session = await call("POST", "/v1/auth/verify", {
    address: wallet,
    signedMessage: message.toString("base64"),
    signature: edSign(null, message, privateKey).toString("base64"),
  });
  process.stdout.write("signed in\n");

  try {
    const seeker = await call("GET", "/v1/wallet/seeker", undefined, session.token);
    process.stdout.write(`seeker: genesis=${seeker.seekerGenesis} skr=${seeker.skr}\n`);
  } catch (e) {
    // A local validator has no mainnet tokens to look up; the receipt check still runs.
    process.stdout.write(`seeker: ${e instanceof Error ? e.message : String(e)}\n`);
  }

  const prepared = await call(
    "POST",
    "/v1/receipts/prepare",
    { kind: "group", label: "Smoke test", calls: 12, inUsd: 120, outUsd: 96, horizon: "1d", verdict: "cap" },
    session.token,
  );
  process.stdout.write(`prepared on ${prepared.cluster}: ${prepared.memo}\n`);

  const tx = getTransactionDecoder().decode(Buffer.from(prepared.transaction, "base64"));
  const signature = new Uint8Array(edSign(null, Buffer.from(tx.messageBytes), privateKey)) as SignatureBytes;
  const signed = { ...tx, signatures: { ...tx.signatures, [wallet as Address]: signature } };
  const wire = Buffer.from(getTransactionEncoder().encode(signed)).toString("base64");

  const sent = await call("POST", "/v1/receipts/submit", { transaction: wire, ticket: prepared.ticket }, session.token);
  process.stdout.write(`sent: ${sent.explorerUrl}\n`);

  for (let i = 0; i < 20; i++) {
    await new Promise((r) => setTimeout(r, 3000));
    const { status } = await call("GET", `/v1/receipts/status/${sent.signature}`);
    process.stdout.write(`status: ${status}\n`);
    if (status !== "pending") return;
  }
}

main().catch((e) => {
  process.stderr.write(`${e instanceof Error ? e.message : String(e)}\n`);
  process.exit(1);
});
