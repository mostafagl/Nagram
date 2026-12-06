"""In-place upgrade with a real signed-in account (Telegram test DC), as users update.

Path A: the published release (what users have) -> this build.
Path B: the published release -> the 13.4.4 preview that stuck on the logo (1263) -> this build.
Both use the arm64 APKs, as phones do (the emulator runs them through ARM translation).

Passing means, after the upgrade and again after a full stop and reopen: no login screen, the chat list is drawn,
a message the other account sends arrives, and a message sent from the app reaches the other account. Those last
two need the authorization the old version saved, so they prove the session survived; a chat list alone does not.
Path A also loads the signed-in database with 400k extra message rows before the upgrade.
The 1263 step of path B is a control: it is reported, never required.

Usage: upgrade_session.py <new-arm64-apk> <published-apk> <preview-1263-apk>
Exit 0 when every required check passed, 1 otherwise (also when the test DC refused to log in).
"""
import os
import random
import re
import sqlite3
import subprocess
import sys
import tempfile
import time

sys.path.insert(0, os.path.dirname(__file__))
import run_tests as rt  # noqa: E402
from ui import PKG, OUT, Check, adb, find, log, shell, shot, wait  # noqa: E402

DB = "/data/user/0/%s/files/cache4.db" % PKG
BULK_UID = 900000099
BULK_ROWS = 400000
LOGIN_SCREEN = r"^Start Messaging$|Your phone number|^Phone number$"
CHAT_LIST = r"^Search Chats$|^Search$|^New Message$"


def stacks(label):
    """Main and storage threads of the app's own process, into the log (for a launch that missed its screen)."""
    pid = shell("pidof %s" % PKG).strip()
    log("--- %s: app pid %s, on screen: %s" % (label, pid or "none", rt.texts()[:25]))
    if not pid:
        log("\n".join(rt.logcat(r"FATAL|AndroidRuntime|tmessages", 60)))
        return
    shell("rm -f /data/anr/*")
    shell("kill -3 %s" % pid)
    time.sleep(6)
    names = [n for n in shell("ls /data/anr").split() if n]
    for name in names:
        trace = shell("cat /data/anr/%s" % name, timeout=60)
        if ("pid %s " % pid) not in trace:
            continue
        with open(os.path.join(OUT, "stacks_%s.txt" % label), "w") as f:
            f.write(trace)
        for block in trace.split("\n\n"):
            head = block.split("\n", 1)[0]
            if head.startswith('"main"') or "MessagesStorage" in block or "storageQueue" in head or "DispatchQueue" in head:
                log(block[:4000])
    log("\n".join(rt.logcat(r"tmessages|MessagesStorage|db migration|deferred index", 40)))


def install(apk):
    out = adb("install", "-r", "-g", apk, timeout=300).strip()
    log("install", os.path.basename(apk), "->", out[-200:])
    return "Success" in out


def start():
    shell("am force-stop %s" % PKG)
    rt.launch()
    rt.dismiss_system_dialogs()


def reached_chat_list(seconds):
    """True once the chat list is drawn; False on the login screen or when nothing comes in time."""
    end = time.time() + seconds
    while time.time() < end:
        rt.dismiss_system_dialogs()
        if find(LOGIN_SCREEN):
            log("login screen is showing: the account is signed out")
            return False
        if find(CHAT_LIST):
            return True
        time.sleep(3)
    return False


def round_trip(tag):
    """The other account's message arrives in the app, and the app's message reaches the other account."""
    incoming = "Peer before %s %04d" % (tag, random.randint(0, 9999))
    if not rt.peer("send", rt.state["peer"], rt.state["phone"], incoming):
        return False, "peer could not send"
    try:
        rt.open_peer_chat()
    except RuntimeError as e:
        return False, str(e)
    got = wait(re.escape(incoming), 60) is not None
    outgoing = "App after %s %04d" % (tag, random.randint(0, 9999))
    field = find(r"^Message$", None, cls="EditText") or next((x for x in rt.dump() if "EditText" in x.cls), None)
    sent = False
    if field:
        rt.tap_xy(field.cx, field.cy)
        rt.type_text(outgoing)
        time.sleep(1)
        send = find(r"^Send$")
        if send:
            rt.tap(send)
        else:
            rt.key("KEYCODE_ENTER")
        sent = rt.peer("expect", rt.state["peer"], rt.state["phone"], outgoing, "90", timeout=150)
    shot("round_trip_" + tag)
    rt.back()
    return got and sent, "incoming %s, outgoing %s" % ("arrived" if got else "MISSING", "received" if sent else "MISSING")


def check_signed_in(tag, critical=True):
    ok = reached_chat_list(180)
    shot("chat_list_" + tag)
    if not ok:
        stacks(tag)
        Check.record("%s: chat list, still signed in" % tag, False, "see stacks", critical=critical)
        return False
    Check.record("%s: chat list, still signed in" % tag, True, critical=critical)
    good, detail = round_trip(tag)
    Check.record("%s: session works (message in and out)" % tag, good, detail, critical=critical)
    return good


