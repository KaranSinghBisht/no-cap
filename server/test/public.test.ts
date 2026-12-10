import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createApp } from "../src/app.js";

const FP_A =
  "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:00:11:22:33:44:55:66:77:88:99:AA:BB";
const FP_B =
  "11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00";

const CSP = "default-src 'none'; style-src 'unsafe-inline'; img-src 'self' data:";

beforeEach(() => {
  vi.stubEnv("ANDROID_CERT_SHA256", "");
  vi.stubEnv("ANDROID_PACKAGE", "");
});
afterEach(() => {
  vi.unstubAllEnvs();
});

describe(".well-known/assetlinks.json", () => {
  it("serves a valid single fingerprint with the default package name", async () => {
    vi.stubEnv("ANDROID_CERT_SHA256", FP_A);
    const res = await createApp().request("/.well-known/assetlinks.json");
    expect(res.status).toBe(200);
    expect(res.headers.get("content-type")).toBe("application/json");
    expect(res.headers.get("cache-control")).toBe("public, max-age=3600");
    expect(await res.json()).toEqual([
      {
        relation: ["delegate_permission/common.handle_all_urls"],
        target: {
          namespace: "android_app",
          package_name: "com.no_cap",
          sha256_cert_fingerprints: [FP_A],
        },
      },
    ]);
  });

  it("uses ANDROID_PACKAGE when set", async () => {
    vi.stubEnv("ANDROID_CERT_SHA256", FP_A);
    vi.stubEnv("ANDROID_PACKAGE", "com.example.no_cap");
    const res = await createApp().request("/.well-known/assetlinks.json");
    const body = await res.json();
    expect(body[0].target.package_name).toBe("com.example.no_cap");
  });

  it("serves multiple fingerprints and normalizes case", async () => {
    vi.stubEnv("ANDROID_CERT_SHA256", `${FP_A.toLowerCase()},${FP_B}`);
    const res = await createApp().request("/.well-known/assetlinks.json");
    const body = await res.json();
    expect(body[0].target.sha256_cert_fingerprints).toEqual([FP_A, FP_B]);
  });

  it("drops invalid and duplicate fingerprints", async () => {
    vi.stubEnv("ANDROID_CERT_SHA256", `not-a-fingerprint, ${FP_A}, AA:BB, ${FP_A.toLowerCase()}`);
    const res = await createApp().request("/.well-known/assetlinks.json");
    const body = await res.json();
    expect(body[0].target.sha256_cert_fingerprints).toEqual([FP_A]);
  });

  it("returns 404 when unset or no valid fingerprint", async () => {
    vi.stubEnv("ANDROID_CERT_SHA256", "");
    let res = await createApp().request("/.well-known/assetlinks.json");
    expect(res.status).toBe(404);
    expect((await res.json()).error.code).toBe("not_configured");

    vi.stubEnv("ANDROID_CERT_SHA256", "garbage, AA:BB");
    res = await createApp().request("/.well-known/assetlinks.json");
    expect(res.status).toBe(404);
    expect((await res.json()).error.code).toBe("not_configured");
  });
});

describe("public pages", () => {
  const cases = [
    { path: "/", key: "No Cap: report cards for crypto call groups." },
    { path: "/privacy", key: "privacy@REPLACE-ME" },
    { path: "/terms", key: "not financial advice" },
  ];

  for (const { path, key } of cases) {
    it(`${path} returns HTML with security headers and its key content`, async () => {
      const res = await createApp().request(path);
      expect(res.status).toBe(200);
      expect(res.headers.get("content-type")).toContain("text/html");
      expect(res.headers.get("content-security-policy")).toBe(CSP);
      expect(res.headers.get("x-content-type-options")).toBe("nosniff");
      expect(res.headers.get("referrer-policy")).toBe("no-referrer");
      const text = await res.text();
      expect(text).toContain(key);
      expect(text).not.toContain("<script");
      expect(text).not.toContain("onload=");
    });
  }

  it("landing page links to privacy, terms and CoinGecko", async () => {
    const text = await (await createApp().request("/")).text();
    expect(text).toContain('href="/privacy"');
    expect(text).toContain('href="/terms"');
    expect(text).toContain('href="https://www.coingecko.com"');
    expect(text).toContain("Messages never leave your phone; the server only sees a coin address and a minute.");
  });

  it("privacy page states no database, 24h cache, no personal logs", async () => {
    const text = await (await createApp().request("/privacy")).text();
    expect(text).toContain("keeps no database");
    expect(text).toContain("at most 24 hours");
    expect(text).toContain("logs nothing personal");
    expect(text).toContain("never sent to the server or to any AI");
  });

  it("terms page states sample groups are labelled", async () => {
    const text = await (await createApp().request("/terms")).text();
    expect(text).toContain("Sample groups are labelled");
    expect(text).toContain("at your own risk");
  });
});
