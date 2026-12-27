#!/usr/bin/env bash
# The camera's own font, for the text-fit tests (test/.../ScreenFitTest.java): Droid Sans, regular and bold, as Android
# 2.3 ships them -- the font the firmware draws English and the Latin languages in. Fetched once into out/test-fonts/
# (git-ignored, never committed or bundled: the app draws with the camera's copy) and checked against the SHA-256
# pinned below. tools/test.sh runs this; without the fonts the text-fit tests skip, and say so.
#
#   tools/fetch-test-fonts.sh
#
# Source: AOSP platform/frameworks/base, data/fonts/, at tag android-2.3.7_r1 (Gingerbread, the Android of the
# A6000-era bodies). Apache-2.0. googlesource serves a file base64-encoded (?format=TEXT).
set -euo pipefail
cd "$(dirname "$0")/.."

AOSP_COMMIT=3f2821425f1ab6eddb76a8725e3f2c3edb5d8b07   # android-2.3.7_r1
BASE="https://android.googlesource.com/platform/frameworks/base/+/$AOSP_COMMIT/data/fonts"
DIR="${RECIPELAB_TEST_FONTS:-out/test-fonts}"
FONTS=(
  "DroidSans.ttf f51b88945f4c1b236f44b8d55a2d304316869127e95248c435c23f1e4142a7db"
  "DroidSans-Bold.ttf 2f529a3e60c007979d95d29794c3660694217fb882429fb33919d2245fe969e9"
)

b64d() { base64 -d 2>/dev/null || base64 -D; }   # GNU / macOS

mkdir -p "$DIR"
for entry in "${FONTS[@]}"; do
  name="${entry%% *}" sha="${entry##* }" path="$DIR/${entry%% *}"
  if [ ! -e "$path" ]; then
    echo "fetching $name (AOSP $AOSP_COMMIT)"
    curl -sSfL --retry 3 --retry-delay 3 "$BASE/$name?format=TEXT" | b64d > "$path.part"
    mv -f "$path.part" "$path"
  fi
  if ! printf '%s  %s\n' "$sha" "$path" | sha256sum -c --quiet - 2>/dev/null \
      && ! printf '%s  %s\n' "$sha" "$path" | shasum -a 256 -c --quiet - 2>/dev/null; then
    rm -f "$path"
    echo "fetch-test-fonts.sh: $name does not match the pinned SHA-256; removed it" >&2
    exit 1
  fi
done
