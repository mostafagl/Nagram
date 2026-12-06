#!/usr/bin/env bash
# CI-only regression: upgrade a prior installation with a cached account and database, as a user does.
# No live Telegram account or owner data is used. This requires a disposable rooted emulator.
#
# Path A: published stable (13.3.1, schema 182) -> this build (x86_64).
# Path B: published stable -> the 13.4.4 preview that stuck on the logo (1263, arm64) -> this build (arm64).
# Each path: chat list after the upgrade, a chat opens, the app is fully stopped and reopened, the chat list
# and a chat open again, and the cached database (with a sentinel and bulk message rows) survived.
set -euo pipefail

test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 || { echo "Disposable emulator required"; exit 1; }
adb root
adb wait-for-device
test "$(adb shell id -u | tr -d '\r')" = 0 || { echo "Rooted test emulator required"; exit 1; }
adb shell svc wifi disable
adb shell svc data disable

PKG=com.mostafagl.parvagram
ACT="$PKG/org.telegram.ui.LaunchActivity"
APP_DIR="/data/user/0/$PKG"
DB="$APP_DIR/files/cache4.db"
SELF_ID=900000001
PEER_ID=900000002
BULK_UID=900000099
BULK_ROWS=400000
NEW_APK=$(find TMessagesProj/build/outputs/apk -type f -name '*x86_64*.apk' -print -quit)
NEW_ARM_APK=$(find TMessagesProj/build/outputs/apk -type f -name '*arm64-v8a*.apk' -print -quit)
# The 13.4.4 preview (build 1263, commit ace71914) users reported stuck on the logo after updating.
PREVIEW_URL=https://github.com/mostafagl/Nagram/releases/download/build-1796511074771/Parvagram-arm64-v8a.apk
test -s "$NEW_APK"
test -s "$NEW_ARM_APK"
test -s published.apk || { echo "The 13.3.1 baseline APK was not downloaded by smoke_test.sh"; exit 1; }
DIAG="$PWD/upgrade-diagnostics"
mkdir -p "$DIAG"
RAW=$(mktemp -d)
trap 'rm -rf "$RAW"' EXIT

