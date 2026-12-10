import { Hono } from "hono";
import { AppError } from "../lib/errors.js";

const HEX_BYTE = /^[0-9a-fA-F]{2}$/;

/**
 * Parses ANDROID_CERT_SHA256: one or more comma-separated SHA256 fingerprints,
 * each 32 colon-separated hex bytes. Invalid entries are dropped; duplicates
 * are removed and case is normalized to uppercase.
 */
export function parseFingerprints(raw: string | undefined): string[] {
  if (!raw) return [];
  const seen = new Set<string>();
  for (const part of raw.split(",")) {
    const bytes = part.split(":").map((b) => b.trim());
    if (bytes.length !== 32 || bytes.some((b) => !HEX_BYTE.test(b))) continue;
    seen.add(bytes.map((b) => b.toUpperCase()).join(":"));
  }
  return [...seen];
}

export const assetlinksRoute = new Hono();

assetlinksRoute.get("/", (c) => {
  const packageName = process.env.ANDROID_PACKAGE || "com.no_cap";
  const fingerprints = parseFingerprints(process.env.ANDROID_CERT_SHA256);
  if (fingerprints.length === 0) {
    throw new AppError(404, "not_configured", "Android app identity is not configured.");
  }
  c.header("Cache-Control", "public, max-age=3600");
  return c.json([
    {
      relation: ["delegate_permission/common.handle_all_urls"],
      target: {
        namespace: "android_app",
        package_name: packageName,
        sha256_cert_fingerprints: fingerprints,
      },
    },
  ]);
});
