"""In-place upgrade of a signed-in installation, as users update, without a Telegram login.

The first APK of the chain is installed clean and started online at its intro, so the network layer makes its own
permanent authorization key and saves it in tgnet.dat (as for any installation; no account is involved). The network
is then cut, and an account is put into the app's own storage: the user in userconfing.xml, the cached users and
400k message rows in cache4.db. tgnet.dat is kept, so the network layer loads the saved key and keeps the account
(ConnectionsManager::loadConfig logs out a saved user only when the home datacenter has no key). The installation is
then started once to confirm it shows the chat list. Each next APK is installed over it with `adb install -r` (no
uninstall, no data cleared) and started twice, with a full stop in between.

What a start is classified as, within its time:
  chat_list  the chat list is drawn (search and compose controls)
  login      the login screen: the account was dropped
  anr        the system's "isn't responding" dialog
  hang       the process is alive and neither screen came (the logo stays)
  dead       no process
On anr or hang the main thread, the storage and network threads, and the log are printed.

The server cannot be asked here (the account has no authorization on any server), so what is tested is the upgrade
of a signed-in installation's own files and the app's start on them, not a session with the server.

Variants (the saved state the upgrade starts from):
  plain         offline
  socks         offline, an enabled SOCKS5 proxy that does not answer
  v2ray         offline, an enabled V2Ray (VLESS) proxy
  v2ray_online  online, an enabled V2Ray (VLESS) proxy
  engine        offline, the server's android_mtproto_engine switch saved as on
  online        online, no proxy (the server is reached, and drops the account it does not know: login is expected)

Usage: hang_repro.py <variant> <expect> <apk> <apk> [<apk> ...]
  expect: "chat_list" to require it on both starts of the last APK (exit 1 otherwise), "report" to only report.
"""
import os
import re
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

sys.path.insert(0, os.path.dirname(__file__))
from ui import PKG, OUT, adb, log, shell  # noqa: E402
from run_tests import VLESS  # noqa: E402

APP_DIR = "/data/user/0/%s" % PKG
DB = APP_DIR + "/files/cache4.db"
PREFS = APP_DIR + "/shared_prefs"
SELF_ID = 900000001
PEER_ID = 900000002
BULK_UID = 900000099
BULK_ROWS = 400000
LOGIN = re.compile(r"^(Start Messaging|Your phone number|Phone number|Your Phone)$", re.I)
CHAT_LIST = re.compile(r"^(Search Chats|Search|New Message)$", re.I)
ANR = re.compile(r"Parvagram isn.t responding", re.I)
OTHER_ANR = re.compile(r"isn.t responding", re.I)


def screen():
    """Labels on screen as (label, package). The dump times out rather than waits while the app's UI thread is busy."""
    shell("rm -f /sdcard/hr.xml; timeout 20 uiautomator dump /sdcard/hr.xml >/dev/null 2>&1", timeout=40)
    xml = shell("cat /sdcard/hr.xml 2>/dev/null")
    if "<hierarchy" not in xml:
        return None
    try:
        root = ET.fromstring(xml[xml.index("<hierarchy"):xml.rindex("</hierarchy>") + len("</hierarchy>")])
    except Exception:  # noqa
        return None
    out = []
    for e in root.iter("node"):
        label = (e.get("text") or e.get("content-desc") or "").strip()
        if label:
            out.append((label, e.get("package") or ""))
    return out


def pid():
    return shell("pidof %s" % PKG).strip()


def app_uid():
    return shell("stat -c %%u %s 2>/dev/null" % APP_DIR).strip()


FIREWALLS = ("iptables", "ip6tables")


def app_rules(tool):
    return [r for r in shell("%s -S OUTPUT 2>/dev/null" % tool).splitlines() if "--uid-owner" in r and "REJECT" in r]


def network(on):
    """Online or offline for the app alone: offline, its own traffic (IPv4 and IPv6) is rejected.

    The emulator's network is left on. Turning its radios off and on again did not bring it back reliably: the next
    installation's first start then made no key, and the seeded account was signed out (loadConfig: no key for the
    current datacenter)."""
    for tool in FIREWALLS:
        for rule in app_rules(tool):
            shell("%s %s" % (tool, rule.replace("-A OUTPUT", "-D OUTPUT", 1)))
    if on:
        if any(app_rules(tool) for tool in FIREWALLS):
            raise SystemExit("network: the app's traffic is still rejected")
        return
    uid = app_uid()
    if not uid.isdigit():
        raise SystemExit("network: the app is not installed, so its traffic cannot be rejected")
    for tool in FIREWALLS:
        shell("%s -A OUTPUT -m owner --uid-owner %s -j REJECT" % (tool, uid))
    if not all(app_rules(tool) for tool in FIREWALLS):
        raise SystemExit("network: could not reject the app's traffic (uid %s)" % uid)


