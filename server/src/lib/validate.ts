import { badRequest } from "./errors.js";

const ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz";
const MIN_MINUTE = Math.floor(Date.UTC(2021, 0, 1) / 60000);

/** Decoded bytes of a base58 string, or null if it has invalid characters. */
export function base58Decode(s: string): Uint8Array | null {
  const bytes: number[] = [];
  for (const ch of s) {
    let carry = ALPHABET.indexOf(ch);
    if (carry < 0) return null;
    for (let i = 0; i < bytes.length; i++) {
      carry += (bytes[i] as number) * 58;
      bytes[i] = carry & 0xff;
      carry >>= 8;
    }
    while (carry > 0) {
      bytes.push(carry & 0xff);
      carry >>= 8;
    }
  }
  // `bytes` is little-endian; reverse it, then prepend one zero byte per leading "1".
  let zeros = 0;
  while (zeros < s.length && s[zeros] === "1") zeros++;
  const reversed = bytes.reverse();
  const out = new Uint8Array(zeros + reversed.length);
  out.set(reversed, zeros);
  return out;
}

export function isSolanaAddress(s: string): boolean {
  if (s.length < 32 || s.length > 44) return false;
  const bytes = base58Decode(s);
  return bytes !== null && bytes.length === 32;
}

export function parseMint(s: string): string {
  if (!isSolanaAddress(s)) throw badRequest("Invalid address.");
  return s;
}

export function parseMinute(s: string, nowMs = Date.now()): number {
  if (!/^\d{1,9}$/.test(s)) throw badRequest("Invalid minute.");
  const minute = Number(s);
  if (minute < MIN_MINUTE || minute > Math.floor(nowMs / 60000) + 1) {
    throw badRequest("Minute out of range.");
  }
  return minute;
}

export const MAX_ADDRESSES = 30;

/** Validates, dedupes and sorts a comma separated address list. */
export function parseAddressList(raw: string | undefined): string[] {
  if (!raw) throw badRequest("Missing addresses.");
  const parts = raw.split(",");
  if (parts.length > MAX_ADDRESSES * 4) throw badRequest("Too many addresses.");
  const unique = [...new Set(parts)];
  if (unique.length > MAX_ADDRESSES) throw badRequest(`At most ${MAX_ADDRESSES} addresses.`);
  for (const a of unique) {
    if (!isSolanaAddress(a)) throw badRequest("Invalid address.");
  }
  return unique.sort();
}
