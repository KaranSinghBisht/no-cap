import {
  createHmac,
  createPublicKey,
  randomBytes,
  timingSafeEqual,
  verify as verifyEd25519,
} from "node:crypto";
import { AppError } from "./errors.js";
import { base58Decode } from "./validate.js";

export const STATEMENT =
  "Sign in to No Cap. This only proves you own this wallet. It costs nothing and moves no funds.";

export const NONCE_TTL_MS = 5 * 60 * 1000;
export const SESSION_TTL_SEC = 24 * 3600;

const RANDOM_LEN = 16;
const TIMESTAMP_LEN = 8;
const ADDRESS_LEN = 32;
const MAC_LEN = 32;
const NONCE_LEN = RANDOM_LEN + TIMESTAMP_LEN + MAC_LEN;
/** Sign-In With Solana nonces must be alphanumeric (wallet libraries reject anything else), so ours is hex. */
const NONCE_HEX = new RegExp(`^[0-9a-f]{${NONCE_LEN * 2}}$`);

/** RFC 8410 SPKI DER prefix for a raw 32-byte ed25519 public key. */
const ED25519_SPKI_PREFIX = Buffer.from("302a300506032b6570032100", "hex");

export interface SiwsFields {
  domain: string;
  /** Left out when the nonce is not bound to a wallet. The wallet inserts the address before it signs. */
  address?: string;
  statement: string;
  uri: string;
  nonce: string;
  issuedAt: string;
  expirationTime: string;
}

export function siwsDomain(): string {
  return process.env.SIWS_DOMAIN || "nocap.app";
}

export function siwsUri(): string {
  return process.env.SIWS_URI || "https://nocap.app";
}

export function getSessionSecret(): string | null {
  return process.env.SESSION_SECRET || null;
}

/** Throws 503 `not_configured` when SESSION_SECRET is unset. */
export function requireSecret(): string {
  const secret = getSessionSecret();
  if (!secret) throw new AppError(503, "not_configured", "Sign-in is not configured.");
  return secret;
}

const toBase64Url = (bytes: Uint8Array): string => Buffer.from(bytes).toString("base64url");
const fromBase64Url = (s: string): Buffer => Buffer.from(s, "base64url");

/** Accepts standard base64 or base64url; Node's decoder is lenient about padding. */
export function decodeBase64(s: string): Buffer {
  return Buffer.from(s.replace(/-/g, "+").replace(/_/g, "/"), "base64");
}

function hmac(secret: string, data: Uint8Array): Buffer {
  return createHmac("sha256", secret).update(data).digest();
}

export function buildMessage(fields: SiwsFields): string {
  const lines = [`${fields.domain} wants you to sign in with your Solana account:`];
  if (fields.address) lines.push(fields.address);
  lines.push(
    "",
    fields.statement,
    "",
    `URI: ${fields.uri}`,
    "Version: 1",
    "Chain ID: mainnet",
    `Nonce: ${fields.nonce}`,
    `Issued At: ${fields.issuedAt}`,
    `Expiration Time: ${fields.expirationTime}`,
  );
  return lines.join("\n");
}

/**
 * Stateless nonce, hex: 16 random bytes and the issue time, then an HMAC.
 * With an address, the HMAC also covers that address, so the nonce only works for that wallet.
 * With null, the HMAC covers the random bytes and the issue time only.
 */
export function createNonce(address: string | null, issuedAtMs: number, secret: string): string {
  const body = nonceBody(issuedAtMs);
  const material = address === null ? body : Buffer.concat([body, requireAddress(address)]);
  return Buffer.concat([body, hmac(secret, material)]).toString("hex");
}

function nonceBody(issuedAtMs: number): Buffer {
  const timestamp = Buffer.alloc(TIMESTAMP_LEN);
  timestamp.writeBigUInt64BE(BigInt(Math.floor(issuedAtMs / 1000)));
  return Buffer.concat([randomBytes(RANDOM_LEN), timestamp]);
}

function requireAddress(address: string): Buffer {
  const decoded = base58Decode(address);
  if (!decoded || decoded.length !== ADDRESS_LEN) {
    throw new AppError(400, "bad_request", "Invalid address.");
  }
  return Buffer.from(decoded);
}

export type NonceResult = { ok: true } | { ok: false; expired: boolean };

