#!/usr/bin/env bash
# CI-only regression: upgrade a prior installation with a cached account and database.
# No live Telegram account or owner data is used. This requires a disposable rooted emulator.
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
NEW_APK=$(find TMessagesProj/build/outputs/apk -type f -name '*x86_64*.apk' -print -quit)
test -s "$NEW_APK"
test -s published.apk || { echo "The 13.3.1 baseline APK was not downloaded by smoke_test.sh"; exit 1; }
RAW=$(mktemp -d)
trap 'rm -rf "$RAW"' EXIT

wait_for_chat_screen() {
  local name="$1"
  for i in $(seq 1 12); do
    timeout 10 adb shell uiautomator dump /sdcard/parva-upgrade.xml >/dev/null 2>&1 || { sleep 2; continue; }
    adb pull /sdcard/parva-upgrade.xml "$RAW/screen.xml" >/dev/null
    if python3 - "$RAW/screen.xml" "$PKG" <<'PY'
import sys
import xml.etree.ElementTree as ET
nodes = ET.parse(sys.argv[1]).iter('node')
labels = {node.get('content-desc','').strip().casefold() for node in nodes if node.get('package') == sys.argv[2]}
sys.exit(0 if {'search', 'new message'} <= labels else 1)
PY
    then
      echo "$name: the chat list and compose controls are drawn"
      return 0
    fi
    sleep 3
  done
  echo "::error::$name did not reach the chat list"
  adb shell dumpsys window windows | grep -E "mCurrentFocus|Splash Screen|$PKG" | head -40 || true
  adb logcat -d -b crash -t 120 || true
  return 1
}

# The previous smoke test may have left another build installed. Discard only this VM's copy.
adb uninstall "$PKG" >/dev/null || true
adb install published.apk
adb shell am force-stop "$PKG"
APP_UID=$(adb shell stat -c '%u:%g' "$APP_DIR" | tr -d '\r')
[[ "$APP_UID" =~ ^[0-9]+:[0-9]+$ ]]
python3 - "$RAW" <<'PY'
import base64, pathlib, struct, sys
p = pathlib.Path(sys.argv[1])
# TL_user at the official versions being compared: flags for self and first_name,
# no credentials, access hash, phone, or server identifiers.
name = b'Offline Upgrade Fixture'
tl_name = bytes([len(name)]) + name
tl_name += b'\x00' * (-len(tl_name) % 4)
data = struct.pack('<IIIQ', 0xB1B8CC83, (1 << 10) | (1 << 1), 0, 900000001) + tl_name
user = base64.b64encode(data).decode('ascii')
(p/'userconfing.xml').write_text(f'<?xml version="1.0" encoding="utf-8"?><map><string name="user">{user}</string><int name="selectedAccount" value="0"/><string name="active_accounts">0</string><boolean name="activeAccountsLoaded" value="true"/></map>')
(p/'mainconfig.xml').write_text('<?xml version="1.0" encoding="utf-8"?><map><string name="active_accounts">0</string></map>')
PY
adb shell "mkdir -p $APP_DIR/shared_prefs; chown $APP_UID $APP_DIR/shared_prefs; chmod 770 $APP_DIR/shared_prefs"
for prefs in userconfing.xml mainconfig.xml; do
  adb push "$RAW/$prefs" "$APP_DIR/shared_prefs/$prefs" >/dev/null
  adb shell "chown $APP_UID $APP_DIR/shared_prefs/$prefs; chmod 660 $APP_DIR/shared_prefs/$prefs; restorecon $APP_DIR/shared_prefs/$prefs"
done
adb shell am start -W -n "$ACT"
wait_for_chat_screen "13.3.1 baseline with offline cached account"
adb shell am force-stop "$PKG"

# Record a sentinel row in the old database so a destructive fallback cannot pass this test.
DB="$APP_DIR/files/cache4.db"
adb pull "$DB" "$RAW/cache4.db" >/dev/null
for sidecar in wal shm; do
  adb pull "$DB-$sidecar" "$RAW/cache4.db-$sidecar" >/dev/null 2>&1 || true
done
python3 - "$RAW/cache4.db" <<'PY'
import sqlite3, sys
with sqlite3.connect(sys.argv[1]) as db:
    assert db.execute('PRAGMA user_version').fetchone()[0] == 182, 'Did not reach the published baseline schema'
    db.execute('CREATE TABLE parva_upgrade_test_sentinel (proof TEXT NOT NULL)')
    db.execute("INSERT INTO parva_upgrade_test_sentinel VALUES ('cached data survived')")
    db.commit()
    assert db.execute('PRAGMA wal_checkpoint(TRUNCATE)').fetchone()[0] == 0
PY
adb shell "rm -f $DB-wal $DB-shm"
adb push "$RAW/cache4.db" "$DB" >/dev/null
adb shell "chown $APP_UID $DB; chmod 660 $DB; restorecon $DB"
adb logcat -c
adb install -r "$NEW_APK"
adb shell am start -W -n "$ACT"
wait_for_chat_screen "13.4.4 candidate after in-place upgrade"
adb shell am force-stop "$PKG"
mkdir "$RAW/after"
adb pull "$DB" "$RAW/after/cache4.db" >/dev/null
for sidecar in wal shm; do
  adb pull "$DB-$sidecar" "$RAW/after/cache4.db-$sidecar" >/dev/null 2>&1 || true
done
python3 - "$RAW/after/cache4.db" <<'PY'
import sqlite3, sys
with sqlite3.connect(sys.argv[1]) as db:
    assert db.execute('PRAGMA user_version').fetchone()[0] == 186, 'New schema migration did not complete'
    assert db.execute('SELECT proof FROM parva_upgrade_test_sentinel').fetchone() == ('cached data survived',)
print('Upgraded schema 182 -> 186 without recreating the cached database')
PY
