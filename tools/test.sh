#!/usr/bin/env bash
# Unit tests: the CI gate `test`, and how to run them locally.
#
# Compiles the camera-free classes (the UNITS below) against a plain JDK -- no SDK, no NDK, no android.jar --
# then everything under test/, and runs it with the JUnit console launcher. The launcher is one jar, fetched
# from Maven Central into out/test/ on first use and checked against the SHA-256 pinned below.
#
#   tools/test.sh              run everything
#   tools/test.sh Recipes      only test classes whose name contains "Recipes"
#
# RECIPELAB_TEST_ARW=/path/to/A6000.ARW also runs the transfer tests against a real file (skipped otherwise).
#
# Toolchain: JAVA_HOME pointing at a JDK 17 (as for build.sh), or javac on PATH.
# JUNIT_JAR=<path> uses an already downloaded launcher instead (offline).
set -euo pipefail
cd "$(dirname "$0")/.."

JUNIT_VERSION=1.14.4
JUNIT_SHA256=7c6968cbcaf4301c729f202b23b7d736c5d88be625fc7d27ad5d746146a8bc28
JUNIT_PATH="org/junit/platform/junit-platform-console-standalone/$JUNIT_VERSION/junit-platform-console-standalone-$JUNIT_VERSION.jar"
# Maven Central first, then Google's mirror of it: Central answers CI runners with 429 when busy. The SHA-256
# below is checked whichever one serves the jar.
JUNIT_URLS=(
  "https://repo1.maven.org/maven2/$JUNIT_PATH"
  "https://maven-central.storage-download.googleapis.com/maven2/$JUNIT_PATH"
)
JUNIT_JAR="${JUNIT_JAR:-out/test/junit-platform-console-standalone-$JUNIT_VERSION.jar}"

if [ -n "${JAVA_HOME:-}" ]; then JAVA="$JAVA_HOME/bin"; else JAVA="$(dirname "$(command -v javac 2>/dev/null || echo /nonexistent/javac)")"; fi
[ -x "$JAVA/javac" ] || { echo "test.sh: no javac -- set JAVA_HOME to a JDK 17" >&2; exit 1; }

# The classes under test, by name on purpose. They are compiled without android.jar, so anything in them that
# reaches for android.* fails right here. New camera-free logic goes into one of these (or a new file listed here)
# with a test next to it; MainActivity and the views stay out because they cannot run off the camera.
UNITS=(
  src/com/voxivoid/recipelab/Recipes.java
  src/com/voxivoid/recipelab/Params.java
  src/com/voxivoid/recipelab/Favorites.java
  src/com/voxivoid/recipelab/CustomRecipes.java
  src/com/voxivoid/recipelab/CardLog.java
  src/com/voxivoid/recipelab/CardGuard.java
  src/com/voxivoid/recipelab/ExifDates.java
  src/com/voxivoid/recipelab/Dcf.java
  src/com/voxivoid/recipelab/TextFit.java
  src/com/voxivoid/recipelab/RecipeFormat.java
  src/com/voxivoid/recipelab/RecipeFormats.java
  src/com/voxivoid/recipelab/RecipeFormatV1.java
  src/com/voxivoid/recipelab/RecipeFormatV2.java
  src/com/voxivoid/recipelab/RecipeFormatV3.java
  src/com/voxivoid/recipelab/ProfileLog.java
  src/com/voxivoid/recipelab/RecipeFormatV4.java
  src/com/voxivoid/recipelab/RecipeShare.java
  src/com/voxivoid/recipelab/RecipeShareV3.java
  src/com/voxivoid/recipelab/QrScan.java
  src/com/voxivoid/recipelab/ImageCanvas.java
  src/com/voxivoid/recipelab/RecipeCardLayout.java
  # Recipe QR codes: drawn with Nayuki's generator (MIT), read with ZXing's QR reader (Apache-2.0), both vendored
  src/io/nayuki/qrcodegen/BitBuffer.java
  src/io/nayuki/qrcodegen/DataTooLongException.java
  src/io/nayuki/qrcodegen/QrCode.java
  src/io/nayuki/qrcodegen/QrSegment.java
  $(find src/com/google/zxing -name '*.java')
  src/com/voxivoid/recipelab/Library.java
  src/com/voxivoid/recipelab/NameEntry.java
  src/com/voxivoid/recipelab/DevTools.java
  src/com/voxivoid/recipelab/IspProfiles.java
  src/com/voxivoid/recipelab/LutModel.java
  src/com/voxivoid/recipelab/LutMix.java
  src/com/voxivoid/recipelab/LutGrade.java
  src/com/voxivoid/recipelab/LutLook.java
  src/com/voxivoid/recipelab/LutOn.java
  src/com/voxivoid/recipelab/EditPage.java
  src/com/voxivoid/recipelab/LutTest.java
  src/com/voxivoid/recipelab/LutChart.java
  src/com/voxivoid/recipelab/SelfTest.java
  src/com/voxivoid/recipelab/IspBodies.java
  src/com/voxivoid/recipelab/Keys.java
  src/com/voxivoid/recipelab/KeyProbe.java
  src/com/voxivoid/recipelab/Lang.java
  src/com/voxivoid/recipelab/TextEn.java
  src/com/voxivoid/recipelab/TextZhHans.java
  src/com/voxivoid/recipelab/TextZhHant.java
  src/com/voxivoid/recipelab/TextJa.java
  src/com/voxivoid/recipelab/TextKo.java
  src/com/voxivoid/recipelab/TextVi.java
  src/com/voxivoid/recipelab/TextDe.java
  src/com/voxivoid/recipelab/TextEs.java
  src/com/voxivoid/recipelab/TextFr.java
  src/com/voxivoid/recipelab/TextId.java
  src/com/voxivoid/recipelab/TextIt.java
  src/com/voxivoid/recipelab/TextMs.java
  src/com/voxivoid/recipelab/TextNl.java
  src/com/voxivoid/recipelab/TextPl.java
  src/com/voxivoid/recipelab/TextPtPt.java
  src/com/voxivoid/recipelab/TextTh.java
  src/com/voxivoid/recipelab/TextTr.java
  # Transfer to phone: the HTTP server and the page's state -- everything in transfer/ but Hotspot, HotspotP2p and
  # TransferMode, which are the Android half
  src/com/voxivoid/recipelab/transfer/ApiProbe.java
  src/com/voxivoid/recipelab/transfer/ArwPreview.java
  src/com/voxivoid/recipelab/transfer/ByteRange.java
  src/com/voxivoid/recipelab/transfer/FileIndex.java
  src/com/voxivoid/recipelab/transfer/HttpException.java
  src/com/voxivoid/recipelab/transfer/HotspotConfig.java
  src/com/voxivoid/recipelab/transfer/HttpRequest.java
  src/com/voxivoid/recipelab/transfer/Json.java
  src/com/voxivoid/recipelab/transfer/LinkServer.java
  src/com/voxivoid/recipelab/transfer/Logger.java
  src/com/voxivoid/recipelab/transfer/Protocol.java
  src/com/voxivoid/recipelab/transfer/Stats.java
  src/com/voxivoid/recipelab/transfer/StorageRoot.java
  src/com/voxivoid/recipelab/transfer/TransferState.java
  src/com/voxivoid/recipelab/transfer/Utf8.java
)

