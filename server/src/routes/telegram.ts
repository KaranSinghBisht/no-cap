import { Hono } from "hono";
import { AppError } from "../lib/errors.js";
import { cacheControl } from "../lib/cache.js";

export const telegramRoute = new Hono();

telegramRoute.get("/", (c) => {
  const apiId = Number(process.env.TELEGRAM_API_ID);
  const apiHash = process.env.TELEGRAM_API_HASH;
  if (!Number.isInteger(apiId) || apiId <= 0 || !apiHash) {
    throw new AppError(503, "not_configured", "Telegram credentials are not configured.");
  }
  c.header("Cache-Control", cacheControl(3600, 3600));
  return c.json({ apiId, apiHash });
});
