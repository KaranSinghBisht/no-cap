import { badRequest } from "../errors.js";

export type ReceiptKind = "group" | "picks";
export type ReceiptHorizon = "1h" | "1d" | "7d";
export type ReceiptVerdict = "no_cap" | "mid" | "cap" | "too_few";

const KINDS = new Set<ReceiptKind>(["group", "picks"]);
const HORIZONS = new Set<ReceiptHorizon>(["1h", "1d", "7d"]);
const VERDICTS = new Set<ReceiptVerdict>(["no_cap", "mid", "cap", "too_few"]);

export interface PrepareFields {
  kind: ReceiptKind;
  label: string;
  calls: number;
  inUsd: number;
  outUsd: number;
  horizon: ReceiptHorizon;
  verdict: ReceiptVerdict;
  hash?: string;
}

/** Trims, strips control characters and `|`, then enforces 1–48 characters. */
export function cleanLabel(raw: string): string {
  const stripped = raw.replace(/[\x00-\x1f\x7f|]/g, "");
  const label = stripped.trim();
  if (label.length < 1 || label.length > 48) throw badRequest("Invalid label.");
  return label;
}

function intField(name: string, value: unknown, min: number, max: number): number {
  if (typeof value !== "number" || !Number.isInteger(value)) throw badRequest(`Invalid ${name}.`);
  if (value < min || value > max) throw badRequest(`Invalid ${name}.`);
  return value;
}

export function parsePrepareBody(body: unknown): PrepareFields {
  if (body === null || typeof body !== "object") throw badRequest("Invalid body.");
  const o = body as Record<string, unknown>;
  const kind = o.kind;
  const horizon = o.horizon;
  const verdict = o.verdict;
  if (typeof kind !== "string" || !KINDS.has(kind as ReceiptKind)) throw badRequest("Invalid kind.");
  if (typeof horizon !== "string" || !HORIZONS.has(horizon as ReceiptHorizon)) throw badRequest("Invalid horizon.");
  if (typeof verdict !== "string" || !VERDICTS.has(verdict as ReceiptVerdict)) throw badRequest("Invalid verdict.");
  if (typeof o.label !== "string") throw badRequest("Invalid label.");
  const calls = intField("calls", o.calls, 1, 5000);
  const inUsd = intField("inUsd", o.inUsd, 0, 10_000_000);
  const outUsd = intField("outUsd", o.outUsd, 0, 10_000_000);
  let hash: string | undefined;
  if (o.hash !== undefined) {
    if (typeof o.hash !== "string" || !/^[0-9a-f]{64}$/i.test(o.hash)) throw badRequest("Invalid hash.");
    hash = o.hash.toLowerCase();
  }
  return {
    kind: kind as ReceiptKind,
    label: cleanLabel(o.label),
    calls,
    inUsd,
    outUsd,
    horizon: horizon as ReceiptHorizon,
    verdict: verdict as ReceiptVerdict,
    hash,
  };
}

const VERDICT_CAPS: Record<ReceiptVerdict, string> = {
  no_cap: "NO_CAP",
  mid: "MID",
  cap: "CAP",
  too_few: "TOO_FEW",
};

export function buildReceiptMemo(fields: PrepareFields): string {
  const hashPart = fields.hash ? fields.hash.slice(0, 16) : "-";
  return `NO CAP v1 | ${fields.label} | ${fields.calls} calls | $${fields.inUsd} -> $${fields.outUsd} (${fields.horizon}) | ${VERDICT_CAPS[fields.verdict]} | ${hashPart}`;
}