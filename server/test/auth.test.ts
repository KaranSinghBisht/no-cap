import { generateKeyPairSync, sign as signEd25519, type KeyObject } from "node:crypto";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createApp } from "../src/app.js";
import {
  STATEMENT,
  buildMessage,
  createNonce,
  issueSessionToken,
  verifyNonce,
  verifySessionToken,
} from "../src/lib/siws.js";

const SECRET = "test-session-secret";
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
  return { address: base58Encode(Buffer.from(jwk.x as string, "base64url")), privateKey };
}

const signMessage = (text: string, privateKey: KeyObject): string =>
  signEd25519(null, Buffer.from(text, "utf8"), privateKey).toString("base64");

const jsonHeaders = { "content-type": "application/json" };

function signedVerify(address: string, privateKey: KeyObject, message: string) {
  return {
    address,
    signedMessage: Buffer.from(message, "utf8").toString("base64"),
    signature: signMessage(message, privateKey),
  };
}

async function verify(body: unknown) {
  return createApp().request("/v1/auth/verify", { method: "POST", headers: jsonHeaders, body: JSON.stringify(body) });
}

/** One hex digit flipped, so the nonce stays alphanumeric but the MAC no longer matches. */
function flipHex(nonce: string): string {
  const at = 80;
  const flipped = ((parseInt(nonce[at] ?? "0", 16) ^ 1) & 0xf).toString(16);
  return nonce.slice(0, at) + flipped + nonce.slice(at + 1);
}

function messageAt(address: string, nonce: string, issuedAtMs: number): string {
  return buildMessage({
    domain: "nocap.app",
    address,
    statement: STATEMENT,
    uri: "https://nocap.app",
    nonce,
    issuedAt: new Date(issuedAtMs).toISOString(),
    expirationTime: new Date(issuedAtMs + 5 * 60 * 1000).toISOString(),
  });
}

/** A valid nonce + message for `address`, optionally issued at a custom time. */
function freshMessage(address: string, issuedAtMs = Date.now()): string {
  return messageAt(address, createNonce(address, issuedAtMs, SECRET), issuedAtMs);
}

function startRequest(body?: string) {
  return createApp().request("/v1/auth/start", {
    method: "POST",
    headers: body === undefined ? undefined : jsonHeaders,
    body,
  });
}

