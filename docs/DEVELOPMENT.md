# No Cap: building and releasing

Setup, emulator, TDLib, CI and release signing. The project itself is described in the [README](../README.md).

## Build on macOS (Apple Silicon)
Checked Wed Dec 9, 2026.

| Need | How |
|---|---|
| JDK 21 (the Gradle daemon asks for it) | `brew install openjdk@21` |
| Android SDK | `brew install --cask android-commandlinetools`, then `sdkmanager --install "platform-tools" "emulator" "platforms;android-37.0" "build-tools;37.0.0" "system-images;android-35;google_apis;arm64-v8a"` |

```sh
export JAVA_HOME=$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
echo "sdk.dir=$ANDROID_HOME" > local.properties      # gitignored
./gradlew :app:assembleDebug                         # app/build/outputs/apk/debug/app-debug.apk
```

## Emulator and the Fake Wallet
```sh
echo no | avdmanager create avd -n nocap_api35 -k "system-images;android-35;google_apis;arm64-v8a" -d pixel_7
$ANDROID_HOME/emulator/emulator -avd nocap_api35 -no-boot-anim -no-snapshot-save &
gh release download v2.2.1 -R solana-mobile/mobile-wallet-adapter -p fakewallet-v1-release.apk
adb install -r fakewallet-v1-release.apk          # sha256 ba0b09ef…a088af, matches GitHub's digest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Connect → Fake Wallet "Authorize" → Sign message → "Authorize" gives a signature (checked Dec 9). The wallet shows "Verification failed" for the app's identity until our domain serves `/.well-known/assetlinks.json`.

## TDLib (Telegram's library)
Built from Telegram's source with Telegram's own scripts, for arm64-v8a only: `scripts/build-tdlib.sh` (TDLib 1.8.72, commit `13dc0eb1222c`, NDK 28.2.13676358, about 10 minutes on an M-series Mac). It copies `libtdjni.so` into `telegram/src/main/jniLibs/arm64-v8a/` and `Client.java` and `TdApi.java` into `telegram/src/main/java/org/drinkless/tdlib/`. Extra tools: `brew install php`, and `ndk;28.2.13676358`, `cmake;3.22.1`, `platforms;android-34` from `sdkmanager`.

Debug builds use Telegram's **test servers** only. Put a test app ID and hash in `local.properties` (gitignored) as `tdlib.testApiId` and `tdlib.testApiHash`; TDLib's public example values work for this. In the debug app, "Start Telegram test" shows the TDLib version, whether the test server answered, and the login step (checked Dec 9: "TDLib 1.8.72 · test server reached · waiting for a phone number"). Use throwaway test numbers (`99966XYYYY`) only, never a real account.

## CI and releases

Two GitHub Actions workflows run in this repo, both pinned to major action versions and limited to the least permissions (`contents: read`).

- `.github/workflows/check.yml` (on push and pull request): on `ubuntu-latest` with Temurin 21, runs `./gradlew :core:test :tools:test :app:testDebugUnitTest :app:assembleDebug`, then `scripts/scan-secrets.sh app/build/outputs/apk/debug/app-debug.apk` (with `COINGECKO_API_KEY` in its env so CI proves the real key is absent). A second job typechecks and tests the server (`npm ci`, `npm run typecheck`, `npm test`) on Node 22.
- `.github/workflows/release.yml` (on tags `v*`): builds `:app:assembleRelease` with `-Pnocap.apiBase=${{ vars.NOCAP_API_BASE }}`, signs it, scans the release APK, and publishes a GitHub release with the APK attached as `no-cap-<tag>.apk`.

### Secret scan

`scripts/scan-secrets.sh [apk ...]` exits 1 if it finds, in any git-tracked file or any file inside each APK: a CoinGecko key (`CG-…`), an `x-cg-pro-api-key` header value, a PEM private key, a Solana keypair JSON (an array of 64 numbers 0–255), a tracked `.env`/`.env.*` file (other than `.env.example`), or — when `COINGECKO_API_KEY` is set — that key's exact value. It prints only `<file>: <rule>`, never the matched text.

```sh
scripts/scan-secrets.sh app/build/outputs/apk/debug/app-debug.apk
```

### Release signing

Release signing comes from the environment, never from a file in the repo. `app/build.gradle.kts` applies the `release` signing config only when all four variables are set, so local `./gradlew :app:assembleRelease` still works unsigned:

- `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`

The release workflow decodes the `ANDROID_KEYSTORE_BASE64` secret to a temp file and passes the other three from secrets.

| Name | Kind | What it holds |
|---|---|---|
| `COINGECKO_API_KEY` | secret | the CoinGecko key, passed to the scan to prove it never appears |
| `ANDROID_KEYSTORE_BASE64` | secret | base64 of the release keystore |
| `ANDROID_KEYSTORE_PASSWORD` | secret | keystore password |
| `ANDROID_KEY_ALIAS` | secret | key alias |
| `ANDROID_KEY_PASSWORD` | secret | key password |
| `NOCAP_API_BASE` | variable | release `API_BASE` (e.g. `https://…`) |

## Cutting a release
1. Refresh the first-run snapshot, so a fresh install opens on current grades: `./gradlew :tools:makeSnapshot` (it grades the sample groups through the deployed server and rewrites `app/src/main/assets/sample-snapshot.json`; never edit that file by hand).
2. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
3. Run everything: `./gradlew :core:test :tools:test :app:testDebugUnitTest`, `(cd server && npx tsc --noEmit && npx vitest run)`, `NOCAP_SIGN_RELEASE_WITH_DEBUG=1 ./gradlew :app:assembleRelease`, `scripts/scan-secrets.sh app/build/outputs/apk/release/app-release.apk`.
4. Commit, then `git tag -a vX.Y.Z -m "No Cap X.Y.Z" && git push origin vX.Y.Z`. The release workflow builds, signs, scans and attaches `no-cap-vX.Y.Z.apk`.
5. Fresh-install check on a clean emulator with the Fake Wallet, using the APK from the release: the first screen is filled within a few seconds; Wallet → Connect with Seeker shows "Verification successful"; sign in; SEE A SAMPLE WALLET grades; a group's STAMP IT ON SOLANA confirms.
   - `apksigner verify --print-certs` must show the release certificate that `/.well-known/assetlinks.json` lists, or the wallet says "Verification failed".

## Live checks against the deployed server
- `cd server && npx tsx scripts/receipt-smoke.ts` signs in with a throwaway key, prepares a receipt, signs it and submits it (devnet). It needs no secrets.
- Receipts need the fee payer to hold SOL on the receipt cluster. When it runs dry the app says "Receipts are paused right now".

## Telegram reads: one thing to know
TDLib answers "the newest messages" from memory, and a channel the user hasn't joined sends it no updates. A client that has been running for a while would keep returning the same newest messages. `telegram/.../tdlib/ChannelCatchUp.kt` handles this before each read; its comment explains how. Don't remove it because a read "works without it": it works without it only in the first minutes after a start.

