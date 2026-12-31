#!/usr/bin/env bash
# Source stays public. Publish the signed APK and its checksum only to
# the private release repo watched by the Android installer. Gates:
# unit tests always; with LAUNCHER_SERIAL set, the perf gate too
# (scripts/perf.sh against perf-baseline.json).
#   scripts/release.sh
set -euo pipefail
cd "$(dirname "$0")/.."
[ -z "$(git status --porcelain)" ] || { echo "commit first" >&2; exit 1; }
# The word core is built from the ccez-keys checkout (app/build.gradle.kts):
# a release ships only committed core code, and says which commit. The
# build reads core/, the data it compiles in (include_str! of data/), and
# the workspace's Cargo.toml (release profile) and Cargo.lock.
KEYS="${CCEZ_KEYS_DIR:-../ccez-keys}"
CORE_PATHS=(android/app/src/main/cpp/privacy android/app/src/main/kotlin/uk/ccez/whisper/ModelsTranslation.kt core data Cargo.toml Cargo.lock android/app/src/main/assets/inspect
  android/app/src/main/kotlin/uk/ccez/keys/{Hangul,learn/Inspect,learn/HanBook,learn/DictionaryPacks}.kt)
DIRTY="$(git -C "$KEYS" status --porcelain -- "${CORE_PATHS[@]}")"
[ -z "$DIRTY" ] || { printf '%s has uncommitted changes the core builds from: commit them there, or point CCEZ_KEYS_DIR at a clean checkout\n%s\n' "$KEYS" "$DIRTY" >&2; exit 1; }
CORE="$(git -C "$KEYS" rev-parse --short HEAD)"
./gradlew --console=plain -q :app:testDebugUnitTest
if [ -n "${LAUNCHER_SERIAL:-}" ]; then
  scripts/perf.sh
else
  echo "no LAUNCHER_SERIAL: the perf gate is skipped" >&2
fi
NO_INSTALL=1 scripts/build.sh
CODE="$(git rev-list --count HEAD)"
TAG="v0.1.$CODE"
APK="app/build/outputs/apk/release/app-release.apk"
OUT="$(mktemp -d)"
cp "$APK" "$OUT/ccez-launcher-$TAG.apk"
(cd "$OUT" && shasum -a 256 "ccez-launcher-$TAG.apk" > "ccez-launcher-$TAG.apk.sha256")
REPO=chris-straka/ccez-launcher-android
[ "$(gh repo view "$REPO" --json isPrivate --jq .isPrivate)" = true ] || { echo "expected a private release repository" >&2; exit 1; }
if gh release view "$TAG" -R "$REPO" >/dev/null 2>&1; then echo "$TAG is released: commit something new first" >&2; exit 1; fi
# A tag left by a run that stopped before its release is used again.
git rev-parse -q --verify "refs/tags/$TAG" >/dev/null || git tag "$TAG"
git push -q origin "$TAG"
gh release create "$TAG" -R "$REPO" "$OUT/ccez-launcher-$TAG.apk" "$OUT/ccez-launcher-$TAG.apk.sha256" \
  --title "ccez-launcher $TAG" --notes "$(git log -1 --format=%s) (ccez-keys core $CORE)" --latest
echo "released $TAG"
