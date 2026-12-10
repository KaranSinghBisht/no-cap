# Solana dApp Store listing kit

Everything the Publisher Portal (https://publish.solanamobile.com) asks for, ready to paste. Requirements checked against the official docs on Dec 10, 2026:
https://docs.solanamobile.com/dapp-store/submit-new-app and https://docs.solanamobile.com/dapp-store/listing-page-guidelines

## Text
| Field | Limit | Value |
|---|---|---|
| App name | 25 characters | `No Cap` |
| Short description | 50 characters | `Grade Telegram coin calls with real prices` |
| Package name | must match the APK | `com.no_cap` |
| Website | public | `https://no-cap-server.vercel.app` |
| Privacy policy | public HTTPS page | `https://no-cap-server.vercel.app/privacy` |
| Terms of service | public HTTPS page | `https://no-cap-server.vercel.app/terms` |
| Support and contact email | required | the publisher's own, entered in the portal |

### Long description
Every call channel says its calls print. No Cap checks.

Pick the Telegram groups you follow, or type any public channel's @name. No Cap reads the posts on your phone, finds every coin they called, and prices each call with CoinGecko data: $10 in one minute after the post, sold an hour, a day and a week later. You get one line per group, such as "$10 on each of 138 calls, sold a day later: $1,380 in, $1,267 back", a verdict (NO CAP, MID or CAP), and the bragging check: how many calls doubled at some point against how many were still up a day later.

- Alerts: when a group posts a new call, the notification carries that group's record.
- You, graded: sign in with your wallet and your own buys are graded by the same rule, next to what following the groups cost you.
- Stamp it on Solana: put a graded result on chain as a memo signed by your wallet. We pay the network fee.
- Share it: a receipt card with a foil seal that moves when you tilt the phone.
- Seeker Genesis Token holders are recognised.

Private by design: Telegram is read on your phone with Telegram's own library. Messages never leave it. Our server only ever sees a coin address and a minute. No AI reads anything.

Prices and market data are provided by CoinGecko. Verdicts are No Cap's own, computed by a published rule. Nothing here is financial advice.

### What's new (first release)
First release: grade Telegram call groups and public channels with CoinGecko prices, alerts with each group's record, your own wallet graded, results stamped on Solana, and a share card.

## Pictures
| Asset | Requirement | File |
|---|---|---|
| App icon | 512 x 512 px, a background colour, no transparency | `store/icon-512.png` |
| Banner | 1200 x 600 px | `store/banner-1200x600.png` |
| Screenshots | 4 to 8, all the same size, portrait 9:16, 1080 px wide or more, JPG/PNG/WebP up to 3 MB each | `store/screenshots/1.png` to `5.png` (1080 x 1920, under 400 KB each) |
| Preview video (optional, counts as a screenshot) | 1920 x 1080 `.mp4`, up to 30 MB | the demo film, cut to fit |

Every screenshot is the real app. Sample groups are labelled as samples in the app itself.

## The APK
- Signed with the release key (a key used only for this app and only for the dApp Store), `arm64-v8a`, not debuggable. Built by `.github/workflows/release.yml` and attached to each GitHub release.
- Check it: `apksigner verify --print-certs no-cap-<version>.apk`.
- Each update needs a higher `versionCode`.

## What only the publisher can do
1. Sign up at the Publisher Portal and pass identity verification (KYC).
2. Connect a publisher wallet that is used only for publishing, with a little SOL. Keep it: every later release needs it.
3. Fill in the details above (saving mints the app's NFT), upload the signed APK, paste "What's new", submit.
4. Review usually takes 3 to 4 working days.

## Policy points we meet (https://legal.solanamobile.com/publisher-policy-web)
- A privacy policy that says what is collected: a wallet address for sign-in, coin addresses and times for pricing. No Telegram content, no phone number, no contacts.
- There are no accounts. DISCONNECT in the Wallet tab ends the wallet session and removes the saved sign-in from the phone. Disconnecting Telegram logs out and deletes the local Telegram session files.
- No webviews, no ads, no content from other users shown in the app.
- No claim of affiliation with Telegram, CoinGecko or any channel. Verdicts are labelled as ours.
