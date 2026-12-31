#!/usr/bin/env bash
# Installs the pinned Android SDK command-line tools into $ANDROID_HOME.
# Single source for .gitea/workflows/android.yaml and .github/workflows/android.yaml.
set -euo pipefail
: "${ANDROID_HOME:?set ANDROID_HOME first}"
mkdir -p "$ANDROID_HOME/cmdline-tools"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
curl -fsSLo "$tmp/clt.zip" "$ANDROID_CMDLINE_TOOLS_URL"
echo "$ANDROID_CMDLINE_TOOLS_SHA256  $tmp/clt.zip" | sha256sum -c -
unzip -q "$tmp/clt.zip" -d "$tmp/clt"
mv "$tmp/clt/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
sdkmanager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
yes | "$sdkmanager" --licenses >/dev/null || true
"$sdkmanager" --install platform-tools "platforms;$ANDROID_PLATFORM" "build-tools;$ANDROID_BUILD_TOOLS_VERSION" >/dev/null
echo "sdk.dir=$ANDROID_HOME" > android/local.properties
