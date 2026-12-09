#!/bin/sh
# Scans git-tracked files and any APKs named on the command line for secrets that must
# never leave the server: CoinGecko keys, PEM private keys, Solana keypair JSON and .env files.
#
#   scripts/scan-secrets.sh [apk ...]
#
# When COINGECKO_API_KEY is set, its exact value is also treated as a secret, so CI can pass
# the real key and prove it is absent from the repo and the APK. The value is never printed.
#
# Prints only "<file>: <rule matched>" lines, never the matched text.
# Exits 0 when clean, 1 when it finds something. Uses POSIX tools plus git, unzip, grep -a
# and python3.

set -u

found=0
tmp=$(mktemp -d "${TMPDIR:-/tmp}/nocap-scan.XXXXXX") || exit 1
trap 'rm -rf "$tmp"' EXIT

report() {
    printf '%s: %s\n' "$1" "$2"
    found=1
}

# "x-cg-pro-api-key" followed by a value: either a quoted string, or a bare token that
# contains a digit (secret-looking). The server's own `"x-cg-pro-api-key": key` — a plain
# variable name — is deliberately not a match.
XCG_RE="[\"']?x-cg-pro-api-key[\"']?[[:space:]]*[:=][[:space:]]*([\"'][^\"']+[\"']|[A-Za-z0-9_-]*[0-9][A-Za-z0-9_-]*)"

# Solana keypair JSON: a file whose whole content is an array of exactly 64 numbers, each 0-255.
solana_keypair() {
    python3 - "$1" <<'PY'
import json
import sys

try:
    with open(sys.argv[1], "rb") as fh:
        head = fh.read(1)
        if head != b"[":
            sys.exit(1)
        text = (head + fh.read()).decode("utf-8", "replace").strip()
except OSError:
    sys.exit(1)
try:
    value = json.loads(text)
except ValueError:
    sys.exit(1)
if isinstance(value, list) and len(value) == 64 and all(
    isinstance(n, int) and 0 <= n <= 255 for n in value
):
    sys.exit(0)
sys.exit(1)
PY
}

# Runs every content rule against one file, reporting with <label> on the first match.
scan_content() {
    label=$1
    path=$2
    [ -f "$path" ] || return

    if grep -a -E -q 'CG-[A-Za-z0-9]{20,}' "$path"; then
        report "$label" "CoinGecko key (CG-...)"
        return
    fi
    # The server sets this header from an env var ("x-cg-pro-api-key": key); the pattern
    # above requires a quoted value or a digit-bearing token so that reference is not flagged.
    if grep -a -E -q -i "$XCG_RE" "$path"; then
        report "$label" "x-cg-pro-api-key header value"
        return
    fi
    if grep -a -E -q -- '-----BEGIN [A-Z ]*PRIVATE KEY-----' "$path"; then
        report "$label" "PEM private key"
        return
    fi
    if solana_keypair "$path"; then
        report "$label" "Solana keypair JSON"
        return
    fi
    if [ -n "${COINGECKO_API_KEY:-}" ]; then
        if grep -a -F -q -- "$COINGECKO_API_KEY" "$path"; then
            report "$label" "COINGECKO_API_KEY value"
            return
        fi
    fi
}

# A tracked file whose basename is .env or .env.* (other than .env.example) is a leak.
is_tracked_env() {
    base=${1##*/}
    [ "$base" = ".env.example" ] && return 1
    case "$base" in
        .env | .env.*) return 0 ;;
        *) return 1 ;;
    esac
}

scan_tracked() {
    f=$1
    if is_tracked_env "$f"; then
        report "$f" "tracked env file"
        return
    fi
    scan_content "$f" "$f"
}

# --- git-tracked files ---
git ls-files > "$tmp/files" 2>/dev/null || {
    printf '%s\n' "git ls-files failed" >&2
    exit 1
}
while IFS= read -r f; do
    scan_tracked "$f"
done < "$tmp/files"

# --- each APK named on the command line ---
n=0
for apk in "$@"; do
    n=$((n + 1))
    [ -f "$apk" ] || {
        printf 'not found: %s\n' "$apk" >&2
        found=1
        continue
    }
    dir="$tmp/apk$n"
    mkdir -p "$dir" || { found=1; continue; }
    if ! unzip -q -o "$apk" -d "$dir"; then
        printf 'unzip failed: %s\n' "$apk" >&2
        found=1
        continue
    fi
    find "$dir" -type f > "$tmp/apkfiles"
    while IFS= read -r inner; do
        scan_content "$apk:${inner#"$dir"/}" "$inner"
    done < "$tmp/apkfiles"
done

exit "$found"