mkdir -p out/test
if [ ! -e "$JUNIT_JAR" ]; then
  echo "fetching junit-platform-console-standalone $JUNIT_VERSION"
  for url in "${JUNIT_URLS[@]}"; do
    if curl -sSfL --retry 5 --retry-delay 5 --retry-all-errors -o "$JUNIT_JAR.part" "$url"; then
      mv -f "$JUNIT_JAR.part" "$JUNIT_JAR"
      break
    fi
    echo "test.sh: could not fetch $url" >&2
  done
  rm -f "$JUNIT_JAR.part"
  [ -e "$JUNIT_JAR" ] || { echo "test.sh: no mirror served the JUnit launcher; set JUNIT_JAR to a local copy" >&2; exit 1; }
fi
if ! printf '%s  %s\n' "$JUNIT_SHA256" "$JUNIT_JAR" | sha256sum -c --quiet -; then
  rm -f "$JUNIT_JAR"
  echo "test.sh: $JUNIT_JAR does not match the pinned SHA-256; removed it" >&2
  exit 1
fi

# the camera's font, for the text-fit tests (ScreenFitTest); without it they skip and say so
tools/fetch-test-fonts.sh || echo "test.sh: could not fetch the camera's font; the text-fit tests will skip" >&2

rm -rf out/test/classes out/test/test-classes out/test/reports
mkdir -p out/test/classes out/test/test-classes

echo "[1/3] javac units (same flags as build.sh, no android.jar)"
"$JAVA/javac" -encoding UTF-8 --release 8 -Xlint:-options -d out/test/classes "${UNITS[@]}"

echo "[2/3] javac tests"
find test -name '*.java' | sort > out/test/sources.txt
"$JAVA/javac" -encoding UTF-8 --release 8 -Xlint:-options -cp "out/test/classes:$JUNIT_JAR" -d out/test/test-classes "@out/test/sources.txt"

echo "[3/3] junit"
# bash 3.2 (macOS) treats an empty "${FILTER[@]}" as unbound under set -u; the + form expands to nothing instead.
FILTER=()
[ -n "${1:-}" ] && FILTER=(--include-classname ".*$1.*")
"$JAVA/java" -jar "$JUNIT_JAR" execute \
  --class-path "out/test/classes:out/test/test-classes" --scan-class-path \
  --reports-dir out/test/reports --details=tree --disable-banner --fail-if-no-tests ${FILTER[@]+"${FILTER[@]}"}