def start():
    shell("am force-stop %s" % PKG)
    shell("logcat -c; logcat -b crash -c")
    shell("am start -n %s/org.telegram.ui.LaunchActivity >/dev/null" % PKG)


def crashes():
    """The crash log since the start: the exception, its causes and their stacks (the app's code is obfuscated, but
    the exception types and messages, and the framework frames, are not)."""
    out = shell("logcat -d -b crash")
    return [l for l in out.splitlines() if l.strip() and "uiautomator" not in l][:150]


def stacks(tag):
    p = pid()
    log("--- %s: app pid %s" % (tag, p or "none"))
    if p:
        shell("rm -f /data/anr/*")
        shell("kill -3 %s" % p)
        time.sleep(8)
        for name in [n for n in shell("ls /data/anr").split() if n]:
            trace = shell("cat /data/anr/%s" % name, timeout=60)
            if ("pid %s " % p) not in trace:
                continue
            with open(os.path.join(OUT, "stacks_%s.txt" % tag), "w") as f:
                f.write(trace)
            for block in trace.split("\n\n"):
                head = block.split("\n", 1)[0]
                if (head.startswith('"main"') or re.search(r'"[^"]*(Storage|DispatchQueue|tgnet|Engine|V2Ray|stage|global|'
                                                             r'Network|Connections)[^"]*"', head, re.I)
                        or "MessagesStorage" in block or "V2RayTransport" in block or "ConnectionsManager" in block):
                    log(block[:5000])
    for line in crashes():
        log("crash:", line)
    lines = [l for l in shell("logcat -d -v brief", timeout=60).splitlines()
             if re.search(r"nagram|tmessages|parvagram|GoLog|V2Ray|Xray|tgnet|AndroidRuntime|ActivityManager: (ANR|Process)", l, re.I)
             and "uiautomator" not in l and not re.search(r"AndroidRuntime\(\s*\d+\): (>>>>>>|Using default|Leaving lock|Calling main|Shutting down)", l)]
    log("\n".join(lines[-150:]))


def observe(tag, seconds):
    """Waits for the first screen of a start and classifies it (see the module doc)."""
    end = time.time() + seconds
    last = []
    while time.time() < end:
        labels = screen()
        if labels is not None:
            last = labels
            own = [l for l, p in labels if p == PKG]
            if any(ANR.search(l) for l, _ in labels):
                result = "anr"
                break
            if any(OTHER_ANR.search(l) for l, _ in labels):
                # Another app's dialog (the emulator's launcher at boot): let it wait, it is not the app's state.
                from ui import find, tap_xy
                n = find(r"^Wait$")
                if n:
                    tap_xy(n.cx, n.cy)
                continue
            if any(LOGIN.match(l) for l in own):
                result = "login"
                break
            if any(CHAT_LIST.match(l) for l in own):
                result = "chat_list"
                break
        if not pid():
            time.sleep(3)
            if not pid():
                result = "dead"
                break
        time.sleep(3)
    else:
        result = "hang" if pid() else "dead"
    took = seconds - max(0, int(end - time.time()))
    log("OUTCOME %s: %s after %ds; on screen: %s" % (tag, result, took, [l for l, _ in last][:20]))
    try:
        data = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout
        with open(os.path.join(OUT, "%s.png" % tag), "wb") as f:
            f.write(data)
    except Exception:  # noqa
        pass
    found = crashes()
    if found:
        log("%s: %d crash log lines (printed below)" % (tag, len(found)))
    if result in ("anr", "hang", "dead") or found:
        stacks(tag)
    return result


def install(apk, clean):
    if clean:
        adb("uninstall", PKG)
    out = adb("install", "-r", "-g", apk, timeout=600).strip()
    log("install", os.path.basename(os.path.dirname(apk)) + "/" + os.path.basename(apk), "->", out[-120:])
    if "Success" not in out:
        raise SystemExit("install failed: " + out[-300:])


def tl_user(uid, flags, name):
    import struct
    tl = bytes([len(name)]) + name
    tl += b"\x00" * (-len(tl) % 4)
    return struct.pack("<IIIQ", 0xB1B8CC83, flags, 0, uid) + tl


