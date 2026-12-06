#!/bin/bash
# In-place upgrade with a real signed-in test DC account: see upgrade_session.py. $1 is this run's APK folder.
set -u
NEW=$(find "$1" -name '*arm64-v8a*.apk' | head -1)
REPO=${GITHUB_REPOSITORY:-mostafagl/Nagram}
AUTH=()
if [ -n "${GH_TOKEN:-}" ]; then AUTH=(-H "Authorization: Bearer $GH_TOKEN"); fi
# What users have: the latest published release. And the 13.4.4 preview (build 1263) that stuck on the logo.
PUBLISHED_URL=$(curl -fsSL "${AUTH[@]}" "https://api.github.com/repos/$REPO/releases/latest" \
  | python3 -c 'import json,sys; print(next(a["browser_download_url"] for a in json.load(sys.stdin)["assets"] if a["name"].endswith("arm64-v8a.apk")))')
PREVIEW_URL="https://github.com/$REPO/releases/download/build-1796511074771/Parvagram-arm64-v8a.apk"
mkdir -p old
curl -fsSL -o old/published.apk "$PUBLISHED_URL" || { echo "::error::could not download $PUBLISHED_URL"; exit 1; }
curl -fsSL -o old/preview-1263.apk "$PREVIEW_URL" || { echo "::error::could not download $PREVIEW_URL"; exit 1; }
echo "New: $NEW"
echo "Published: $PUBLISHED_URL"
echo "Preview: $PREVIEW_URL"
export UITEST_OUT="${UITEST_OUT:-$PWD/upgrade-session-out}"
mkdir -p "$UITEST_OUT"
python3 bin/scripts/uitest/upgrade_session.py "$NEW" old/published.apk old/preview-1263.apk
