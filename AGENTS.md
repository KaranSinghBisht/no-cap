# No Cap: notes for coding agents

No Cap is a native Android app for the Solana Seeker. It grades the coin calls posted in Telegram groups with CoinGecko prices, alerts you when a group posts a new call (with that group's record), and grades your own wallet's buys the same way.

If `../docs/` exists, read `../AGENTS.md` first, then `../docs/DECISIONS.md`, `../docs/SPEC.md` and `../docs/PLAN.md`. They hold the full spec and the plan. This repo becomes public, so planning notes stay out of it.

## Rules that can't bend
- **No API key in the app or the repo.** The CoinGecko key lives only on our server (`server/`, from environment variables). CI scans the APK and the repo for secrets.
- **Telegram messages never leave the phone.** The server only ever receives a coin address and a minute. No message text, sender or phone number is stored on the phone either.
- **No AI touches Telegram data**, in the app or while developing. Test posts are written by hand. Never paste real Telegram messages into an AI tool.
- **Telegram is used read-only.** Never call `sendMessage`, `viewMessages`, `openChat`, `joinChat` or anything else that acts for the user.
- Debug builds use Telegram's test servers (`use_test_dc = true`). Use throwaway test accounts only, never a real account.
- **Connect and sign with the wallet must work on a fresh install.** Run the fresh-install check before every release.
- Sample mode is honest: its posts follow a stated rule over real CoinGecko history and are labelled "Sample" everywhere.
- CoinGecko is credited wherever its data is shown. Verdicts are labelled as ours.

## Layout (target)
- `app/`: Android UI (Jetpack Compose), Room, network, wallet (Seeker Connect), background sync.
- `core/`: plain Kotlin, no Android imports: extract coins from posts, build calls, grade, verdicts, match trades.
- `telegram/`: TDLib wrapper behind the `MessageSource` interface. `SampleSource` implements it too.
- `server/`: TypeScript, Hono, Vercel Functions. Holds every secret, caches CoinGecko responses for at most 24 hours.

## Style
Small files (200 to 400 lines, 800 at most), functions under 50 lines, errors handled explicitly, no debug logging in committed code. Organise by feature, not by type.

## Build
See `docs/DEVELOPMENT.md`. Keep its commands current when they change. `README.md` is for judges and users: every claim in it must be true in the code.
