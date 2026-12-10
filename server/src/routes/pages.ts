import { Hono } from "hono";
import type { Context } from "hono";

const CSP = "default-src 'none'; style-src 'unsafe-inline'; img-src 'self' data:";

function htmlHeaders(c: Context): void {
  c.header("Content-Security-Policy", CSP);
  c.header("X-Content-Type-Options", "nosniff");
  c.header("Referrer-Policy", "no-referrer");
}

// Titles and bodies are static strings written by us; no escaping is needed.
function page(title: string, body: string): string {
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${title}</title>
<style>
  body { margin: 0; background: #F5EBD0; color: #1F2A44; font-family: Georgia, "Times New Roman", serif; line-height: 1.6; }
  main { max-width: 42rem; margin: 0 auto; padding: 3rem 1.5rem 4rem; }
  h1 { margin: 0 0 1rem; font-size: 1.9rem; line-height: 1.25; }
  h1 .pen { color: #D7263D; }
  p { margin: 0.75rem 0; }
  a { color: #D7263D; }
  ul { padding-left: 1.25rem; }
  li { margin: 0.4rem 0; }
  .muted { color: rgba(31, 42, 68, 0.72); }
  footer { margin-top: 3rem; padding-top: 1rem; border-top: 1px solid #1F2A44; }
</style>
</head>
<body>
<main>
${body}
</main>
</body>
</html>`;
}

export const pagesRoute = new Hono();

pagesRoute.get("/", (c) => {
  htmlHeaders(c);
  return c.html(
    page(
      "No Cap: report cards for crypto call groups.",
      `<h1>No Cap<span class="pen">:</span> report cards for crypto call groups.</h1>
<p>No Cap grades the coin calls that crypto call groups post, so you can see which groups actually call it right.</p>
<ul>
  <li>Grades every call against CoinGecko price history.</li>
  <li>Sample groups follow a stated rule and are labelled Sample.</li>
  <li>Grades your own buys the same way.</li>
</ul>
<p>Messages never leave your phone; the server only sees a coin address and a minute.</p>
<p><a href="/privacy">Privacy</a> &middot; <a href="/terms">Terms</a></p>
<footer class="muted">Data provided by <a href="https://www.coingecko.com">CoinGecko</a>.</footer>`,
    ),
  );
});

pagesRoute.get("/privacy", (c) => {
  htmlHeaders(c);
  return c.html(
    page(
      "Privacy — No Cap",
      `<h1>Privacy</h1>
<p>No Cap is built so that almost nothing about you leaves your phone.</p>
<ul>
  <li>The server receives a coin address, a minute, and after you sign in, your wallet address.</li>
  <li>It keeps no database and logs nothing personal.</li>
  <li>It caches public price data for at most 24 hours.</li>
  <li>Your phone keeps grades and the sign-in session locally.</li>
  <li>Telegram messages are read on your phone, never sent to the server or to any AI.</li>
</ul>
<p>Questions? Write to <a href="mailto:privacy@REPLACE-ME">privacy@REPLACE-ME</a>.</p>`,
    ),
  );
});

pagesRoute.get("/terms", (c) => {
  htmlHeaders(c);
  return c.html(
    page(
      "Terms — No Cap",
      `<h1>Terms</h1>
<ul>
  <li>Grades are our calculations, not financial advice.</li>
  <li>Prices come from CoinGecko and may be wrong.</li>
  <li>Use the app at your own risk.</li>
  <li>Sample groups are labelled.</li>
</ul>`,
    ),
  );
});