def edit_prefs(name, values):
    """Sets values in one of the app's shared preference files (app stopped)."""
    tmp = tempfile.mkdtemp()
    local = os.path.join(tmp, name)
    adb("pull", "%s/%s" % (PREFS, name), local)
    if os.path.exists(local) and os.path.getsize(local) > 0:
        root = ET.parse(local).getroot()
    else:
        root = ET.Element("map")
    for key, value in values.items():
        for e in list(root):
            if e.get("name") == key:
                root.remove(e)
        if isinstance(value, bool):
            ET.SubElement(root, "boolean", name=key, value="true" if value else "false")
        elif isinstance(value, int):
            ET.SubElement(root, "int", name=key, value=str(value))
        else:
            e = ET.SubElement(root, "string", name=key)
            e.text = value
    ET.ElementTree(root).write(local, encoding="utf-8", xml_declaration=True)
    owner = shell("stat -c %%u:%%g %s" % APP_DIR).strip()
    shell("mkdir -p %s; chown %s %s; chmod 771 %s" % (PREFS, owner, PREFS, PREFS))
    adb("push", local, "%s/%s" % (PREFS, name))
    shell("chown %s %s/%s; chmod 660 %s/%s; restorecon -R %s" % (owner, PREFS, name, PREFS, name, PREFS))


def seed_account():
    """The signed-in user as the app saves it (the same fixture user as upgrade_cached_account_test.sh)."""
    import base64
    edit_prefs("userconfing.xml", {
        "user": base64.b64encode(tl_user(SELF_ID, (1 << 10) | (1 << 1), b"Offline Upgrade Fixture")).decode(),
        "selectedAccount": 0,
        "active_accounts": "0",
        "activeAccountsLoaded": True,
    })
    edit_prefs("mainconfig.xml", {"active_accounts": "0"})


def seed_database():
    """Cached users, a sentinel and bulk message rows in the database of the stopped app."""
    tmp = tempfile.mkdtemp()
    local = pull_stopped_database(tmp, "seeding the database")
    with sqlite3.connect(local) as db:
        version = db.execute("PRAGMA user_version").fetchone()[0]
        db.execute("CREATE TABLE IF NOT EXISTS parva_upgrade_test_sentinel (proof TEXT NOT NULL)")
        db.execute("INSERT INTO parva_upgrade_test_sentinel VALUES ('cached data survived')")
        db.execute("INSERT OR REPLACE INTO users(uid, name, status, data) VALUES (?, ?, 0, ?)",
                   (SELF_ID, "offline upgrade fixture", tl_user(SELF_ID, (1 << 10) | (1 << 1), b"Offline Upgrade Fixture")))
        db.execute("INSERT OR REPLACE INTO users(uid, name, status, data) VALUES (?, ?, 0, ?)",
                   (PEER_ID, "upgrade fixture peer", tl_user(PEER_ID, 1 << 1, b"Upgrade Fixture Peer")))
        db.execute('''WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < ?)
                      INSERT OR IGNORE INTO messages_v2(mid, uid, read_state, send_state, date, data, out, ttl, media, imp,
                          mention, forwards, thread_reply_id, is_channel, reply_to_message_id, group_id, reply_to_story_id)
                      SELECT i, ?, 1, 0, 1700000000 + i, NULL, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 FROM n''', (BULK_ROWS, BULK_UID))
        db.commit()
        db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    log("database at schema %d, %d bytes, with %d extra message rows" % (version, os.path.getsize(local), BULK_ROWS))
    replace_database(local, "seeding the database",
                     lambda st: st[0] == version and st[1] == BULK_ROWS and st[2] == 1)
    shutil.rmtree(tmp, ignore_errors=True)
    return version


SEED_STAGE = "/data/local/tmp/parva_seed_cache4.db"


def what_started_the_app():
    """Diagnostics only: the system's record of what (re)started the app's process, e.g. a bound account or sync
    service right after a force-stop."""
    lines = [l for l in shell("logcat -d -b events,main,system | grep -i 'Start proc' | grep %s | tail -3" % PKG).splitlines() if l.strip()]
    return " / ".join(l.strip()[-200:] for l in lines) or "(no record)"


def pull_stopped_database(tmp, what):
    """The app's database as the stopped app left it. The system can start the app's process again right after a
    force-stop (its account and sync services); a copy read while that process has the database open is not used."""
    local = os.path.join(tmp, "cache4.db")
    for attempt in range(1, 4):
        stop_for_files(what)
        for f in (local, local + "-wal", local + "-shm"):
            if os.path.exists(f):
                os.remove(f)
        adb("pull", DB, local)
        for side in ("-wal", "-shm"):
            adb("pull", DB + side, local + side)
        if not pid():
            return local
        log("%s: the app's process %s started while its database was read (try %d; %s)" % (what, pid(), attempt, what_started_the_app()))
    raise SystemExit("SETUP FAILED (not an app result): %s: the app's process kept starting while its database was read" % what)


