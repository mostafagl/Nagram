#!/usr/bin/env bash
# Runs hang_repro.py for one variant (see there) on a disposable rooted emulator.
#   hang_repro.sh <variant> repro          published 13.3.1 (1262) -> preview 1263: reports what 1263 does
#   hang_repro.sh <variant> gate <apk-dir> <path>
#                                          path direct: published release -> this build; path via-1263: published ->
#                                          1263 -> this build. This build must reach the chat list on both starts
#                                          (exit 1 otherwise). One path per emulator: a second clean install of the
#                                          old version on the same emulator lost its seeded account at setup.
set -euo pipefail
VARIANT="$1"
MODE="$2"
REPO=${GITHUB_REPOSITORY:-mostafagl/Nagram}
HERE=$(cd "$(dirname "$0")" && pwd)
# Pillow only shrinks the diagnostic music screenshots in the log; without it they are logged as PNG.
python3 -m pip install --quiet pillow >/dev/null 2>&1 || true
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 || { echo "Disposable emulator required"; exit 1; }

fetch() {
  mkdir -p "apks/$1"
  curl -fsSL --retry 3 -o "apks/$1/Parvagram-arm64-v8a.apk" "$2"
  test -s "apks/$1/Parvagram-arm64-v8a.apk"
}
# The stable users have (13.3.1, 1262), and the 13.4.4 preview reported stuck on the logo after updating (1263).
fetch stable-1262 "https://github.com/$REPO/releases/download/build-1796396010543/Parvagram-arm64-v8a.apk"
fetch preview-1263 "https://github.com/$REPO/releases/download/build-1796511074771/Parvagram-arm64-v8a.apk"
STABLE="apks/stable-1262/Parvagram-arm64-v8a.apk"
PREVIEW="apks/preview-1263/Parvagram-arm64-v8a.apk"

if [ "$MODE" = repro ]; then
  python3 "$HERE/hang_repro.py" "$VARIANT" report "$STABLE" "$PREVIEW"
  exit $?
fi

# Gate: the release users have now (it may be newer than 1262), then this build's arm64 APK, as phones get it.
LATEST_URL=$(curl -fsSL -H "Authorization: Bearer ${GH_TOKEN:-}" "https://api.github.com/repos/$REPO/releases/latest" \
  | python3 -c 'import json,sys; print(next(a["browser_download_url"] for a in json.load(sys.stdin)["assets"] if a["name"] == "Parvagram-arm64-v8a.apk"))')
fetch published "$LATEST_URL"
NEW_SRC=$(find "$3" -type f -name '*arm64-v8a*.apk' -print -quit)
test -s "$NEW_SRC"
mkdir -p apks/this-build
cp "$NEW_SRC" apks/this-build/Parvagram-arm64-v8a.apk
NEW=apks/this-build/Parvagram-arm64-v8a.apk
echo "This build: $(basename "$NEW_SRC"); published: $LATEST_URL"
case "${4:-}" in
  direct) python3 "$HERE/hang_repro.py" "$VARIANT" chat_list apks/published/Parvagram-arm64-v8a.apk "$NEW" ;;
  via-1263) python3 "$HERE/hang_repro.py" "$VARIANT" chat_list apks/published/Parvagram-arm64-v8a.apk "$PREVIEW" "$NEW" ;;
  *) echo "path: direct or via-1263"; exit 1 ;;
esac
