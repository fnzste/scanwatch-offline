#!/usr/bin/env bash
# Next release version from the Conventional Commits since the last v* tag (same rules as versigo):
#   major: "type!:" or "BREAKING CHANGE" in the message
#   minor: feat, build, perf, refactor
#   patch: fix, ci
#   none:  docs, chore, test, style, ... -> no release
# No tag yet -> first release 0.1.0.
# Prints "VERSION=x.y.z" and "RELEASE=true|false" (for $GITHUB_ENV).
set -euo pipefail
LAST="$(git describe --tags --abbrev=0 --match 'v[0-9]*' 2>/dev/null || true)"
if [ -z "$LAST" ]; then
  echo "VERSION=0.1.0"; echo "RELEASE=true"; exit 0
fi
bump=none
while IFS= read -r -d $'\x1e' msg; do
  subject="${msg%%$'\n'*}"
  if [[ "$subject" =~ ^[a-z]+(\([^\)]*\))?!: ]] || grep -qi 'breaking change' <<<"$msg"; then bump=major; break
  elif [[ "$subject" =~ ^(feat|build|perf|refactor)(\(|:) ]]; then bump=minor
  elif [[ "$subject" =~ ^(fix|ci)(\(|:) && "$bump" == none ]]; then bump=patch
  fi
done < <(git log --no-merges --format='%B%x1e' "$LAST..HEAD")
IFS=. read -r ma mi pa <<<"${LAST#v}"
case "$bump" in
  major) ma=$((ma + 1)); mi=0; pa=0 ;;
  minor) mi=$((mi + 1)); pa=0 ;;
  patch) pa=$((pa + 1)) ;;
  none)  echo "VERSION=${LAST#v}-dev+$(git rev-parse --short HEAD)"; echo "RELEASE=false"; exit 0 ;;
esac
echo "VERSION=$ma.$mi.$pa"; echo "RELEASE=true"