def replace_database(local, what, seeded):
    """Puts the seeded copy in place of the app's database. The copy is staged on the device first, so the swap
    itself (stop, remove -wal/-shm, copy) is one shell command, not the seconds a 100 MB push takes, during which a
    restarted process can open the old file and Telegram then drops the database as malformed. The result is read
    back; a seed that did not take is setup failing, never a verdict about the app."""
    owner = shell("stat -c %%u:%%g %s" % APP_DIR).strip()
    adb("push", local, SEED_STAGE, timeout=300)
    try:
        for attempt in range(1, 4):
            out = shell("am force-stop {p}; for i in 1 2 3 4 5 6 7 8 9 10; do pidof {p} >/dev/null || break; sleep 0.3; done; "
                        "P=$(pidof {p}); [ -n \"$P\" ] && kill -9 $P && sleep 0.5; "
                        "rm -f {db}-wal {db}-shm && cp {st} {db} && chown {o} {db} && chmod 660 {db} && restorecon {db} "
                        "&& echo SWAPPED".format(p=PKG, db=DB, st=SEED_STAGE, o=owner), timeout=180)
            if "SWAPPED" not in out:
                log("%s: the swap did not complete (try %d): %r" % (what, attempt, out.strip()[-300:]))
                continue
            state = database_state("on the device after %s (try %d)" % (what, attempt), stop=True)
            if state and seeded(state):
                return
            log("%s: the seeded database did not stay in place (try %d; %s)" % (what, attempt, what_started_the_app()))
        raise SystemExit("SETUP FAILED (not an app result): %s: the seeded database did not stay in place" % what)
    finally:
        shell("rm -f %s" % SEED_STAGE)


def stop_for_files(what):
    """Stops the app and waits for its process to end before its files are replaced: a process that still has the
    database open in WAL mode while cache4.db is swapped and its -wal removed can see a malformed file, and Telegram
    then deletes the database (MessagesStorage.openDatabase), which no upgrade step did."""
    shell("am force-stop %s" % PKG)
    for _ in range(20):
        if not pid():
            return
        time.sleep(0.5)
    log("%s: the app's process %s did not end after force-stop; killing it" % (what, pid()))
    shell("kill -9 %s" % pid())
    time.sleep(1)


def storage_evidence(tag):
    """Diagnostics only (no verdict): free space and what the app logged about its database since the last start, so a
    database that is not kept can be traced to the start that dropped it."""
    log("--- storage %s: %s" % (tag, " ".join(shell("df -k /data | tail -1").split()[1:4])))
    pattern = r"malformed|db version|create new database|Database restored|SQLite|database|ENOSPC|No space|MessagesStorage"
    lines = [l for l in shell("logcat -d -v brief", timeout=60).splitlines() if re.search(pattern, l, re.I)
             and "uiautomator" not in l]
    logs_dir = "/sdcard/Android/data/%s/files/logs" % PKG
    for name in [n for n in shell("ls %s 2>/dev/null" % logs_dir).split() if n.endswith(".txt")][-3:]:
        lines += ["%s: %s" % (name, l) for l in shell("cat %s/%s" % (logs_dir, name), timeout=60).splitlines()
                  if re.search(pattern, l, re.I)]
    for line in lines[-40:]:
        log("storage %s: %s" % (tag, line[:300]))


def database_state(tag, stop=False):
    """The seeded rows and sentinel as they are now (diagnostics only: logged, no verdict), as (schema, rows,
    sentinel), or None when the file has no message table (a database the app was creating anew)."""
    tmp = tempfile.mkdtemp()
    local = os.path.join(tmp, "cache4.db")
    if stop:
        stop_for_files("reading the database (%s)" % tag)
    adb("pull", DB, local)
    for side in ("-wal", "-shm"):
        adb("pull", DB + side, local + side)
    try:
        with sqlite3.connect(local) as db:
            version = db.execute("PRAGMA user_version").fetchone()[0]
            sentinel = db.execute("SELECT COUNT(*) FROM sqlite_master WHERE name = 'parva_upgrade_test_sentinel'").fetchone()[0]
            rows = db.execute("SELECT COUNT(*) FROM messages_v2 WHERE uid = ?", (BULK_UID,)).fetchone()[0]
            music = db.execute("SELECT COUNT(*) FROM messages_v2 WHERE uid = ? AND mid >= 7001", (PEER_ID,)).fetchone()[0]
    except sqlite3.Error as e:
        log("DATABASE %s (diagnostic): unreadable or without its tables (%s)" % (tag, e))
        return None
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    log("DATABASE %s (diagnostic): schema %d, extra rows %d, sentinel %d, music %d" % (tag, version, rows, sentinel, music))
    return version, rows, sentinel, music


