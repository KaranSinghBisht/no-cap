# No Cap

Grades the coin calls in your Telegram groups with CoinGecko prices, and shows what following them cost you. A native Android app for the Solana Seeker.

Status: in development. Made from the official `kotlin-compose-minimal` template (`npx solana-mobile@latest create`).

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