beforeEach(() => {
  vi.stubEnv("SESSION_SECRET", SECRET);
  vi.stubEnv("SIWS_DOMAIN", "nocap.app");
  vi.stubEnv("SIWS_URI", "https://nocap.app");
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("auth start", () => {
  it("returns the SIWS fields and a valid message", async () => {
    const { address } = keyPair();
    const res = await createApp().request("/v1/auth/start", { method: "POST", headers: jsonHeaders, body: JSON.stringify({ address }) });
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body.domain).toBe("nocap.app");
    expect(body.statement).toBe(STATEMENT);
    expect(body.uri).toBe("https://nocap.app");
    expect(body.version).toBe("1");
    expect(body.chainId).toBe("mainnet");
    expect(body.message).toBe(
      `nocap.app wants you to sign in with your Solana account:\n${address}\n\n${STATEMENT}\n\nURI: https://nocap.app\nVersion: 1\nChain ID: mainnet\nNonce: ${body.nonce}\nIssued At: ${body.issuedAt}\nExpiration Time: ${body.expirationTime}`,
    );
    expect(verifyNonce(body.nonce, address, SECRET, Date.now())).toEqual({ ok: true });
  });

  it("rejects an invalid address with 400", async () => {
    const res = await createApp().request("/v1/auth/start", { method: "POST", headers: jsonHeaders, body: JSON.stringify({ address: "nope" }) });
    expect(res.status).toBe(400);
    expect((await res.json()).error.code).toBe("bad_request");
    const blank = await startRequest(JSON.stringify({ address: "" }));
    expect(blank.status).toBe(400);
  });

  it("omits the address when the body is empty or has no address", async () => {
    for (const body of ["{}", "", undefined] as const) {
      const res = await startRequest(body);
      expect(res.status).toBe(200);
      const started = await res.json();
      expect(started.address).toBeUndefined();
      expect(started.message).toBe(
        `nocap.app wants you to sign in with your Solana account:\n\n${STATEMENT}\n\nURI: https://nocap.app\nVersion: 1\nChain ID: mainnet\nNonce: ${started.nonce}\nIssued At: ${started.issuedAt}\nExpiration Time: ${started.expirationTime}`,
      );
      expect(started.nonce).toMatch(/^[0-9a-f]{112}$/);
      expect(verifyNonce(started.nonce, keyPair().address, SECRET, Date.now())).toEqual({ ok: true });
    }
  });

  it("503 not_configured without SESSION_SECRET", async () => {
    vi.stubEnv("SESSION_SECRET", "");
    const { address } = keyPair();
    const res = await createApp().request("/v1/auth/start", { method: "POST", headers: jsonHeaders, body: JSON.stringify({ address }) });
    expect(res.status).toBe(503);
    expect((await res.json()).error.code).toBe("not_configured");
  });
});

describe("nonce", () => {
  it("is alphanumeric hex, as Sign-In With Solana wallet libraries require", () => {
    const { address } = keyPair();
    expect(createNonce(address, Date.now(), SECRET)).toMatch(/^[0-9a-f]{112}$/);
  });

  it("accepts a valid nonce", () => {
    const { address } = keyPair();
    expect(verifyNonce(createNonce(address, Date.now(), SECRET), address, SECRET, Date.now())).toEqual({ ok: true });
  });

  it("rejects an expired nonce", () => {
    const { address } = keyPair();
    const nonce = createNonce(address, Date.now() - 10 * 60 * 1000, SECRET);
    expect(verifyNonce(nonce, address, SECRET, Date.now())).toEqual({ ok: false, expired: true });
  });

  it("rejects a nonce minted for a different address", () => {
    const { address } = keyPair();
    const { address: other } = keyPair();
    const nonce = createNonce(address, Date.now(), SECRET);
    expect(verifyNonce(nonce, other, SECRET, Date.now())).toEqual({ ok: false, expired: false });
  });

  it("rejects a tampered nonce", () => {
    const { address } = keyPair();
    const nonce = createNonce(address, Date.now(), SECRET);
    const tampered = nonce.slice(0, 10) + (nonce[10] === "A" ? "B" : "A") + nonce.slice(11);
    expect(verifyNonce(tampered, address, SECRET, Date.now()).ok).toBe(false);
    expect(flipHex(nonce)).toMatch(/^[0-9a-f]{112}$/);
    expect(verifyNonce(flipHex(nonce), address, SECRET, Date.now())).toEqual({ ok: false, expired: false });
  });

  it("accepts an unbound nonce for any address, and rejects tampering and expiry", () => {
    const now = Date.now();
    const { address } = keyPair();
    const { address: other } = keyPair();
    const nonce = createNonce(null, now, SECRET);
    expect(nonce).toMatch(/^[0-9a-f]{112}$/);
    expect(verifyNonce(nonce, address, SECRET, now)).toEqual({ ok: true });
    expect(verifyNonce(nonce, other, SECRET, now)).toEqual({ ok: true });
    expect(verifyNonce(flipHex(nonce), address, SECRET, now)).toEqual({ ok: false, expired: false });
    const old = createNonce(null, now - 10 * 60 * 1000, SECRET);
    expect(verifyNonce(old, address, SECRET, now)).toEqual({ ok: false, expired: true });
  });
});

describe("verify", () => {
  it("verifies a good signature and returns a token", async () => {
    const { address, privateKey } = keyPair();
    const res = await verify(signedVerify(address, privateKey, freshMessage(address)));
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(typeof body.token).toBe("string");
    expect(body.token.startsWith("v1.")).toBe(true);
    expect(typeof body.expiresAt).toBe("number");
  });

  it("accepts a wallet variant with the optional lines reordered", async () => {
    const { address, privateKey } = keyPair();
    const nonce = createNonce(address, Date.now(), SECRET);
    const issuedAt = new Date(Date.now()).toISOString();
    const expirationTime = new Date(Date.now() + 5 * 60 * 1000).toISOString();
    const variant = [
      "nocap.app wants you to sign in with your Solana account:",
      address,
      "",
      STATEMENT,
      "",
      "URI: https://nocap.app",
      "Chain ID: mainnet",
      "Version: 1",
      `Nonce: ${nonce}`,
      `Expiration Time: ${expirationTime}`,
      `Issued At: ${issuedAt}`,
    ].join("\n");
    const res = await verify(signedVerify(address, privateKey, variant));
    expect(res.status).toBe(200);
  });

  it("rejects a message missing the nonce and expiration lines", async () => {
    const { address, privateKey } = keyPair();
    const missing = [
      "nocap.app wants you to sign in with your Solana account:",
      address,
      "",
      STATEMENT,
      "",
      "URI: https://nocap.app",
      "Version: 1",
      "Chain ID: mainnet",
    ].join("\n");
    const res = await verify(signedVerify(address, privateKey, missing));
    expect(res.status).toBe(401);
    expect((await res.json()).error.code).toBe("bad_message");
  });

  it("rejects an expired nonce with 401 expired", async () => {
    const { address, privateKey } = keyPair();
    const res = await verify(signedVerify(address, privateKey, freshMessage(address, Date.now() - 10 * 60 * 1000)));
    expect(res.status).toBe(401);
    expect((await res.json()).error.code).toBe("expired");
  });

  it("verifies an unbound nonce when the message names the signing address", async () => {
    const { address, privateKey } = keyPair();
    const startRes = await startRequest("{}");
    expect(startRes.status).toBe(200);
    const started = await startRes.json();
    const message = buildMessage({
      domain: started.domain,
      address,
      statement: started.statement,
      uri: started.uri,
      nonce: started.nonce,
      issuedAt: started.issuedAt,
      expirationTime: started.expirationTime,
    });
    const res = await verify(signedVerify(address, privateKey, message));
    expect(res.status).toBe(200);
    expect((await res.json()).token.startsWith("v1.")).toBe(true);
  });

  it("rejects a tampered or expired unbound nonce, and a mismatched address line", async () => {
    const { address, privateKey } = keyPair();
    const { address: other } = keyPair();
    const now = Date.now();
    const tampered = messageAt(address, flipHex(createNonce(null, now, SECRET)), now);
    const tamperRes = await verify(signedVerify(address, privateKey, tampered));
    expect(tamperRes.status).toBe(401);
    expect((await tamperRes.json()).error.code).toBe("bad_message");

    const expiredAt = now - 10 * 60 * 1000;
    const expired = messageAt(address, createNonce(null, expiredAt, SECRET), expiredAt);
    const expiredRes = await verify(signedVerify(address, privateKey, expired));
    expect(expiredRes.status).toBe(401);
    expect((await expiredRes.json()).error.code).toBe("expired");

    const mismatched = messageAt(other, createNonce(null, now, SECRET), now);
    const mismatchRes = await verify(signedVerify(address, privateKey, mismatched));
    expect(mismatchRes.status).toBe(401);
    expect((await mismatchRes.json()).error.code).toBe("bad_message");
  });

  it("rejects a bound nonce used for a different address", async () => {
    const { address } = keyPair();
    const { address: other, privateKey } = keyPair();
    const now = Date.now();
    const message = messageAt(other, createNonce(address, now, SECRET), now);
    const res = await verify(signedVerify(other, privateKey, message));
    expect(res.status).toBe(401);
    expect((await res.json()).error.code).toBe("bad_message");
  });

  it("rejects a signature with a flipped byte", async () => {
    const { address, privateKey } = keyPair();
    const body = signedVerify(address, privateKey, freshMessage(address));
    const flipped = Buffer.from(body.signature, "base64");
    flipped[0] = flipped[0]! ^ 0xff;
    const res = await verify({ ...body, signature: flipped.toString("base64") });
    expect(res.status).toBe(401);
    expect((await res.json()).error.code).toBe("bad_signature");
  });

  it("rejects a signature from the wrong key", async () => {
    const { address } = keyPair();
    const { privateKey: otherKey } = keyPair();
    const res = await verify(signedVerify(address, otherKey, freshMessage(address)));
    expect(res.status).toBe(401);
    expect((await res.json()).error.code).toBe("bad_signature");
  });

  it("rejects a domain mismatch", async () => {
    const { address, privateKey } = keyPair();
    const nonce = createNonce(address, Date.now(), SECRET);
    const badDomain = buildMessage({
      domain: "evil.example",
      address,
      statement: STATEMENT,
      uri: "https://nocap.app",
      nonce,
      issuedAt: new Date(Date.now()).toISOString(),
      expirationTime: new Date(Date.now() + 5 * 60 * 1000).toISOString(),
    });
    const res = await verify(signedVerify(address, privateKey, badDomain));
    expect(res.status).toBe(401);
    expect((await res.json()).error.code).toBe("bad_message");
  });

  it("503 not_configured without SESSION_SECRET", async () => {
    vi.stubEnv("SESSION_SECRET", "");
    const res = await verify({ address: "So11111111111111111111111111111111111111112", signedMessage: "a", signature: "b" });
    expect(res.status).toBe(503);
    expect((await res.json()).error.code).toBe("not_configured");
  });
});

describe("session token", () => {
  it("accepts a valid token", () => {
    const { address } = keyPair();
    const now = Math.floor(Date.now() / 1000);
    const { token, expiresAt } = issueSessionToken(address, SECRET, now);
    expect(expiresAt).toBe(now + 24 * 3600);
    expect(verifySessionToken(token, SECRET, now + 1)).toBe(address);
  });

  it("rejects an expired token", () => {
    const { address } = keyPair();
    const now = Math.floor(Date.now() / 1000);
    const { token } = issueSessionToken(address, SECRET, now - 24 * 3600 - 1);
    expect(verifySessionToken(token, SECRET, now)).toBeNull();
  });

  it("rejects a tampered token", () => {
    const { address } = keyPair();
    const now = Math.floor(Date.now() / 1000);
    const parts = issueSessionToken(address, SECRET, now).token.split(".");
    const mac = parts[2]!;
    const mid = Math.floor(mac.length / 2);
    const flipped = `${mac.slice(0, mid)}${mac[mid] === "A" ? "B" : "A"}${mac.slice(mid + 1)}`;
    expect(verifySessionToken(`${parts[0]}.${parts[1]}.${flipped}`, SECRET, now)).toBeNull();
    // A different encoding of the same bytes (padding bits in the last character) is refused too.
    const last = mac[mac.length - 1]!;
    const alias = String.fromCharCode(last.charCodeAt(0) ^ 1);
    if (/[A-Za-z0-9_-]/.test(alias)) {
      expect(verifySessionToken(`${parts[0]}.${parts[1]}.${mac.slice(0, -1)}${alias}`, SECRET, now)).toBeNull();
    }
  });

  it("rejects a missing or malformed token", () => {
    const now = Math.floor(Date.now() / 1000);
    expect(verifySessionToken("", SECRET, now)).toBeNull();
    expect(verifySessionToken("v1.abc", SECRET, now)).toBeNull();
    expect(verifySessionToken("v1.abc.def", SECRET, now)).toBeNull();
  });
});
