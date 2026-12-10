const PER_WALLET_DAILY = 5;

interface DayCounts {
  dayKey: string;
  perWallet: Map<string, number>;
  total: number;
}

let counts: DayCounts = freshCounts();

function utcDayKey(nowMs: number): string {
  return new Date(nowMs).toISOString().slice(0, 10);
}

function freshCounts(nowMs = Date.now()): DayCounts {
  return { dayKey: utcDayKey(nowMs), perWallet: new Map(), total: 0 };
}

function roll(nowMs: number): void {
  const key = utcDayKey(nowMs);
  if (counts.dayKey !== key) counts = freshCounts(nowMs);
}

export function resetReceiptLimits(): void {
  counts = freshCounts();
}

/** Returns false when over the daily cap. */
export function takeReceiptSlot(wallet: string, totalCap: number, nowMs = Date.now()): boolean {
  roll(nowMs);
  const used = counts.perWallet.get(wallet) ?? 0;
  if (used >= PER_WALLET_DAILY || counts.total >= totalCap) return false;
  counts.perWallet.set(wallet, used + 1);
  counts.total += 1;
  return true;
}