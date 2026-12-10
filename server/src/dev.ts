import { serve } from "@hono/node-server";
import { createApp } from "./app.js";

try {
  process.loadEnvFile(process.env.ENV_FILE ?? "../../.env");
} catch {
  process.stderr.write("[error] env file not loaded; relying on process environment\n");
}

const port = Number(process.env.PORT ?? 8787);
serve({ fetch: createApp().fetch, port }, () => {
  process.stdout.write(`No Cap server on http://localhost:${port}\n`);
});
