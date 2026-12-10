# No Cap server

TypeScript + Hono. Holds the CoinGecko key so the app never sees it. Runs locally with Node and deploys to Vercel Functions (Node runtime): `src/index.ts` default-exports the Hono app, which Vercel detects with no config.

## Endpoints
`GET /health`, `GET /v1/resolve?a=<addr>,…` (max 30), `GET /v1/candles/{mint}/{minute}`, `GET /v1/sample/live`, `GET /v1/sample/wallet`, `GET /v1/telegram`, `POST /v1/auth/start`, `POST /v1/auth/verify`, `GET /v1/wallet/trades`, `GET /v1/wallet/seeker`, `POST /v1/receipts/prepare`, `POST /v1/receipts/submit`, `GET /v1/receipts/status/:signature`. See `docs/SPEC.md` section 10. Errors are always `{ "error": { "code", "message" } }`.

### Public pages and assetlinks
- `GET /` — landing page, plain HTML in the app's look. No scripts or tracking.
- `GET /privacy` — what the server sees and keeps (no database, price cache ≤ 24 h, no personal logs; Telegram messages stay on the phone).
- `GET /terms` — grades are our calculations, not financial advice; prices may be wrong; use at your own risk.
- `GET /.well-known/assetlinks.json` — Android App Links statement wallets use to verify the app: `[{"relation":["delegate_permission/common.handle_all_urls"],"target":{"namespace":"android_app","package_name":"<ANDROID_PACKAGE>","sha256_cert_fingerprints":[…]}}]`. Returns 404 `not_configured` when `ANDROID_CERT_SHA256` has no valid fingerprint. `Cache-Control: public, max-age=3600`.

The HTML pages set `Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; img-src 'self' data:`, `X-Content-Type-Options: nosniff` and `Referrer-Policy: no-referrer`.

### Sign-In With Solana
- `POST /v1/auth/start` with `{ "address": "<base58>" }` returns `{ domain, statement, uri, version, chainId, nonce, issuedAt, expirationTime, message }`. The `message` is the full SIWS text to sign. The nonce is stateless, valid for 5 minutes and for that address only.
- `POST /v1/auth/verify` with `{ "address", "signedMessage" (base64 of the exact signed bytes), "signature" (base64, 64 bytes) }` verifies the ed25519 signature and returns `{ "token", "expiresAt" }`. The token is `v1.<payload>.<hmac>`, valid 24 hours. Failures are 401 `bad_signature` | `expired` | `bad_message`.
- Pass the token as `Authorization: Bearer <token>` on protected routes.

### Wallet trades
`GET /v1/wallet/trades?from=<unix s>&to=<unix s>` (session required, for the signed-in address). The window is at most 90 days and split into 30-day upstream calls, cursor-paginated, capped at 20 pages (`truncated: true` when the cap is hit). Trades between two quote coins (SOL/USDC/USDT) or two non-quote coins are skipped and counted in `skipped`. Response, oldest first: `{ address, from, to, truncated, skipped, trades: [{ tx, at, side, mint, tokenAmount, usd }] }`. Cache-Control is `private, no-store`.

