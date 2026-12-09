export const MAX_TTL_SECONDS = 86400;

interface Entry<T> {
  value: T;
  expiresAt: number;
}

/** Small in-memory LRU with per-entry TTL. TTL is clamped to 24 hours. */
export class TtlCache<T> {
  private readonly map = new Map<string, Entry<T>>();

  constructor(private readonly maxEntries = 2000) {}

  get(key: string, now = Date.now()): T | undefined {
    const hit = this.map.get(key);
    if (!hit) return undefined;
    if (hit.expiresAt <= now) {
      this.map.delete(key);
      return undefined;
    }
    this.map.delete(key);
    this.map.set(key, hit);
    return hit.value;
  }

  set(key: string, value: T, ttlSeconds: number, now = Date.now()): void {
    const ttl = Math.min(ttlSeconds, MAX_TTL_SECONDS);
    this.map.delete(key);
    this.map.set(key, { value, expiresAt: now + ttl * 1000 });
    while (this.map.size > this.maxEntries) {
      const oldest = this.map.keys().next().value;
      if (oldest === undefined) break;
      this.map.delete(oldest);
    }
  }

  clear(): void {
    this.map.clear();
  }
}

export function cacheControl(sMaxAge: number, maxAge: number): string {
  return `public, s-maxage=${sMaxAge}, max-age=${maxAge}`;
}
