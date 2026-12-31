#!/usr/bin/env bash
# Decodes the base64 release keystore from $KEYSTORE_B64 and exports SCANWATCH_KEYSTORE.
set -euo pipefail
: "${KEYSTORE_B64:?secret KEYSTORE_B64 missing}"
out="${RUNNER_TEMP:-/tmp}/release.jks"
umask 077
echo "$KEYSTORE_B64" | base64 -d > "$out"
echo "SCANWATCH_KEYSTORE=$out" >> "${GITHUB_ENV:-/dev/stdout}"