### Wallet Seeker status
`GET /v1/wallet/seeker` (session required) reports `{ address, seekerGenesis, skr, asOf }` for the signed-in wallet on **mainnet**. Seeker Genesis Token ownership uses [`@solana-mobile/skr-genesis-token`](https://docs.solanamobile.com/solana-mobile-stack/seeker-genesis-token). `skr` is the wallet’s SKR balance in whole tokens (mint `SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3`). Results are cached in memory for 10 minutes per address. RPC failures answer `502 upstream`.

### On-chain receipts
Memo transactions on devnet (default) or mainnet. The app wallet signs; the server builds the transaction, pays fees, and submits.

- `POST /v1/receipts/prepare` (session, `FEE_PAYER_KEY` set) — body: `{ kind: "group"|"picks", label, calls, inUsd, outUsd, horizon: "1h"|"1d"|"7d", verdict: "no_cap"|"mid"|"cap"|"too_few", hash? }`. Returns `{ transaction (base64), memo, cluster, ticket, expiresAt, warning? }`. Limits: 5 receipts per wallet per day and `RECEIPT_DAILY_CAP` total (best effort, in memory). Over limit: `429 receipt_limit`. Unconfigured fee payer: `503 not_configured`. Insufficient fee-payer balance: `503 receipts_paused`.
- `POST /v1/receipts/submit` (session) — `{ transaction (base64, wallet-signed), ticket }`. Server adds the fee payer signature and sends with preflight. Returns `{ signature, cluster, explorerUrl }`. Any validation failure: `400 bad_receipt`. RPC send failure: `502 upstream`.
- `GET /v1/receipts/status/:signature` — `{ status: "confirmed"|"pending"|"failed" }` via `getSignatureStatuses`.

### Sample live
`GET /v1/sample/live` runs the Early Birds (sample) rule over real CoinGecko history and returns the calls made in the last 60 minutes, newest first:
`{ group: { id: -9001, title: "Early Birds (sample)", rule }, calls: [{ mint, symbol, name, pool, calledAt, volumeUsd }], asOf, partial? }`.
Candidates are the pump.fun / PumpSwap pools CoinGecko lists (`/onchain/pools/megafilter (pump.fun and PumpSwap pools under 2 hours old with at least $20k volume, newest first)`, pages 1 and 2) whose base token ends in `pump` and was created in the last 75 minutes. A call is the end of the first minute whose running `volumeUsd` since launch reaches $50,000, if that minute ends within the token's first hour. The whole answer is cached in memory for 10 minutes (`Cache-Control: public, s-maxage=600, max-age=300`) so many phones polling cost CoinGecko at most one refresh per 10 minutes. At most 35 CoinGecko calls per refresh; if the budget or a 429 stops a refresh early, the partial answer is returned with `partial: true`.

### Sample wallet
`GET /v1/sample/wallet` (no session) returns one real wallet's trades, picked by a stated rule, in the same shape as `GET /v1/wallet/trades`, plus `sample: true`, `rule` and `pickedAt`. The rule: take CoinGecko's 10 trending Solana pools (`/onchain/networks/solana/trending_pools`); in each pool's newest page of trades over $50 from the last 24 hours (`/onchain/networks/solana/pools/{pool}/trades`), find wallets that bought once and didn't sell; keep the 20 that did so in the most pools (ties by larger buy, then address); the sample is the one of those 20 that bought the most different coins in its latest 300 trades from the 14 days before yesterday. The window ends a day ago so every buy has a day-later price. Why trending pools: a page of their trades holds 100 or more wallets, while the most traded new pools hold a dozen bots (checked Dec 10, 2026). Cached 6 hours in memory; a failed refresh serves the last answer for up to 24 hours. 404 `not_found` when no wallet qualifies.

`{ sample: true, rule, pickedAt, address, from, to, truncated, skipped, trades: [{ tx, at, side, mint, tokenAmount, usd }] }`.

`rule` is one sentence stating the pick. Pool trades are followed with `meta.next_cursor` (query `cursor`), at most 10 pages; a cursor still remaining after that is `502 upstream`, so a partial list cannot choose the wallet. The pick and its trades are cached in memory for 6 hours (`Cache-Control: public, s-maxage=21600, max-age=300`), with one refresh in flight at a time. If a refresh fails and a previous answer is under 24 hours old, that answer is served. No pool or no buyer is `404 not_found`. With nothing cached, CoinGecko failures are `502 upstream` or `503 rate_limited`.

## Environment
| Variable | Use |
|---|---|
| `COINGECKO_API_KEY` | CoinGecko Pro key. Server only, never logged or returned |
| `TELEGRAM_API_ID`, `TELEGRAM_API_HASH` | served by `/v1/telegram`; 503 `not_configured` when unset |
| `SESSION_SECRET` | HMAC key for the SIWS nonce and session tokens; 503 `not_configured` when unset |
| `SIWS_DOMAIN`, `SIWS_URI` | domain and URI in the SIWS prompt (defaults `nocap.app`, `https://nocap.app`) |
| `ANDROID_CERT_SHA256` | comma-separated SHA256 cert fingerprints for `/ .well-known/assetlinks.json`, each 32 colon-separated hex bytes; 404 `not_configured` when unset or all invalid |
| `ANDROID_PACKAGE` | package name in the assetlinks file (default `com.no_cap`) |
| `SOLANA_RPC_URL` | mainnet RPC for `/v1/wallet/seeker` (default `https://api.mainnet-beta.solana.com`) |
| `RECEIPT_CLUSTER` | `devnet` (default) or `mainnet` for memo receipts |
| `RECEIPT_RPC_URL` | optional RPC for receipts (cluster public default) |
| `FEE_PAYER_KEY` | fee payer secret (base58 or JSON 64-byte array); `503 not_configured` when unset |
| `RECEIPT_DAILY_CAP` | max prepares per day, all wallets (default `300`) |

Copy `.env.example` to `.env` for a local file. `npm run dev` loads `../../.env` by default (override with `ENV_FILE=/path/to/file`). `.env` files are gitignored.

## Run
```
npm install
npm run dev        # http://localhost:8787, restarts on change
npm run typecheck
npm test
```

## Smoke test (live, uses the real key, local server only)
```
npm run dev                # terminal 1
npm run smoke              # terminal 2: BONK resolve + candles from 10 days ago
curl "localhost:8787/v1/resolve?a=DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
```
Do not paste responses from a debugging session that echo request headers. The server never returns upstream text.

## Notes
- In-memory cache and per-IP limit (120 requests per minute) are per instance, best effort. The CDN `Cache-Control` headers do the real work on Vercel.
- Cache lifetimes never exceed 24 hours.
