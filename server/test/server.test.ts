import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createApp } from "../src/app.js";
import { TtlCache } from "../src/lib/cache.js";
import { clearCandlesCache } from "../src/routes/candles.js";
import { BONK, FAKE_KEY, json, mockFetch } from "./helpers.js";

beforeEach(() => {
  vi.stubEnv("COINGECKO_API_KEY", FAKE_KEY);
  clearCandlesCache();
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

const candlePath = () => `/v1/candles/${BONK}/${Math.floor(Date.now() / 60000) - 50}`;

describe("upstream handling", () => {
  it("retries 429 three times with backoff, then answers 503 rate_limited", async () => {
    vi.useFakeTimers();
    const calls = mockFetch(() => json({ error: `secret ${FAKE_KEY}` }, 429));
    const pending = createApp().request(candlePath());
    await vi.advanceTimersByTimeAsync(7100);
    const res = await pending;
    expect(res.status).toBe(503);
    expect((await res.json()).error.code).toBe("rate_limited");
    expect(calls.length).toBe(12); // 3 parallel calls x (1 try + 3 retries)
  });

  it("recovers when a retry succeeds", async () => {
    vi.useFakeTimers();
    let n = 0;
    mockFetch(() => (n++ < 3 ? json({}, 429) : json({ data: { attributes: { ohlcv_list: [] } } })));
    const pending = createApp().request(candlePath());
    await vi.advanceTimersByTimeAsync(1100);
    expect((await pending).status).toBe(200);
  });

  it("maps upstream errors to 502 without upstream text or the key", async () => {
    mockFetch(() => new Response(`boom ${FAKE_KEY}`, { status: 500 }));
    const res = await createApp().request(candlePath());
    const text = await res.text();
    expect(res.status).toBe(502);
    expect(JSON.parse(text).error.code).toBe("upstream");
    expect(text).not.toContain("boom");
    expect(text).not.toContain(FAKE_KEY);
  });

  it("maps network failures and bad JSON to 502", async () => {
    vi.stubGlobal("fetch", async () => {
      throw new Error(`down ${FAKE_KEY}`);
    });
    const res = await createApp().request(candlePath());
    expect(res.status).toBe(502);
    expect(await res.text()).not.toContain(FAKE_KEY);
    mockFetch(() => new Response("not json", { status: 200 }));
    expect((await createApp().request(candlePath())).status).toBe(502);
  });

  it("sends the key as a header only, never in the URL", async () => {
    const calls = mockFetch(() => json({ data: { attributes: { ohlcv_list: [] } } }));
    const res = await createApp().request(candlePath());
    expect(JSON.stringify(await res.json())).not.toContain(FAKE_KEY);
    expect(calls.every((u) => !u.href.includes(FAKE_KEY))).toBe(true);
  });
});

describe("misc routes", () => {
  it("health", async () => {
    const res = await createApp().request("/health");
    expect(await res.json()).toEqual({ ok: true });
  });

  it("telegram: 503 not_configured, then the values", async () => {
    vi.stubEnv("TELEGRAM_API_ID", "");
    vi.stubEnv("TELEGRAM_API_HASH", "");
    const res = await createApp().request("/v1/telegram");
    expect(res.status).toBe(503);
    expect((await res.json()).error.code).toBe("not_configured");
    vi.stubEnv("TELEGRAM_API_ID", "12345");
    vi.stubEnv("TELEGRAM_API_HASH", "abcdef");
    expect(await (await createApp().request("/v1/telegram")).json()).toEqual({ apiId: 12345, apiHash: "abcdef" });
  });

  it("unknown path gives the error shape", async () => {
    const res = await createApp().request("/nope");
    expect(res.status).toBe(404);
    expect(await res.json()).toEqual({ error: { code: "not_found", message: "Not found." } });
  });

  it("rate limits per IP", async () => {
    const app = createApp(3);
    const h = { "x-forwarded-for": "9.9.9.9" };
    for (let i = 0; i < 3; i++) expect((await app.request("/health", { headers: h })).status).toBe(200);
    const res = await app.request("/health", { headers: h });
    expect(res.status).toBe(429);
    expect((await res.json()).error.code).toBe("rate_limited");
    expect((await app.request("/health", { headers: { "x-forwarded-for": "8.8.8.8" } })).status).toBe(200);
  });
});

describe("TtlCache", () => {
  it("evicts least recently used, expires, and clamps TTL to 24 h", () => {
    const c = new TtlCache<number>(2);
    c.set("a", 1, 10, 0);
    c.set("b", 2, 10, 0);
    c.get("a", 1);
    c.set("c", 3, 10, 1);
    expect(c.get("b", 2)).toBeUndefined();
    expect(c.get("a", 2)).toBe(1);
    expect(c.get("a", 10_001)).toBeUndefined();
    c.set("long", 9, 10 * 86400, 0);
    expect(c.get("long", 86_399_000)).toBe(9);
    expect(c.get("long", 86_401_000)).toBeUndefined();
  });
});
