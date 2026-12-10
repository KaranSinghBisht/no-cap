import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createApp } from "../src/app.js";
import { clearCandlesCache } from "../src/routes/candles.js";
import { BONK, FAKE_KEY, json, mockFetch } from "./helpers.js";

const ohlcv = (rows: number[][]) => json({ data: { attributes: { ohlcv_list: rows } } });
const row = (t: number) => [t, 1, 2, 0.5, 1.5, 100];
const nowMin = () => Math.floor(Date.now() / 60000);

beforeEach(() => {
  vi.stubEnv("COINGECKO_API_KEY", FAKE_KEY);
  clearCandlesCache();
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("candles validation", () => {
  it("rejects bad mint and minute before any upstream call", async () => {
    const calls = mockFetch(() => json({}));
    const app = createApp();
    const m = nowMin() - 10;
    for (const path of [
      `/v1/candles/nope/${m}`, `/v1/candles/${BONK}/abc`, `/v1/candles/${BONK}/1.5`,
      `/v1/candles/${BONK}/1000`, `/v1/candles/${BONK}/${nowMin() + 5}`,
    ]) {
      const res = await app.request(path);
      expect(res.status, path).toBe(400);
      expect((await res.json()).error.code).toBe("bad_request");
    }
    expect(calls).toHaveLength(0);
  });
});

describe("candles", () => {
  it("filters, sorts and shapes the answer; calls fixed upstream templates", async () => {
    const m = nowMin() - 14400;
    const lo = (m + 1) * 60;
    const hi = (m + 126) * 60;
    const calls = mockFetch((url) => {
      if (url.pathname.endsWith("/hour")) return ohlcv([row(m * 60 + 7200), row(m * 60 - 3600), row(m * 60 - 7200)]);
      if (url.searchParams.get("limit") === "1") return ohlcv([row(1796785140)]);
      return ohlcv([row(hi), row(lo + 60), row(lo), row(lo - 60), row(hi - 60)]);
    });
    const res = await createApp().request(`/v1/candles/${BONK}/${m}`);
    const body = await res.json();
    expect(Object.keys(body).sort()).toEqual(["asOf", "hour", "lastTradeAt", "mint", "minute", "postMinute"]);
    expect(body.mint).toBe(BONK);
    expect(body.postMinute).toBe(m);
    expect(body.minute.map((c: number[]) => c[0])).toEqual([lo, lo + 60, hi - 60]);
    expect(body.hour.map((c: number[]) => c[0])).toEqual([m * 60 - 3600, m * 60 + 7200]);
    expect(body.minute[0]).toEqual([lo, 1, 2, 0.5, 1.5, 100]);
    expect(body.lastTradeAt).toBe(1796785140);

    const params = calls.map((u) => `${u.pathname.split("/").slice(-1).join("")}?${u.searchParams}`);
    expect(params).toContain(`minute?aggregate=1&before_timestamp=${hi}&limit=126&currency=usd`);
    expect(params).toContain(`hour?aggregate=1&before_timestamp=${m * 60 + 7 * 86400 + 7200}&limit=172&currency=usd`);
    expect(params).toContain("minute?aggregate=1&limit=1&currency=usd");
    expect(calls.every((u) => u.hostname === "pro-api.coingecko.com")).toBe(true);
  });

  it("uses long cache headers once final and short ones while recent", async () => {
    mockFetch(() => ohlcv([]));
    const app = createApp();
    const old = await app.request(`/v1/candles/${BONK}/${nowMin() - 10 * 1440}`);
    expect(old.headers.get("cache-control")).toBe("public, s-maxage=86400, max-age=3600");
    const recent = await app.request(`/v1/candles/${BONK}/${nowMin() - 30}`);
    expect(recent.headers.get("cache-control")).toBe("public, s-maxage=300, max-age=60");
    expect((await recent.json()).lastTradeAt).toBeNull();
  });

  it("serves repeats from the in-memory cache", async () => {
    const calls = mockFetch(() => ohlcv([]));
    const app = createApp();
    const path = `/v1/candles/${BONK}/${nowMin() - 100}`;
    await app.request(path);
    await app.request(path);
    expect(calls).toHaveLength(3);
  });
});