# Thread stacks, the screen, and the log of a launch that did not reach its screen (fixture data only).
dump_diag() {
  local label="$1" pid
  echo "Collecting diagnostics: $label"
  cp "$RAW/screen.xml" "$DIAG/$label-screen.xml" 2>/dev/null || true
  adb shell dumpsys activity activities 2>/dev/null | grep -E "mResumedActivity|topResumedActivity|$PKG" | head -20 > "$DIAG/$label-activities.txt" || true
  pid=$(adb shell pidof "$PKG" | tr -d '\r' || true)
  echo "pid: ${pid:-none}" >> "$DIAG/$label-activities.txt"
  if [ -n "$pid" ]; then
    adb shell kill -3 "$pid" || true
    sleep 5
    adb pull /data/anr "$DIAG/$label-anr" >/dev/null 2>&1 || true
  fi
  adb logcat -d -t 3000 > "$DIAG/$label-logcat.txt" 2>&1 || true
  adb logcat -d -b crash > "$DIAG/$label-crash.txt" 2>&1 || true
  # The same in short, in the job log: what is on screen, the top activity, and the app's own log lines.
  echo "--- $label: on screen (text | content-desc | class) ---"
  python3 - "$RAW/screen.xml" <<'PY' || true
import sys
import xml.etree.ElementTree as ET
for node in ET.parse(sys.argv[1]).iter('node'):
    text, desc = node.get('text', '').strip(), node.get('content-desc', '').strip()
    if text or desc:
        print(f"{text[:80]} | {desc[:80]} | {node.get('class', '').rsplit('.', 1)[-1]} | {node.get('package')}")
PY
  echo "--- $label: activities ---"
  cat "$DIAG/$label-activities.txt" || true
  echo "--- $label: app log ---"
  if [ -n "$pid" ]; then
    adb logcat -d --pid="$pid" -t 150 2>/dev/null | cut -c1-300 || true
  fi
  grep -E "AndroidRuntime|FATAL|tmessages|parvagram" "$DIAG/$label-logcat.txt" | grep -vE "ActivityManager|WindowManager|AiAiEcho|PackageManager|nativeloader" | tail -60 | cut -c1-300 || true
  echo "--- $label: anr traces, main thread ---"
  for f in "$DIAG/$label-anr"/*; do
    [ -f "$f" ] && awk '/^"main"/{p=1} p&&/^$/{exit} p' "$f" | head -60
  done 2>/dev/null || true
}

# Waits until every one of the labels is on screen, or any one of them with "any". A label is a content
# description or a text (case-insensitive); "a|b" accepts either.
wait_for_labels() {
  local tries="$1" mode="$2"
  shift 2
  for i in $(seq 1 "$tries"); do
    timeout 10 adb shell uiautomator dump /sdcard/parva-upgrade.xml >/dev/null 2>&1 || { sleep 2; continue; }
    adb pull /sdcard/parva-upgrade.xml "$RAW/screen.xml" >/dev/null
    if python3 - "$RAW/screen.xml" "$PKG" "$mode" "$@" <<'PY'
import sys
import xml.etree.ElementTree as ET
nodes = ET.parse(sys.argv[1]).iter('node')
labels = set()
for node in nodes:
    if node.get('package') == sys.argv[2]:
        labels.add(node.get('content-desc', '').strip().casefold())
        labels.add(node.get('text', '').strip().casefold())
groups = [set(w.casefold().split('|')) for w in sys.argv[4:]]
found = [bool(group & labels) for group in groups]
sys.exit(0 if (any(found) if sys.argv[3] == 'any' else all(found)) else 1)
PY
    then
      return 0
    fi
    sleep 3
  done
  return 1
}

wait_for_chat_list() {
  local name="$1" tries="${2:-20}"
  # The search field is "Search Chats" in 13.3.1; a search button is "Search".
  if wait_for_labels "$tries" all 'search|search chats' 'new message'; then
    echo "$name: the chat list and compose controls are drawn"
    return 0
  fi
  echo "$name did not reach the chat list"
  return 1
}

# Opens the cached private chat with the fixture peer; offline, so only local data can draw it.
open_cached_chat() {
  local name="$1" tries="${2:-20}"
  adb shell am start -W -a android.intent.action.VIEW -d "tg://openmessage?user_id=$PEER_ID" -n "$ACT" >/dev/null
  if wait_for_labels "$tries" any 'attach media' 'emoji, stickers, and gifs' 'message'; then
    echo "$name: the cached chat opened with its input field"
    return 0
  fi
  echo "$name did not open the cached chat"
  return 1
}

# Requires the step to pass; on failure saves diagnostics and fails the test.
must() {
  local label="$1"
  shift
  "$@" || { echo "::error::$label failed"; dump_diag "$label"; exit 1; }
}

# The fixture account has no authorization key, and the network layer logs out a saved user without one when it
# starts (ConnectionsManager::loadConfig, the same in 13.3.1). A real account has its key in tgnet.dat; the fixture
# drops that file before every start so that what is tested is the app's own upgrade of the cached account and
# database. Persisting a real authorization across the upgrade is not covered here.
launch() {
  adb shell am force-stop "$PKG"
  adb shell "rm -f $APP_DIR/files/tgnet.dat $APP_DIR/files/tgnet.dat.bak"
  adb shell am start -W -n "$ACT" >/dev/null
}

cold_start() {
  launch
}

pull_db() {
  local to="$1"
  mkdir -p "$to"
  adb pull "$DB" "$to/cache4.db" >/dev/null
  for sidecar in wal shm; do
    adb pull "$DB-$sidecar" "$to/cache4.db-$sidecar" >/dev/null 2>&1 || true
  done
}

# Fresh install of the published stable with an offline cached account, a cached peer user, a sentinel row,
# and bulk message rows (so that statements passing over the messages table do real work).
install_baseline() {
  adb uninstall "$PKG" >/dev/null || true
  adb install published.apk
  adb shell am force-stop "$PKG"
  # A system permission dialog over the chat list would hide it from the check; the grants survive updates.
  for perm in POST_NOTIFICATIONS READ_CONTACTS WRITE_CONTACTS; do
    adb shell pm grant "$PKG" "android.permission.$perm" 2>/dev/null || true
  done
  APP_UID=$(adb shell stat -c '%u:%g' "$APP_DIR" | tr -d '\r')
  [[ "$APP_UID" =~ ^[0-9]+:[0-9]+$ ]]
  python3 - "$RAW" "$SELF_ID" <<'PY'
import base64, pathlib, struct, sys
p = pathlib.Path(sys.argv[1])
# TL_user at the official versions being compared: flags for self and first_name,
# no credentials, access hash, phone, or server identifiers.
name = b'Offline Upgrade Fixture'
tl_name = bytes([len(name)]) + name
tl_name += b'\x00' * (-len(tl_name) % 4)
data = struct.pack('<IIIQ', 0xB1B8CC83, (1 << 10) | (1 << 1), 0, int(sys.argv[2])) + tl_name
user = base64.b64encode(data).decode('ascii')
(p/'userconfing.xml').write_text(f'<?xml version="1.0" encoding="utf-8"?><map><string name="user">{user}</string><int name="selectedAccount" value="0"/><string name="active_accounts">0</string><boolean name="activeAccountsLoaded" value="true"/></map>')
(p/'mainconfig.xml').write_text('<?xml version="1.0" encoding="utf-8"?><map><string name="active_accounts">0</string></map>')
PY
  adb shell "mkdir -p $APP_DIR/shared_prefs; chown $APP_UID $APP_DIR/shared_prefs; chmod 770 $APP_DIR/shared_prefs"
  for prefs in userconfing.xml mainconfig.xml; do
    adb push "$RAW/$prefs" "$APP_DIR/shared_prefs/$prefs" >/dev/null
    adb shell "chown $APP_UID $APP_DIR/shared_prefs/$prefs; chmod 660 $APP_DIR/shared_prefs/$prefs; restorecon $APP_DIR/shared_prefs/$prefs"
  done
  launch
  must baseline-chat-list wait_for_chat_list "13.3.1 baseline with offline cached account" 30
  adb shell am force-stop "$PKG"

  rm -rf "$RAW/base"
  pull_db "$RAW/base"
  python3 - "$RAW/base/cache4.db" "$SELF_ID" "$PEER_ID" "$BULK_UID" "$BULK_ROWS" <<'PY'
import sqlite3, struct, sys
path, self_id, peer_id, bulk_uid, bulk_rows = sys.argv[1], *map(int, sys.argv[2:])
def tl_user(uid, flags, name):
    tl = bytes([len(name)]) + name
    tl += b'\x00' * (-len(tl) % 4)
    return struct.pack('<IIIQ', 0xB1B8CC83, flags, 0, uid) + tl
with sqlite3.connect(path) as db:
    assert db.execute('PRAGMA user_version').fetchone()[0] == 182, 'Did not reach the published baseline schema'
    db.execute('CREATE TABLE parva_upgrade_test_sentinel (proof TEXT NOT NULL)')
    db.execute("INSERT INTO parva_upgrade_test_sentinel VALUES ('cached data survived')")
    db.execute('INSERT OR REPLACE INTO users(uid, name, status, data) VALUES (?, ?, 0, ?)',
               (self_id, 'offline upgrade fixture', tl_user(self_id, (1 << 10) | (1 << 1), b'Offline Upgrade Fixture')))
    db.execute('INSERT OR REPLACE INTO users(uid, name, status, data) VALUES (?, ?, 0, ?)',
               (peer_id, 'upgrade fixture peer', tl_user(peer_id, 1 << 1, b'Upgrade Fixture Peer')))
    # Read, outgoing, sent rows of a dialog that is never shown: real work for any pass over messages_v2,
    # nothing for the unread or unsent paths to load.
    db.execute('''WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < ?)
                  INSERT INTO messages_v2(mid, uid, read_state, send_state, date, data, out, ttl, media, imp, mention, forwards, thread_reply_id, is_channel, reply_to_message_id, group_id, reply_to_story_id)
                  SELECT i, ?, 1, 0, 1700000000 + i, NULL, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 FROM n''', (bulk_rows, bulk_uid))
    db.commit()
    assert db.execute('PRAGMA wal_checkpoint(TRUNCATE)').fetchone()[0] == 0
PY
  adb shell "rm -f $DB-wal $DB-shm"
  adb push "$RAW/base/cache4.db" "$DB" >/dev/null
  adb shell "chown $APP_UID $DB; chmod 660 $DB; restorecon $DB"
  echo "Seeded the baseline database: $(stat -c %s "$RAW/base/cache4.db") bytes, $BULK_ROWS bulk message rows"
}

# The user's path after an in-place upgrade: chat list, open a chat, fully stop, reopen, chat list, open a chat.
check_upgraded() {
  local label="$1" name="$2"
  must "$label-chat-list" wait_for_chat_list "$name after in-place upgrade" 40
  must "$label-open-chat" open_cached_chat "$name after in-place upgrade"
  cold_start
  must "$label-reopen-chat-list" wait_for_chat_list "$name after a full stop and reopen"
  must "$label-reopen-open-chat" open_cached_chat "$name after a full stop and reopen"
  adb shell am force-stop "$PKG"
  rm -rf "$RAW/after"
  pull_db "$RAW/after"
  python3 - "$RAW/after/cache4.db" "$BULK_UID" "$BULK_ROWS" <<'PY'
import sqlite3, sys
with sqlite3.connect(sys.argv[1]) as db:
    assert db.execute('PRAGMA user_version').fetchone()[0] == 186, 'New schema migration did not complete'
    assert db.execute('SELECT proof FROM parva_upgrade_test_sentinel').fetchone() == ('cached data survived',)
    assert db.execute('SELECT COUNT(*) FROM messages_v2 WHERE uid = ?', (int(sys.argv[2]),)).fetchone()[0] == int(sys.argv[3]), 'Cached messages were lost'
    assert db.execute('PRAGMA quick_check').fetchone()[0] == 'ok', 'Database is damaged'
print('Schema 182 -> 186 without recreating the cached database; sentinel and cached messages intact')
PY
}

echo "===== PATH A: 13.3.1 stable -> this build ====="
install_baseline
adb logcat -c
adb install -r "$NEW_APK"
launch
check_upgraded path-a "This build (x86_64), from 13.3.1"

echo "===== PATH B: 13.3.1 stable -> 13.4.4 preview 1263 -> this build ====="
curl -fsSL -o "$RAW/preview.apk" "$PREVIEW_URL"
install_baseline
adb logcat -c
adb install -r "$RAW/preview.apk"
launch
# Control, not a requirement: whether this emulator reproduces the reported hang of the preview.
if wait_for_chat_list "Preview 1263 after in-place upgrade" 40; then
  echo "Control: preview 1263 reached the chat list here (the reported hang is not reproduced on this emulator)"
else
  echo "::warning::Control: preview 1263 did not reach the chat list here (reported hang reproduced)"
  dump_diag path-b-preview-1263
fi
cold_start
if wait_for_chat_list "Preview 1263 after a full stop and reopen" 20; then
  echo "Control: preview 1263 reached the chat list after a full stop"
else
  echo "::warning::Control: preview 1263 did not reach the chat list after a full stop"
  dump_diag path-b-preview-1263-reopen
fi
adb shell am force-stop "$PKG"
adb logcat -c
adb install -r "$NEW_ARM_APK"
launch
check_upgraded path-b "This build (arm64-v8a), from preview 1263"
echo "Upgrade paths A and B passed"