def sign_in_on(apk):
    """A clean install of the old version, signed in on the test DC, with the peer's chat in its list."""
    adb("uninstall", PKG)
    if not install(apk):
        return False
    start()
    if not wait(r"Start Messaging|Your phone number|Phone number", 120):
        stacks("old_version_first_start")
        return False
    rt.state["logged_in"] = False
    rt.p05_login()
    if not rt.state["logged_in"]:
        return False
    if not rt.peer("send", rt.state["peer"], rt.state["phone"], "Hello before the upgrade"):
        return False
    return wait(r"Peer", 60) is not None


def load_bulk_rows():
    """Adds message rows to the signed-in database (app stopped), so the upgrade passes over a large table."""
    shell("am force-stop %s" % PKG)
    tmp = tempfile.mkdtemp()
    local = os.path.join(tmp, "cache4.db")
    adb("pull", DB, local)
    for side in ("-wal", "-shm"):
        adb("pull", DB + side, local + side)
    with sqlite3.connect(local) as db:
        version = db.execute("PRAGMA user_version").fetchone()[0]
        db.execute('''WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < ?)
                      INSERT OR IGNORE INTO messages_v2(mid, uid, read_state, send_state, date, data, out, ttl, media, imp, mention,
                          forwards, thread_reply_id, is_channel, reply_to_message_id, group_id, reply_to_story_id)
                      SELECT i, ?, 1, 0, 1700000000 + i, NULL, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 FROM n''', (BULK_ROWS, BULK_UID))
        db.commit()
        db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    owner = shell("stat -c %%u:%%g %s" % DB).strip()
    shell("rm -f %s-wal %s-shm" % (DB, DB))
    adb("push", local, DB, timeout=300)
    shell("chown %s %s; chmod 660 %s; restorecon %s" % (owner, DB, DB, DB))
    log("signed-in database at schema %d, %d bytes with %d extra rows" % (version, os.path.getsize(local), BULK_ROWS))
    return version


def db_after(tag):
    shell("am force-stop %s" % PKG)
    tmp = tempfile.mkdtemp()
    local = os.path.join(tmp, "cache4.db")
    adb("pull", DB, local)
    for side in ("-wal", "-shm"):
        adb("pull", DB + side, local + side)
    with sqlite3.connect(local) as db:
        version = db.execute("PRAGMA user_version").fetchone()[0]
        rows = db.execute("SELECT COUNT(*) FROM messages_v2 WHERE uid = ?", (BULK_UID,)).fetchone()[0]
        check = db.execute("PRAGMA quick_check").fetchone()[0]
    Check.record("%s: database upgraded in place (schema %d, extra rows %d, %s)" % (tag, version, rows, check),
                 version == 186 and rows == BULK_ROWS and check == "ok", critical=True)


def after_upgrade(tag):
    """The checks after an in-place upgrade: first start, then a full stop and a second start."""
    adb("logcat", "-c")
    start()
    check_signed_in(tag + "_first_start")
    start()
    check_signed_in(tag + "_after_full_stop")


def main():
    new_apk, published_apk, preview_apk = sys.argv[1:4]
    adb("wait-for-device")
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    shell("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; "
          "settings put global animator_duration_scale 0")
    rt.p00_test_dc_scheme()
    if not rt.state.get("peer_session_ready"):
        Check.record("second test account (peer) signed in", False, rt.untestable_reason() or "", critical=True)
    else:
        rt.state["peer"] = os.path.join(OUT, "peer.session")

        log("\n===== PATH A: published release -> this build =====")
        if sign_in_on(published_apk):
            Check.record("A: signed in on the published release", True, rt.state["phone"])
            version = load_bulk_rows()
            Check.record("A: published release at schema 182", version == 182, str(version))
            start()
            reached_chat_list(120)
            install(new_apk)
            after_upgrade("A")
            db_after("A")
        else:
            Check.record("A: signed in on the published release", False, rt.untestable_reason() or "", critical=True)

        log("\n===== PATH B: published release -> preview 1263 -> this build =====")
        if sign_in_on(published_apk):
            Check.record("B: signed in on the published release", True, rt.state["phone"])
            load_bulk_rows()
            start()
            reached_chat_list(120)
            install(preview_apk)
            adb("logcat", "-c")
            start()
            check_signed_in("B_preview_1263_first_start", critical=False)
            start()
            check_signed_in("B_preview_1263_after_full_stop", critical=False)
            install(new_apk)
            after_upgrade("B")
            db_after("B")
        else:
            Check.record("B: signed in on the published release", False, rt.untestable_reason() or "", critical=True)

    try:
        with open(os.path.join(OUT, "logcat.txt"), "w") as f:
            f.write(adb("logcat", "-d", "-v", "threadtime", timeout=120))
    except Exception as e:  # noqa
        log("logcat dump failed:", e)
    Check.summary()
    if Check.critical_failed:
        log("REQUIRED CHECKS FAILED: " + "; ".join(Check.critical_failed))
        sys.exit(1)
    sys.exit(0)


if __name__ == "__main__":
    main()
