import { Hono } from "hono";
import { badRequest, errorBody } from "../lib/errors.js";
import {
  NONCE_TTL_MS,
  STATEMENT,
  buildMessage,
  createNonce,
  decodeBase64,
  issueSessionToken,
  parseMessage,
  requireSecret,
  siwsDomain,
  siwsUri,
  verifyNonce,
  verifySignature,
} from "../lib/siws.js";
import { isSolanaAddress } from "../lib/validate.js";

export const authRoute = new Hono();

type FailCode = "bad_signature" | "expired" | "bad_message";

const FAIL: Record<FailCode, string> = {
  bad_signature: "Invalid signature.",
  expired: "The sign-in request has expired.",
  bad_message: "The signed message is invalid.",
};

const domainLine = (domain: string) => `${domain} wants you to sign in with your Solana account:`;

/** Missing or null address means an unbound nonce. A present but invalid address is a 400. */
function startAddress(body: { address?: unknown } | null): string | null {
  if (body == null || body.address == null) return null;
  if (typeof body.address !== "string" || !isSolanaAddress(body.address)) throw badRequest("Invalid address.");
  return body.address;
}

authRoute.post("/start", async (c) => {
  const secret = requireSecret();
  const raw = (await c.req.json().catch(() => null)) as { address?: unknown } | null;
  const address = startAddress(raw);
  const nowMs = Date.now();
  const issuedAt = new Date(nowMs).toISOString();
  const expirationTime = new Date(nowMs + NONCE_TTL_MS).toISOString();
  const domain = siwsDomain();
  const uri = siwsUri();
  const nonce = createNonce(address, nowMs, secret);
  const message = buildMessage({
    domain,
    ...(address ? { address } : {}),
    statement: STATEMENT,
    uri,
    nonce,
    issuedAt,
    expirationTime,
  });
  return c.json({
    domain,
    statement: STATEMENT,
    uri,
    version: "1",
    chainId: "mainnet",
    nonce,
    issuedAt,
    expirationTime,
    message,
  });
});

authRoute.post("/verify", async (c) => {
  const secret = requireSecret();
  const nowMs = Date.now();
  const body = (await c.req.json().catch(() => null)) as {
    address?: unknown;
    signedMessage?: unknown;
    signature?: unknown;
  } | null;
  const address = typeof body?.address === "string" ? body.address : "";
  const signedMessage = typeof body?.signedMessage === "string" ? body.signedMessage : "";
  const signature = typeof body?.signature === "string" ? body.signature : "";
  if (!isSolanaAddress(address) || !signedMessage || !signature) {
    return c.json(errorBody("bad_message", FAIL.bad_message), 401);
  }

  const messageBytes = decodeBase64(signedMessage);
  const parsed = parseMessage(messageBytes.toString("utf8"));
  if (!parsed) return c.json(errorBody("bad_message", FAIL.bad_message), 401);
  if (parsed.domainLine !== domainLine(siwsDomain())) return c.json(errorBody("bad_message", FAIL.bad_message), 401);
  if (parsed.addressLine !== address) return c.json(errorBody("bad_message", FAIL.bad_message), 401);

  const nonceCheck = verifyNonce(parsed.nonce, address, secret, nowMs);
  if (!nonceCheck.ok) {
    return c.json(errorBody(nonceCheck.expired ? "expired" : "bad_message", FAIL[nonceCheck.expired ? "expired" : "bad_message"]), 401);
  }

  const expirationMs = Date.parse(parsed.expirationTime);
  if (Number.isNaN(expirationMs) || expirationMs <= nowMs) {
    return c.json(errorBody("expired", FAIL.expired), 401);
  }

  if (!verifySignature(messageBytes, signature, address)) {
    return c.json(errorBody("bad_signature", FAIL.bad_signature), 401);
  }

  const { token, expiresAt } = issueSessionToken(address, secret, Math.floor(nowMs / 1000));
  return c.json({ token, expiresAt });
});
