# No Cap

![No Cap: every call channel says its calls print. No Cap checks.](store/banner-1200x600.png)

**Every call channel says its calls print. No Cap checks.**

No Cap is a native Android app for the Solana Seeker. It reads the Telegram call groups you follow, on your phone, finds every coin they called, and grades each call with CoinGecko prices. One line per group:

> **$10 on each of 138 calls, sold a day later: $1,380 in, $1,267 back. CAP.**
> 50 of 138 calls doubled at some point. 46 were still up a day later.

That gap is the whole product. A channel can truthfully post "another 2x" all day and still lose its followers money.

**Watch:** the [demo video](https://youtu.be/PqY8_vC_-rw) (2:29).

**Install:** the signed APK is on the [latest release](../../releases/latest). You also need a wallet: a Seeker has one, and on an emulator the [Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases/tag/v2.2.1) (`fakewallet-v1-release.apk`) works.

<p>
  <img src="store/screenshots/1.png" width="24%" alt="Groups, graded: $10 on every call and what came back">
  <img src="store/screenshots/2.png" width="24%" alt="One call: a chart and three prices">
  <img src="store/screenshots/4.png" width="24%" alt="The share card: a receipt stamped on Solana, with a foil seal">
  <img src="store/screenshots/5.png" width="24%" alt="A wallet's own buys graded by the same rule">
</p>

Every picture is the real app (the release build, Dec 10, 2026). The frames and captions around them are drawn; the screens are not.

## What it does
- **Grades groups.** Pick up to five of your Telegram groups, or type any public channel's @name (nothing is joined). Each gets a record, a verdict and the bragging check.
- **Shows every call.** A chart with the post marked, the entry one minute later, and what $10 became after an hour, a day and a week.
- **Alerts with the record.** When one of your groups calls a new coin, the notification carries that group's record, so you read "their calls, sold a day later: $10 → $6.20" before you buy.
- **Grades you.** Sign in with your wallet and your own buys are graded by the same rule, next to what following the groups cost you.
- **Stamps it on Solana.** A graded result becomes a memo your wallet signs. Our server pays the network fee, so a wallet with no SOL can do it.
- **Makes it shareable.** A receipt card with a foil seal that moves when you tilt the phone, shared as a picture.

## Try it in two minutes
1. Install the APK and open it. Three **sample groups** are already graded (see "Sample groups" below for what they are).
2. Tap a group, then a call, to see the chart and the three prices.
3. Open **Wallet**, tap **Connect with Seeker** and approve the one sign-in prompt. It proves the wallet is yours and moves no funds.
   The Fake Wallet has never bought anything, so tap **Grade my picks**, then **SEE A SAMPLE WALLET**: a real wallet picked by a stated rule, graded exactly like yours would be.
4. Back on a group's page, tap **STAMP IT ON SOLANA** and approve. The stamp shows the signature and a VIEW button that opens it in an explorer.
5. Tap **SHARE THE RECEIPT** and tilt the phone.
6. With your own Telegram account: **GRADE YOUR OWN GROUPS**, log in, then pick groups or check a public channel by @name.

## Why it only makes sense on a phone
- The calls arrive on your phone, in Telegram. The grade belongs next to them, as a notification, at the moment you decide.
- Telegram is read **on the device** with Telegram's own library (TDLib) and your own login. That is what keeps your messages private: they never go to a server.
- The wallet is on the phone. Sign-in and the stamp are each one tap in the wallet app.
- The share card uses the motion sensor.

## How CoinGecko API is used
CoinGecko's on-chain data is the grader. Every number in the app comes from it. The key stays on our server (`server/`); the app never sees it.

| Endpoint | What it gives the app |
|---|---|
| `/onchain/networks/solana/tokens/multi/{addresses}` | Turns the addresses found in posts into coins: symbol, name, logo, liquidity, age |
| `/onchain/networks/solana/pools/multi/{addresses}` | The same for links that point at a pool instead of a coin |
| `/onchain/networks/solana/tokens/{mint}/ohlcv/minute` and `/hour` | The price one minute after a call, and an hour, a day and a week later; the peak; the last trade |
| `/onchain/networks/solana/wallets/{wallet}/trades` | The signed-in wallet's buys, for You graded and What it cost you |
| `/onchain/pools/megafilter` | New pools by age and volume: the live sample feed, the sample groups, and the random coins a group has to beat |
| `/onchain/networks/solana/trending_pools` and `/onchain/networks/solana/pools/{pool}/trades` | The sample wallet: a real wallet picked by a stated rule from the trending pools' recent buyers |

The app credits CoinGecko wherever its data is shown. Verdicts (NO CAP, MID, CAP) are No Cap's own and are labelled so. Cached CoinGecko data is kept for at most 24 hours.

## How Solana Mobile is used
- Scaffolded with `npx solana-mobile@latest create` from the official `kotlin-compose-minimal` template. Kotlin and Jetpack Compose, no web view.
- **Seeker Connect 0.2.0** (Mobile Wallet Adapter) for every wallet action:
  - **Sign-In With Solana** in one prompt (`signIn`). The wallet checks the app against our domain's `/.well-known/assetlinks.json` and shows "Verification successful". The server then checks the signature, the domain and a one-time nonce.
  - **Signing a transaction** (`signTransactions`) for the on-chain stamp. The transaction is one Memo instruction with the wallet as its signer. Our fee payer pays, and the server refuses to sign anything it didn't build itself.
- **Seeker Genesis Token and SKR.** After sign-in the server checks the wallet for a Seeker Genesis Token with Solana Mobile's `@solana-mobile/skr-genesis-token` package and reads its SKR balance. Holders get a badge in the Wallet tab and a sticker on the share card.
- A listing kit for the Solana dApp Store is in [`store/listing.md`](store/listing.md).

## How a call is graded
The rules are fixed and the same for everyone. No model reads anything.

- **A call** is the first time a group posts a coin's address in 30 days. A post with more than three coins is a list, not a call. At most 150 calls per group.
- **Entry:** the first price in the minute after the post. You couldn't have bought earlier.
- **Value:** $10 at entry, sold at the price an hour, a day and a week later.
- **Random coins:** the same grader run on 75 random tokens in each age band (under an hour old, under a day, under a week, older). That is the bar for MID.
- **Dead coins:** if trading stopped more than six hours before the sale time, the sale is priced against the pool's remaining liquidity, so a dead chart isn't counted at its last lucky price.
- **Verdict**, on the day-later result:
  - **TOO FEW:** under 10 graded calls.
  - **NO CAP:** you got back at least what you put in.
  - **MID:** you lost money, but the typical call beat random coins of the same age by a dollar or more.
  - **CAP:** everything else.
- A feed that posts thousands of times a day has nothing a day old inside the posts we read, so it is judged an hour after each call, and the card says so.
- **Bragging check:** how many calls doubled at some point within a week, against how many were still up at the sale time.

The grader is plain Kotlin in [`core/`](core/), with its tests. An independent script recomputed 99 of 99 stored grades from raw candles and matched.

## Sample groups
The app ships with three groups labelled **(sample)** so it has something to show before you log in to Telegram. They are not real groups, people or messages. Each one's posts were written by a stated rule over real CoinGecko price history, and the rule is on the group's page. For example, Early Birds "calls" a new pump.fun token the minute its volume passes $10,000 in its first hour. The prices and the grades are real. Their first-screen grades are bundled with the app and refresh from the server.

## Privacy and security
- **Telegram messages never leave your phone.** To price a call the server receives a coin address and a minute, nothing else. No message text, sender or phone number is sent, and none is stored on the phone either. A group's name leaves the phone only when you stamp or share its result yourself.
- Telegram is used read-only. The app never joins, posts, reacts or marks anything as read.
- **No API key in the app.** The CoinGecko key and the fee payer key live only in the server's environment. Nothing secret is compiled into the APK: Telegram's app ID, which TDLib needs on the device, is fetched when you connect. CI scans the repo and every APK ([`scripts/scan-secrets.sh`](scripts/scan-secrets.sh)).
- A stamp is public and permanent, and the app says so before you sign: the group's name, the numbers and your wallet address.
- No AI in the app, and none reads Telegram data.

## Honest limits
- Coins CoinGecko no longer lists can't be graded. They are counted, not hidden.
- A read covers the newest 3,000 posts or 90 days, whichever comes first.
- Alerts come from a check every 15 minutes, not the instant a post lands. Each check reads at most 200 new posts per group and alerts its three newest calls. The line under the alerts switch says what the last check did.
- Stamps go to Solana **devnet** for now, and the app labels them so. The server switches to mainnet with one setting (`RECEIPT_CLUSTER`).
- The APK is arm64 only, which is what a Seeker is.
- A grade is arithmetic on past prices. It isn't advice, and a good record doesn't promise the next call.

## Build it yourself
```sh
export JAVA_HOME=$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :core:test :tools:test :app:testDebugUnitTest :app:assembleDebug

cd server && cp .env.example .env    # fill in your own keys
npm install && npm test && ENV_FILE=.env npm start
```
The full setup (emulator, Fake Wallet, building TDLib, CI, release signing) is in [`docs/DEVELOPMENT.md`](docs/DEVELOPMENT.md). The server's routes and environment variables are in [`server/README.md`](server/README.md) and [`server/.env.example`](server/.env.example).

| Part | What it is |
|---|---|
| `app/` | The Android app: Compose UI, wallet, alerts, local cache |
| `core/` | Extracting coins from posts, building calls, grading, verdicts, matching trades. Plain Kotlin |
| `telegram/` | TDLib behind one small interface |
| `server/` | TypeScript on Vercel: the CoinGecko proxy, sign-in, receipts, Seeker checks |
| `tools/` | Makes the sample groups, the random baseline and the first-run snapshot |

## Credits
Price and market data provided by [CoinGecko](https://www.coingecko.com). Built for the Solana Seeker with Solana Mobile's Seeker Connect. Telegram access through [TDLib](https://github.com/tdlib/td) (Boost Software License). Fonts: Archivo and Chivo Mono (SIL Open Font License). Licences are in [`licenses/`](licenses/).

Built from scratch for the Long Tail hackathon (CoinGecko × Superteam, Seeker Mobile Apps track). The first commit, the official template, is from Dec 9, 2026.

No Cap is not affiliated with Telegram, CoinGecko, Solana Mobile or any channel it grades.
