import { Hono } from "hono";
import { AppError, errorBody } from "./lib/errors.js";
import { logError } from "./lib/log.js";
import { rateLimit } from "./lib/ratelimit.js";
import { assetlinksRoute } from "./routes/assetlinks.js";
import { authRoute } from "./routes/auth.js";
import { candlesRoute } from "./routes/candles.js";
import { pagesRoute } from "./routes/pages.js";
import { pricesRoute } from "./routes/prices.js";
import { resolveRoute } from "./routes/resolve.js";
import { sampleRoute } from "./routes/sample.js";
import { telegramRoute } from "./routes/telegram.js";
import { receiptsRoute } from "./routes/receipts.js";
import { seekerRoute } from "./routes/seeker.js";
import { tradesRoute } from "./routes/trades.js";

export function createApp(limitPerMinute = 120) {
  const app = new Hono();
  app.use("*", rateLimit(limitPerMinute));
  app.get("/health", (c) => c.json({ ok: true }));
  app.route("/", pagesRoute);
  app.route("/.well-known/assetlinks.json", assetlinksRoute);
  app.route("/v1/resolve", resolveRoute);
  app.route("/v1/prices", pricesRoute);
  app.route("/v1/sample", sampleRoute);
  app.route("/v1/candles", candlesRoute);
  app.route("/v1/telegram", telegramRoute);
  app.route("/v1/auth", authRoute);
  app.route("/v1/wallet", tradesRoute);
  app.route("/v1/wallet", seekerRoute);
  app.route("/v1/receipts", receiptsRoute);

  app.notFound((c) => c.json(errorBody("not_found", "Not found."), 404));
  app.onError((err, c) => {
    if (err instanceof AppError) {
      return c.json(errorBody(err.code, err.message), err.status);
    }
    logError("unhandled", err.name);
    return c.json(errorBody("internal", "Something went wrong."), 500);
  });
  return app;
}

/** The deployed app. Vercel's Hono setup picks src/app.ts as the entry before src/index.ts, so the default export lives here. */
export default createApp();