def database_after(tag):
    shell("am force-stop %s" % PKG)
    tmp = tempfile.mkdtemp()
    local = os.path.join(tmp, "cache4.db")
    adb("pull", DB, local)
    for side in ("-wal", "-shm"):
        adb("pull", DB + side, local + side)
    with sqlite3.connect(local) as db:
        version = db.execute("PRAGMA user_version").fetchone()[0]
        rows = db.execute("SELECT COUNT(*) FROM messages_v2 WHERE uid = ?", (BULK_UID,)).fetchone()[0]
        sentinel = db.execute("SELECT COUNT(*) FROM sqlite_master WHERE name = 'parva_upgrade_test_sentinel'").fetchone()[0]
        check = db.execute("PRAGMA quick_check").fetchone()[0]
    ok = version == 186 and rows == BULK_ROWS and sentinel == 1 and check == "ok"
    log("DATABASE %s: schema %d, extra rows %d, sentinel %d, %s -> %s" % (tag, version, rows, sentinel, check,
                                                                          "kept" if ok else "NOT KEPT"))
    return ok


def tgnet_key():
    """Size of tgnet.dat: it holds the datacenters and their keys (a few hundred bytes without a key)."""
    return shell("stat -c %%s %s/files/tgnet.dat 2>/dev/null" % APP_DIR).strip() or "missing"


def advanced_tabs():
    """Parvagram settings > Experimental on the upgraded installation: run_tests.p10b_advanced_tabs_layout.

    Returns True or False for the layout, or None when the screen could not be reached (not a layout result).
    """
    import run_tests as rt
    from ui import Check, find, swipe_up, tap, wait
    start()
    if not wait(r"^(Search Chats|Search|New Message)$", 90):
        log("advanced tabs: the chat list did not come")
        return None
    settings = find(r"^Settings$")
    if settings:
        tap(settings)
    else:
        rt.open_settings()
    entry = wait(r"^Parvagram settings$", 10)
    for _ in range(8):
        if entry:
            break
        swipe_up()
        entry = find(r"^Parvagram settings$")
    if not entry:
        log("advanced tabs: Parvagram settings not found: %s" % rt.texts()[:20])
        return None
    tap(entry)
    time.sleep(2)
    rt.state["logged_in"] = True
    before = len(Check.results)
    rt.p10b_advanced_tabs_layout()
    recorded = Check.results[before:]
    if not recorded:
        return None
    name, ok, detail = recorded[-1]
    if not ok and detail.startswith("Advanced not found"):
        return None
    return ok



# ----------------------------------------------------------------------------------------------- music UI (diagnostic)
# The redesigned music bubble and player, on the signed-in offline installation: music messages from the fixture peer
# are put into the app's database the way the app stores them, the chat is opened and a song is played (offline, so
# it stays at the start of its download), then the player and its queue are opened. Screenshots are written as JPEG
# into the log between MUSICSHOT markers (the job's artifacts may not be readable where they are reviewed).
# No verdict: this is evidence for the layout, not a gate.

def tl_bytes(b):
    import struct
    if len(b) < 254:
        out = bytes([len(b)]) + b
    else:
        out = b"\xfe" + struct.pack("<I", len(b))[:3] + b
    return out + b"\x00" * (-len(out) % 4)


def tl_music_message(mid, date, doc_id, title, performer, duration, size, file_name):
    """TLRPC.TL_message (0x7600b9d3) from the peer with TL_messageMediaDocument: TL_document with audio and file name."""
    import struct
    peer = lambda uid: struct.pack("<Iq", 0x59511722, uid)
    audio = struct.pack("<III", 0x9852f9c6, 1 | 2, duration) + tl_bytes(title.encode()) + tl_bytes(performer.encode())
    name = struct.pack("<I", 0x15590068) + tl_bytes(file_name.encode())
    attributes = struct.pack("<II", 0x1cb5c415, 2) + audio + name
    document = (struct.pack("<IIqq", 0x8fd4c4d8, 0, doc_id, doc_id * 7 + 1) + tl_bytes(b"") + struct.pack("<I", date)
                + tl_bytes(b"audio/mpeg") + struct.pack("<qi", size, 2) + attributes)
    media = struct.pack("<II", 0x52d8ccd9, 1) + document
    flags = (1 << 8) | (1 << 9)
    return (struct.pack("<IIIi", 0x7600b9d3, flags, 0, mid) + peer(PEER_ID) + peer(PEER_ID) + struct.pack("<i", date)
            + tl_bytes(b"") + media)


