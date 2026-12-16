#!/usr/bin/env bash
set -euo pipefail
dir=$1
package=$2
expected=${3:-}
tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)
test -x "$tools/aapt"
test -x "$tools/apksigner"
shopt -s nullglob
apks=("$dir"/OrviTube_*.apk)
test "${#apks[@]}" -gt 0
for apk in "${apks[@]}"; do
  "$tools/aapt" dump badging "$apk" > "$RUNNER_TEMP/orvitube-badging.txt"
  grep -F "package: name='$package'" "$RUNNER_TEMP/orvitube-badging.txt"
  grep -F "application-label:'OrviTube Pro'" "$RUNNER_TEMP/orvitube-badging.txt"
  "$tools/apksigner" verify --verbose --print-certs "$apk" > "$RUNNER_TEMP/orvitube-sig.txt"
  cat "$RUNNER_TEMP/orvitube-sig.txt"
  if [[ -n "$expected" ]]; then
    # Support legacy and scheme-specific apksigner certificate output.
    if ! awk -v expected="$expected" '
      BEGIN { expected = tolower(expected); found = 0; mismatch = 0 }
      /^(Signer #[0-9]+|V[0-9.]+ Signer( #[0-9]+)?):? certificate SHA-256 digest: / {
        digest = $NF
        if (tolower(digest) == expected) found = 1
        else mismatch = 1
      }
      END { exit !(found && !mismatch) }
    ' "$RUNNER_TEMP/orvitube-sig.txt"; then
      echo "APK signing certificate missing or does not match pinned certificate: $apk" >&2
      exit 1
    fi
  fi
  ls -lh "$apk"
done