/** Accepts a nonce bound to `address`, or one issued with no address. A bad MAC is not reported as expired. */
export function verifyNonce(nonce: string, address: string, secret: string, nowMs: number): NonceResult {
  if (!NONCE_HEX.test(nonce)) return { ok: false, expired: false };
  const addressBytes = base58Decode(address);
  if (!addressBytes || addressBytes.length !== ADDRESS_LEN) return { ok: false, expired: false };
  const bytes = Buffer.from(nonce, "hex");
  const body = bytes.subarray(0, RANDOM_LEN + TIMESTAMP_LEN);
  const mac = bytes.subarray(RANDOM_LEN + TIMESTAMP_LEN);
  const bound = hmac(secret, Buffer.concat([body, Buffer.from(addressBytes)]));
  const open = hmac(secret, body);
  if (!sameMac(mac, bound) && !sameMac(mac, open)) return { ok: false, expired: false };
  const issuedAtMs = Number(body.subarray(RANDOM_LEN).readBigUInt64BE()) * 1000;
  if (issuedAtMs > nowMs || nowMs - issuedAtMs >= NONCE_TTL_MS) return { ok: false, expired: true };
  return { ok: true };
}

function sameMac(mac: Uint8Array, expected: Uint8Array): boolean {
  return mac.length === expected.length && timingSafeEqual(mac, expected);
}

export interface SessionPayload {
  sub: string;
  iat: number;
  exp: number;
}

export function issueSessionToken(address: string, secret: string, nowSec: number): { token: string; expiresAt: number } {
  const payload: SessionPayload = { sub: address, iat: nowSec, exp: nowSec + SESSION_TTL_SEC };
  const json = Buffer.from(JSON.stringify(payload), "utf8");
  return { token: `v1.${toBase64Url(json)}.${toBase64Url(hmac(secret, json))}`, expiresAt: payload.exp };
}

export function verifySessionToken(token: string, secret: string, nowSec: number): string | null {
  const parts = token.split(".");
  if (parts.length !== 3 || parts[0] !== "v1") return null;
  const json = fromBase64Url(parts[1] ?? "");
  const mac = fromBase64Url(parts[2] ?? "");
  // Accept only the canonical encoding: base64url's last character carries padding bits a decoder ignores.
  if (parts[2] !== toBase64Url(mac) || parts[1] !== toBase64Url(json)) return null;
  if (json.length === 0 || mac.length !== MAC_LEN || !timingSafeEqual(mac, hmac(secret, json))) return null;
  let payload: SessionPayload;
  try {
    payload = JSON.parse(json.toString("utf8")) as SessionPayload;
  } catch {
    return null;
  }
  if (typeof payload.sub !== "string" || typeof payload.iat !== "number" || typeof payload.exp !== "number") return null;
  if (payload.exp <= nowSec) return null;
  return payload.sub;
}

export interface ParsedMessage {
  domainLine: string;
  addressLine: string;
  nonce: string;
  expirationTime: string;
}

/** Parses SIWS text by lines; the optional key/value lines may appear in any order. */
export function parseMessage(text: string): ParsedMessage | null {
  const lines = text.split(/\r?\n/);
  const domainLine = (lines[0] ?? "").trim();
  const addressLine = (lines[1] ?? "").trim();
  if (!domainLine || !addressLine) return null;
  let nonce: string | null = null;
  let expirationTime: string | null = null;
  for (const raw of lines.slice(2)) {
    const line = raw.trim();
    if (line.startsWith("Nonce:")) nonce = line.slice("Nonce:".length).trim();
    else if (line.startsWith("Expiration Time:")) expirationTime = line.slice("Expiration Time:".length).trim();
  }
  if (nonce === null || expirationTime === null) return null;
  return { domainLine, addressLine, nonce, expirationTime };
}

export function verifySignature(messageBytes: Uint8Array, signatureB64: string, address: string): boolean {
  const signature = decodeBase64(signatureB64);
  if (signature.length !== 64) return false;
  const raw = base58Decode(address);
  if (!raw || raw.length !== ADDRESS_LEN) return false;
  let publicKey: ReturnType<typeof createPublicKey>;
  try {
    publicKey = createPublicKey({ key: Buffer.concat([ED25519_SPKI_PREFIX, Buffer.from(raw)]), format: "der", type: "spki" });
  } catch {
    return false;
  }
  try {
    return verifyEd25519(null, messageBytes, publicKey, signature);
  } catch {
    return false;
  }
}