MUSIC = [("Divooneh (Shahrzad)", "Mohsen Chavoshi", 274, 4613734, "Divooneh.mp3"),
         ("Baroon Baroone", "Reza Sadeghi", 232, 4404019, "Baroon.mp3"),
         ("Gole Sangam", "Ali Zand Vakili", 298, 5872025, "Gole Sangam.mp3")]


def seed_music():
    tmp = tempfile.mkdtemp()
    local = pull_stopped_database(tmp, "seeding the music messages")
    now = int(time.time())
    with sqlite3.connect(local) as db:
        for i, (title, performer, duration, size, file_name) in enumerate(MUSIC):
            mid = 7001 + i
            data = tl_music_message(mid, now - 300 + i * 60, 5_000_000_000_000 + mid, title, performer, duration, size, file_name)
            db.execute("""INSERT OR REPLACE INTO messages_v2(mid, uid, read_state, send_state, date, data, out, ttl, media, imp,
                              mention, forwards, thread_reply_id, is_channel, reply_to_message_id, group_id, reply_to_story_id)
                          VALUES (?, ?, 1, 0, ?, ?, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0)""", (mid, PEER_ID, now - 300 + i * 60, data))
        columns = [r[1] for r in db.execute("PRAGMA table_info(dialogs)")]
        values = {c: 0 for c in columns}
        values.update({"did": PEER_ID, "date": now - 180, "last_mid": 7001 + len(MUSIC) - 1, "inbox_max": 7001 + len(MUSIC) - 1, "data": None})
        db.execute("INSERT OR REPLACE INTO dialogs(%s) VALUES (%s)" % (", ".join(columns), ", ".join("?" * len(columns))),
                   [values[c] for c in columns])
        db.commit()
        db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    log("music: %d music messages from the fixture peer, %d MB" % (len(MUSIC), os.path.getsize(local) // 1048576))
    replace_database(local, "seeding the music messages", lambda st: st[3] == len(MUSIC))
    shutil.rmtree(tmp, ignore_errors=True)


HOST_LOGCAT = os.path.join(OUT, "music_host_logcat.txt")


def run_raw(*cmd, timeout=30):
    """A host command's return code, stdout and stderr (adb() drops the code and stderr, so an empty answer from a
    device that is gone looks like an empty answer from one that is up)."""
    try:
        r = subprocess.run(list(cmd), capture_output=True, timeout=timeout)
        return r.returncode, r.stdout.decode(errors="replace").strip(), r.stderr.decode(errors="replace").strip()
    except Exception as e:  # noqa
        return -1, "", str(e)


def device_health(tag):
    """Diagnostics only: whether the emulator, its adb connection and Android itself are still there, and the
    runner's memory (the emulator process can be ended by the host, which leaves no trace on the device)."""
    state = run_raw("adb", "get-state")
    server = run_raw("adb", "shell", "pidof system_server")
    boot = run_raw("adb", "shell", "getprop sys.boot_completed")
    log("music health %s: get-state %s, system_server %r, boot_completed %r" % (tag, state, server[1], boot[1]))
    log("music health %s: host memory %s" % (tag, run_raw("free", "-m")[1].replace("\n", " / ")))
    log("music health %s: host disk %s; device data %s" % (tag, run_raw("df", "-h", "/", "/tmp", os.path.expanduser("~"))[1].replace("\n", " / "),
                                                           run_raw("adb", "shell", "df -h /data")[1].replace("\n", " / ")))
    log("music health %s: emulator processes %s" % (tag, run_raw("sh", "-c", "ps -eo pid,rss,etime,comm | grep -i -e qemu -e emulator | grep -v grep")[1].replace("\n", " / ")))
    return server[1]


def host_logcat_tail(lines=200):
    try:
        with open(HOST_LOGCAT, encoding="utf-8", errors="replace") as f:
            tail = f.readlines()[-lines:]
    except Exception as e:  # noqa
        tail = ["(no host logcat: %s)" % e]
    for line in tail:
        log("music logcat: %s" % line.rstrip()[:300])


def export_shot(name):
    """The screen as a small JPEG, base64 in the log between markers (PNG when Pillow is missing). None, with the
    device's state, when no image came: a step that saw nothing is not a result."""
    import base64
    import io
    from ui import shot
    labels = shot(name)
    rc, _, err = 0, "", ""
    try:
        r = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60)
        data, rc, err = r.stdout, r.returncode, r.stderr.decode(errors="replace").strip()
    except Exception as e:  # noqa
        data, rc, err = b"", -1, str(e)
    if not data:
        log("music: no image for %s (screencap exit %s, %r)" % (name, rc, err[:300]))
        device_health(name)
        host_logcat_tail()
        try:
            log("music: kernel messages on the runner: %s" % run_raw("sh", "-c", "sudo -n dmesg 2>&1 | grep -i -e oom -e killed -e qemu | tail -15")[1].replace("\n", " / "))
        except Exception:  # noqa
            pass
        return None
    kind = "png"
    try:
        from PIL import Image
        img = Image.open(io.BytesIO(data)).convert("RGB")
        img = img.resize((540, int(img.height * 540 / img.width)))
        buf = io.BytesIO()
        img.save(buf, "JPEG", quality=72)
        data = buf.getvalue()
        kind = "jpg"
    except Exception as e:  # noqa
        log("music: no Pillow (%s), raw PNG" % e)
    text = base64.b64encode(data).decode()
    print("MUSICSHOT-BEGIN %s %s %d" % (name, kind, len(text)), flush=True)
    for i in range(0, len(text), 3000):
        print("MUSICSHOT " + text[i:i + 3000], flush=True)
    print("MUSICSHOT-END %s" % name, flush=True)
    return labels


def music_ui():
    """Diagnostic screenshots of the music bubble and player (no verdict). Returns True only when every step gave an
    image, "not reached" when one did not."""
    log("music: starting; system_server %r" % device_health("before seeding"))
    seed_music()
    with open(HOST_LOGCAT, "w") as f:
        stream = subprocess.Popen(["adb", "logcat", "-v", "threadtime"], stdout=f, stderr=subprocess.STDOUT)
    try:
        return music_steps()
    finally:
        stream.terminate()


def music_steps():
    from ui import back, find, tap, tap_xy, wait, screen_size
    start()
    if not wait(r"^(Search Chats|Search|New Message)$", 90):
        log("music: the chat list did not come; process %r" % pid())
        export_shot("music_no_chat_list")
        for line in crashes()[:60]:
            log("music crash: %s" % line[:300])
        return None
    log("music: chat list on screen")
    if export_shot("music_dialogs") is None:
        return "not reached"
    w, h = screen_size()
    dialog = wait(r"Upgrade Fixture Peer", 3)
    if dialog:
        tap(dialog)
    else:
        # The dialog cell draws its name itself, so the dump may not list it: it is the only (first) row.
        log("music: no node for the fixture peer's dialog; tapping the first row")
        tap_xy(w // 2, int(h * 0.205))
    time.sleep(3)
    labels = export_shot("music_chat")
    if labels is None:
        return "not reached"
    log("music chat labels: %s" % labels[:30])
    song = find(r"Gole Sangam")
    if song:
        tap_xy(song.l + int(0.12 * (song.r - song.l)), song.t + int(0.3 * (song.b - song.t)))
    else:
        log("music: no node for the song; tapping where the last bubble's cover is")
        tap_xy(int(w * 0.12), int(h * 0.78))
    time.sleep(3)
    if export_shot("music_chat_playing") is None:
        return "not reached"
    bar = find(r"Gole Sangam|Ali Zand Vakili")
    top = [n for n in ([bar] if bar else []) if n.t < h * 0.3]
    if top:
        tap(top[0])
    else:
        tap_xy(w // 2, int(h * 0.135))
    time.sleep(3)
    labels = export_shot("music_player")
    if labels is None:
        return "not reached"
    log("music player labels: %s" % labels[:40])
    queue = find(r"^(Queue|صف پخش)$")
    if queue:
        tap(queue)
        time.sleep(2)
        if export_shot("music_queue_expanded") is None:
            return "not reached"
    back()
    time.sleep(1)
    back()
    return True

def main():
    variant, expect, apks = sys.argv[1], sys.argv[2], sys.argv[3:]
    ui_checks = os.environ.get("PARVA_UI_CHECKS") == variant
    online_after = variant in ("v2ray_online", "online")
    adb("wait-for-device")
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    shell("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; "
          "settings put global animator_duration_scale 0; settings put global anr_show_background 1")
    log("===== variant %s: %s =====" % (variant, " -> ".join(os.path.basename(os.path.dirname(a)) or a for a in apks)))

    # The installation users have: started online once, so tgnet makes and saves its permanent key.
    network(True)
    install(apks[0], clean=True)
    # Setup, not the gate: the key comes from a real server over the runner's network, so a slow first start is given
    # one more, longer try (logged).
    for attempt, online_wait in ((1, 30), (2, 90)):
        network(True)
        start()
        first = observe("setup_intro_online", 120)
        time.sleep(online_wait)
        shell("am force-stop %s" % PKG)
        log("tgnet.dat after the online intro: %s bytes" % tgnet_key())
        network(False)
        seed_account()
        start()
        signed = observe("setup_signed_in_offline", 90)
        if signed == "chat_list":
            break
        log("setup attempt %d: the seeded account did not reach the chat list on the old version (%s, intro %s)"
            % (attempt, signed, first))
    else:
        log("SETUP FAILED: the seeded account did not reach the chat list on the old version")
        sys.exit(2)
    seed_database()

    # The variant's saved state, set on the old version as a user would have it.
    if variant == "socks":
        edit_prefs("mainconfig.xml", {"proxy_enabled": True, "proxy_type": 0, "proxy_ip": "10.0.2.2", "proxy_port": 1080})
    elif variant in ("v2ray", "v2ray_online"):
        edit_prefs("mainconfig.xml", {"proxy_enabled": True, "proxy_type": 3, "proxy_ip": "www.speedtest.net",
                                      "proxy_port": 2053, "proxy_user": "SV1", "proxy_secret": VLESS})
    network(online_after)
    start()
    base = observe("old_version_with_%s" % variant, 120)
    if base != "chat_list" and not (variant == "online" and base == "login"):
        log("SETUP FAILED: the old version itself did not reach the chat list with %s (%s)" % (variant, base))
        sys.exit(2)
    shell("am force-stop %s" % PKG)
    storage_evidence("old_version_with_%s" % variant)
    database_state("before the upgrade")
    if variant == "engine":
        # As saved from the server config (the old version does not know the key, so it is set after its last run).
        edit_prefs("mainconfig.xml", {"android_mtproto_engine": True})
    log("tgnet.dat before the upgrade: %s bytes" % tgnet_key())

    results = []
    for i, apk in enumerate(apks[1:], 1):
        name = os.path.basename(os.path.dirname(apk)) or "apk%d" % i
        install(apk, clean=False)
        start()
        a = observe("%s_%s_first_start" % (variant, name), 150)
        shell("am force-stop %s" % PKG)
        storage_evidence("%s_%s_first_start" % (variant, name))
        database_state("after the first start of %s" % name)
        start()
        b = observe("%s_%s_after_full_stop" % (variant, name), 120)
        kept = database_after("%s_%s" % (variant, name)) if "chat_list" in (a, b) else None
        log("tgnet.dat after %s: %s bytes" % (name, tgnet_key()))
        results.append((name, a, b, kept))

    tabs = None
    if ui_checks and results[-1][1] == "chat_list" and results[-1][2] == "chat_list":
        tabs = advanced_tabs()
        try:
            log("music UI (diagnostic): %s" % music_ui())
        except (Exception, SystemExit) as e:  # noqa  diagnostic only (a seed that did not take included)
            log("music UI (diagnostic) stopped: %s" % e)

    log("\n===== RESULT variant %s =====" % variant)
    for name, a, b, kept in results:
        log("%s: first start %s, after a full stop %s, database %s" % (name, a, b, {True: "kept", False: "NOT KEPT", None: "-"}[kept]))
    if ui_checks:
        log("advanced tabs on %s: %s" % (results[-1][0], {True: "pass", False: "FAIL", None: "not reached (not a layout result)"}[tabs]))
        if tabs is False:
            sys.exit(1)
    if expect == "chat_list":
        name, a, b, kept = results[-1]
        # Online, a server that is reached drops the account it never authorized: the login screen there is the
        # server's answer, not the app's. Offline nothing can drop it.
        want = ("chat_list", "login") if online_after else ("chat_list",)
        if a not in want or b not in want or (a == "chat_list" or b == "chat_list") and not kept:
            log("REQUIRED: %s must reach the %s on both starts, with the database kept" % (name, " or ".join(want)))
            sys.exit(1)
    sys.exit(0)


if __name__ == "__main__":
    main()
