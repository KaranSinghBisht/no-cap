import { Hono } from "hono";
import { AppError, errorBody } from "./lib/errors";
import { logError } from "./lib/log";
import { rateLimit } from "./lib/ratelimit";
import { assetlinksRoute } from "./routes/assetlinks";
import { authRoute } from "./routes/auth";
import { candlesRoute } from "./routes/candles";
import { pagesRoute } from "./routes/pages";
import { resolveRoute } from "./routes/resolve";
import { sampleRoute } from "./routes/sample";
import { telegramRoute } from "./routes/telegram";
import { tradesRoute } from "./routes/trades";

export function createApp(limitPerMinute = 120) {
  const app = new Hono();
  app.use("*", rateLimit(limitPerMinute));
  app.get("/health", (c) => c.json({ ok: true }));
  app.route("/", pagesRoute);
  app.route("/.well-known/assetlinks.json", assetlinksRoute);
  app.route("/v1/resolve", resolveRoute);
  app.route("/v1/sample", sampleRoute);
  app.route("/v1/candles", candlesRoute);
  app.route("/v1/telegram", telegramRoute);
  app.route("/v1/auth", authRoute);
  app.route("/v1/wallet", tradesRoute);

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
