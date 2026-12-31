#!/usr/bin/env bash
# Unit tests plus signed release APK. Single source for both CI workflows.
set -euo pipefail
: "${VERSION:?run 'mise run version' first}"
: "${ANDROID_HOME:?set ANDROID_HOME first}"
: "${JAVA_HOME:?set JAVA_HOME first}"
out="${RUNNER_TEMP:-/tmp}"
cd android
bash gradlew --no-daemon --console=plain -Dorg.gradle.java.home="$JAVA_HOME" \
  -PappVersion="$VERSION" :app:testDebugUnitTest :app:assembleRelease
apk="$out/scanwatch-offline-$VERSION.apk"
cp app/build/outputs/apk/release/app-release.apk "$apk"
"$ANDROID_HOME/build-tools/$ANDROID_BUILD_TOOLS_VERSION/apksigner" verify --print-certs "$apk" | grep -E 'Signer #1 certificate (DN|SHA-256)'
(cd "$out" && sha256sum "$(basename "$apk")" > "$(basename "$apk").sha256")
echo "APK=$apk" >> "${GITHUB_ENV:-/dev/stdout}"
