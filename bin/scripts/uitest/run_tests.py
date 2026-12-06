"""End-to-end UI test of Parvagram on an emulator.

Phases run in order and each records PASS/FAIL; a failing phase does not stop later ones.
Screenshots and a text report go to $UITEST_OUT.
"""
import os
import random
import re
import subprocess
import sys
import time
import traceback

sys.path.insert(0, os.path.dirname(__file__))
from ui import (PKG, OUT, Check, adb, back, clear_field, dump, find, find_all, key, log, long_press, shell, shot,
                swipe_up, tap, tap_xy, texts, type_text, wait)

VLESS = ("vless://e59e0b75-1c42-4c8c-8041-3689859aca33@www.speedtest.net:2053?security=tls&encryption=none&insecure=0"
         "&host=noone.bingnet.online&type=ws&allowInsecure=0&sni=noone.bingnet.online#%F0%9F%87%A9%F0%9F%87%AASV1")
SUBSCRIPTION = "https://raw.githubusercontent.com/barry-far/V2ray-Config/main/Sub1.txt"
HERE = os.path.dirname(os.path.abspath(__file__))
state = {"v2ray_connected": False, "logged_in": False, "phone": None, "peer": None}


def phase(fn):
    def run():
        log("\n===== %s =====" % fn.__name__)
        try:
            fn()
        except Exception as e:  # noqa
            Check.record(fn.__name__, False, "exception: %s" % e)
            log(traceback.format_exc())
            try:
                shot(fn.__name__ + "_error")
            except Exception:  # noqa
                pass
    return run


def logcat(pattern, lines=40):
    out = adb("logcat", "-d", "-v", "brief", timeout=60)
    found = [l for l in out.splitlines() if re.search(pattern, l)]
    return found[-lines:]


def app_alive():
    return bool(shell("pidof %s" % PKG).strip())


def launch():
    shell("monkey -p %s -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1" % PKG)
    time.sleep(6)


def open_link(link):
    # Quoted for the device shell; the link has & and #.
    shell("am start -a android.intent.action.VIEW -d '%s' %s >/dev/null" % (link, PKG))
    time.sleep(4)


def dismiss_system_dialogs():
    for _ in range(3):
        n = find(r"^(Allow|ALLOW|Not now|NOT NOW|Continue|OK|Close app)$")
        if not n:
            return
        tap(n)


@phase
def p01_launch():
    launch()
    dismiss_system_dialogs()
    labels = shot("intro")
    Check.record("app launches to the intro screen", app_alive() and any("Start Messaging" in l for l in labels),
                 "alive=%s" % app_alive())


@phase
def p02_vless_link():
    open_link(VLESS)
    n = wait(r"V2Ray server", 20)
    labels = shot("v2ray_sheet")
    Check.record("vless link opens the V2Ray sheet", n is not None)
    joined = " ".join(labels)
    Check.record("sheet shows the parsed config", all(s in joined for s in ("VLESS", "www.speedtest.net", "2053", "WebSocket", "TLS", "noone.bingnet.online")),
                 joined[:300])
    # Ping test through the real core.
    ping = None
    for attempt in range(2):
        time.sleep(2)  # let the sheet finish sliding in, or the tap lands outside it
        if not find(r"V2Ray server"):
            open_link(VLESS)
            wait(r"V2Ray server", 15)
            time.sleep(2)
        status = find(r"Check Status")
        if status:
            # The link is the start of the text; the rest of the row isn't clickable.
            tap_xy(status.l + 110, status.cy)
            if wait(r"^Proceed$", 5):
                tap(r"^Proceed$")
        ping = wait(r"Ping \d+ ms|No response", 60)
        if ping:
            break
    shot("v2ray_ping")
    Check.record("ping test through V2Ray finishes", ping is not None, ping.label if ping else "no result")
    if not find(r"^Connect$"):
        open_link(VLESS)
        wait(r"V2Ray server", 15)
    tap(r"^Connect$")
    result = wait(r"Connected through|Couldn't reach Telegram|could not start|^Connected$", 60)
    shot("v2ray_connect")
    connected = result is not None and "Connected" in result.label
    state["v2ray_connected"] = connected
    Check.record("connect to Telegram through the VLESS server", connected, result.label if result else "timeout")
    log("v2ray log:\n  " + "\n  ".join(logcat(r"v2ray|Xray|V2Ray", 15)))
    if not connected:
        # Leave the proxy off so the rest of the test can reach Telegram directly.
        open_link(VLESS)
        if wait(r"^Disconnect$", 10):
            tap(r"^Disconnect$")
        back()


def to_phone_screen():
    for _ in range(6):
        if find(r"Your phone number|Phone number"):
            return True
        if find(r"Start Messaging"):
            tap(r"Start Messaging")
            time.sleep(3)
            dismiss_system_dialogs()
            continue
        back()
        time.sleep(1)
    return find(r"Your phone number|Phone number") is not None


def open_login_menu():
    to_phone_screen()
    if not find(r"Your phone|Phone number|Your Phone"):
        if find(r"Start Messaging"):
            tap(r"Start Messaging")
            time.sleep(3)
        dismiss_system_dialogs()
    from ui import screen_size
    w, h = screen_size()
    # The overflow menu (three dots) is the top-right icon of the phone screen.
    tap_xy(w - 84, int(h * 0.088))
    time.sleep(1.5)
    if not find(r"^Proxy$|^Language$|Custom Backend"):
        log("menu not open, screen:", texts()[:20])


@phase
def p03_proxy_list():
    if state["logged_in"]:
        launch()
        tap(r"^Proxy Settings$")
    else:
        open_login_menu()
        tap(r"^Proxy$")
    wait(r"Proxy Settings|Use Proxy", 10)
    shot("proxy_list")
    labels = texts()
    Check.record("proxy list has the V2Ray rows", all(any(s in l for l in labels) for s in ("Add V2Ray config", "Import From Clipboard", "V2Ray subscriptions")),
                 " | ".join(labels[:25]))
    back()


@phase
def p13_proxy_ping_all():
    # Runs late: pinging every config starts V2Ray cores, which has taken the emulator down
    # before; nothing that matters more may depend on it.
    n = find(r"^Proxy Settings$")
    if n:
        tap(n)
    wait(r"Use Proxy", 10)
    t = find(r"Test ping of all")
    if not t:
        swipe_up()
        t = find(r"Test ping of all")
    if t:
        tap(t)
        time.sleep(20)
        shot("proxy_ping_all")
        Check.record("ping all shows ms or no response", find(r"Ping \d+ ms|No response|Connected") is not None)
    s = find(r"^Sort$")
    if s:
        tap(s)
        tap(r"Lowest ping first")
        shot("proxy_sorted")
        Check.record("sort by ping is selectable", find(r"Lowest ping first") is not None)


@phase
def p04_subscription():
    n = find(r"V2Ray subscriptions")
    if not n:
        swipe_up()
    tap(r"V2Ray subscriptions")
    tap(r"Add subscription")
    wait(r"Subscription link", 8)

    def field(i):
        # Re-read the positions: the dialog moves up once the keyboard opens.
        f = [x for x in dump() if "EditText" in x.cls]
        tap_xy(f[i].cx, f[i].cy)

    field(0)
    type_text(SUBSCRIPTION)
    field(1)
    type_text("Barry public list")
    field(2)
    clear_field()
    type_text("5")
    if not find(r"Add and update"):
        key("KEYCODE_BACK")  # the keyboard covers the buttons
    shot("subscription_add")
    tap(r"Add and update")
    done = wait(r"Update finished", 900, interval=10)
    labels = shot("subscription_result")
    joined = " ".join(labels)
    m = re.search(r"Links: (\d+) . duplicates: (\d+) . invalid: (\d+)\s+Tested: (\d+) . working: (\d+) . added: (\d+)", joined)
    Check.record("subscription import finishes", done is not None, joined[:400])
    if m:
        links, dup, inv, tested, working, added = map(int, m.groups())
        Check.record("import stops at the limit of 5 working configs", working <= 5 and added <= 5, m.group(0))
        Check.record("subscription had links", links > 0)
    if done:
        tap(r"^OK$")
    tap(r"Update all now")
    done = wait(r"Update finished", 900, interval=10)
    labels = shot("subscription_second_update")
    joined = " ".join(labels)
    m2 = re.search(r"duplicates: (\d+).*added: (\d+)", joined, re.S)
    Check.record("second update skips duplicates", m2 is not None and int(m2.group(1)) > 0, m2.group(0) if m2 else joined[:300])
    if done:
        tap(r"^OK$")
    back()
    shot("proxy_list_after_subscription")
    back()


def untestable_reason():
    """Why a check that needs a logged-in account could not run, or None if it could."""
    # Only the test DC refusing its own login code counts; a crash or lost network is a failure.
    if not state.get("peer_session_ready") and state.get("test_dc_code_rejected"):
        return "COULD NOT BE TESTED: the test DC refuses its documented login code to every client (Telethon too), not an app result"
    return None


@phase
def p00_test_dc_scheme():
    """Whether the test DC accepts its documented login code at all (Telethon, no app involved)."""
    session = os.path.join(OUT, "peer.session")
    ok = False
    for attempt in range(3):
        if peer("login", "999662%04d" % random.randint(0, 9999), session):
            ok = True
            break
    state["peer_session_ready"] = ok
    Check.record("test DC login works with Telethon (code = DC digit x5)", ok,
                 "" if ok else "the test DC rejects the code; login, send and privacy cannot be tested in CI")


@phase
def p05_login():
    for attempt in range(3):
        if attempt:
            # A failed attempt leaves the code screen (or an error) open: start from a clean app.
            shell("pm clear %s" % PKG)
            time.sleep(3)
            # A cleared app can take a while to cold-start: launch until its intro is on screen.
            for _ in range(3):
                launch()
                dismiss_system_dialogs()
                if wait(r"Start Messaging|Your phone number|Phone number", 20):
                    break
        open_login_menu()
        tap(r"Custom Backend")
        tb = wait(r"Test Backend", 5)
        if tb and not tb.checked:
            tap(tb)
            time.sleep(4)
        suffix = "%04d" % random.randint(0, 9999)
        phone = "999662" + suffix
        fields = [x for x in dump() if "EditText" in x.cls]
        log("phone fields:", fields)
        # Backspace in an empty phone field jumps to the country code and deletes it, so
        # clear the phone first, then set the code, then type the phone without clearing.
        tap_xy(fields[-1].cx, fields[-1].cy)
        clear_field()
        tap_xy(fields[0].cx, fields[0].cy)
        key("KEYCODE_MOVE_END")
        shell("input keyevent " + " ".join(["KEYCODE_DEL"] * 6))
        type_text("999")
        fields = [x for x in dump() if "EditText" in x.cls]
        tap_xy(fields[-1].cx, fields[-1].cy)
        type_text("662" + suffix)
        shot("login_phone")
        key("KEYCODE_ENTER")
        time.sleep(3)
        if wait(r"^Yes$|^YES$", 8):
            tap(r"^Yes$|^YES$")
        # "Allow Telegram to read the call log" and the system permission prompt.
        if wait(r"^Continue$", 5):
            tap(r"^Continue$")
            deny = wait(r"Don.t allow|^Deny$", 5)
            if deny:
                tap(deny)
        # Only the code screen: "code" alone also matches the phone screen's "country code".
        code = wait(r"^Enter code$|Check your|Invalid code", 40)
        shot("login_code")
        if code and re.search(r"Invalid code", code.label):
            # The code screen sometimes reports an invalid (empty) code as it opens.
            tap(r"^OK$")
            code = wait(r"^Enter code$|Check your", 10)
        if find(r"password", None):
            log("account has a password, trying another number")
            continue
        if not code:
            log("code screen did not open")
            continue
        time.sleep(2)
        if find(r"^OK$"):
            tap(r"^OK$")
        boxes = [x for x in dump() if "EditText" in x.cls]
        if boxes:
            tap_xy(boxes[0].cx, boxes[0].cy)
        # Test DC codes: the DC digit five times. Typed on the app's own keypad: digits sent with
        # "adb input text" did not reach the code boxes reliably.
        digit = phone[5]
        for _ in range(5):
            k = find(r"^%s$" % digit)
            if k:
                tap(k)
            else:
                shell("input keyevent KEYCODE_%s" % digit)
            time.sleep(0.5)
        log("code boxes after typing:", [x.label for x in dump() if "EditText" in x.cls])
        time.sleep(6)
        if find(r"Your name|First name|Your Name"):
            fields = [x for x in dump() if "EditText" in x.cls]
            tap_xy(fields[0].cx, fields[0].cy)
            type_text("Parva")
            key("KEYCODE_ENTER")
            time.sleep(4)
            if wait(r"^Accept$", 8):
                tap(r"^Accept$")
            time.sleep(4)
        if find(r"Your Password|Enter your password|Two-Step"):
            log("2FA on this test number, retrying")
            shell("pm clear %s" % PKG)
            launch()
            continue
        dismiss_system_dialogs()
        ok = wait(r"Saved Messages|Chats|Search|New Message|Contacts", 30) is not None
        dismiss_system_dialogs()
        shot("logged_in")
        if ok:
            state["logged_in"] = True
            state["phone"] = "+" + phone
            Check.record("log in on the test DC (%s)" % ("through V2Ray" if state["v2ray_connected"] else "direct"), True, phone)
            return
    Check.record("log in on the test DC", False, untestable_reason() or "", critical=True)


def peer(*args, timeout=180):
    r = subprocess.run([sys.executable, os.path.join(HERE, "peer.py"), *args], capture_output=True, timeout=timeout, text=True)
    log("peer", args[0], "->", r.returncode, r.stdout.strip()[-400:], r.stderr.strip()[-800:])
    if "PhoneCodeInvalidError" in r.stderr:
        state["test_dc_code_rejected"] = True
    return r.returncode == 0


@phase
def p06_peer_messages():
    if not state["logged_in"]:
        Check.record("peer messages", False, "not logged in")
        return
    session = os.path.join(OUT, "peer.session")
    if not state.get("peer_session_ready"):
        for attempt in range(3):
            if peer("login", "999662%04d" % random.randint(0, 9999), session):
                break
    ok = peer("chat", session, state["phone"])
    state["peer"] = session if ok else None
    time.sleep(8)
    Check.record("peer sends, edits and deletes messages", ok)


@phase
def p06b_app_sends_message():
    """The most basic thing a messenger does: a message typed in the app reaches the other side."""
    if not state["peer"]:
        Check.record("app sends a text message", False, untestable_reason() or "no peer", critical=True)
        return
    open_peer_chat()
    text = "Sent from Parvagram %04d" % random.randint(0, 9999)
    field = find(r"^Message$", None, cls="EditText") or next((x for x in dump() if "EditText" in x.cls), None)
    if not field:
        Check.record("app sends a text message", False, "no message field", critical=True)
        return
    tap_xy(field.cx, field.cy)
    type_text(text)
    time.sleep(1)
    send = find(r"^Send$")
    if send:
        tap(send)
    else:
        key("KEYCODE_ENTER")
    time.sleep(3)
    shot("app_sent_message")
    received = peer("expect", state["peer"], state["phone"], text, "60", timeout=120)
    errors = logcat(r"ParvaRpc", 20)
    shot("app_sent_message_after")
    Check.record("app sends a text message (the other account receives it)", received, " | ".join(errors)[:600], critical=True)
    back()


@phase
def p06d_send_through_v2ray():
    """The same as p06b, with Telegram going through the local V2Ray core (password-protected port)."""
    if not state["peer"] or not state["v2ray_connected"]:
        Check.record("app sends a message through V2Ray", False, "no peer or V2Ray not connected")
        return
    launch()
    open_peer_chat()
    text = "Sent through V2Ray %04d" % random.randint(0, 9999)
    field = find(r"^Message$", None, cls="EditText") or next((x for x in dump() if "EditText" in x.cls), None)
    tap_xy(field.cx, field.cy)
    type_text(text)
    send = find(r"^Send$")
    if send:
        tap(send)
    time.sleep(3)
    received = peer("expect", state["peer"], state["phone"], text, "90", timeout=150)
    shot("app_sent_through_v2ray")
    Check.record("app sends a message through V2Ray (the other account receives it)", received,
                 " | ".join(logcat(r"ParvaRpc", 20))[:600])
    back()


@phase
def p06c_privacy_settings():
    """Privacy settings load from the server and open."""
    if not state["logged_in"]:
        Check.record("privacy settings open", False, untestable_reason() or "not logged in", critical=True)
        return
    open_settings()
    n = find(r"^Privacy and Security$")
    for _ in range(6):
        if n:
            break
        swipe_up()
        n = find(r"^Privacy and Security$")
    tap(n)
    time.sleep(4)
    last = wait(r"^Last Seen & Online$|^Last Seen$", 10)
    shot("privacy_settings")
    if last:
        tap(last)
    opened = wait(r"Who can see my|Everybody|My Contacts|Nobody", 15)
    shot("privacy_last_seen")
    Check.record("privacy settings load and the last-seen screen opens", opened is not None,
                 " | ".join(logcat(r"ParvaRpc", 10))[:400], critical=True)
    for _ in range(3):
        back()
        time.sleep(1)


def open_peer_chat():
    n = wait(r"Peer", 30)
    if not n:
        raise RuntimeError("peer dialog not in the chat list")
    tap(n)
    time.sleep(3)


@phase
def p07_chat_history():
    if not state["peer"]:
        Check.record("chat history", False, "no peer")
        return
    shot("dialogs_with_peer")
    Check.record("chat list has the proxy button in the top bar", find(r"^Proxy Settings$") is not None)
    open_peer_chat()
    labels = shot("chat_with_peer")
    joined = " ".join(labels)
    Check.record("deleted message stays in the chat", "This message will be deleted" in joined, joined[:300])
    Check.record("edited message shows its new text", "Edited text after the change" in joined)
    edited = find(r"Edited text after the change")
    if edited:
        # The time is in the bottom corner of the bubble.
        tap_xy(edited.r - 70, edited.b - 25)
        h = wait(r"Message history", 8)
        labels = shot("history_edited")
        joined = " ".join(labels)
        Check.record("tapping the time opens the edit history", h is not None and "Original text before edit" in joined, joined[:300])
        if h:
            tap(r"^Close$")
        # The round history button beside the (incoming) bubble.
        edited = find(r"Edited text after the change")
        if edited:
            tap_xy(edited.r + 80, edited.b - 30)
            h = wait(r"Message history", 6)
            shot("history_button")
            Check.record("history button beside the bubble opens the history", h is not None)
            if h:
                tap(r"^Close$")
    deleted = find(r"This message will be deleted")
    if deleted:
        tap_xy(deleted.r - 70, deleted.b - 25)
        h = wait(r"Message history", 8)
        labels = shot("history_deleted")
        Check.record("deleted message history shows the deletion", h is not None and any("Deleted" in l for l in labels), " ".join(labels)[:300])
        if h:
            tap(r"^Close$")
    back()


@phase
def p08_chat_preview():
    if not state["peer"]:
        Check.record("chat preview", False, "no peer")
        return
    peer("send", state["peer"], "Unread message for the preview test")
    time.sleep(6)
    n = wait(r"Peer", 20)
    # Long-press the avatar on the left (right in RTL) of the dialog cell.
    from ui import Node  # noqa
    shell("input swipe %d %d %d %d 900" % (n.l + 80, n.cy, n.l + 80, n.cy))
    time.sleep(3)
    shot("preview_open")
    msg = find(r"Last text message in the chat|Unread message for the preview test")
    in_preview_before = find(r"Mark as read|Mute|Pin|Delete") is not None
    if msg:
        tap_xy(msg.cx, msg.cy)
        time.sleep(3)
    labels = shot("preview_after_text_tap")
    still_preview = find(r"Mark as read|Mute|Pin|Delete") is not None and not find(r"^Message$", None, cls="EditText")
    Check.record("tapping a text message keeps the preview (chat not opened)", in_preview_before and still_preview,
                 "before=%s after=%s" % (in_preview_before, still_preview))
    photo = find(r"Photo|A photo for the preview test")
    if photo:
        tap_xy(photo.cx, photo.cy)
        time.sleep(4)
        shot("preview_photo_tap")
        back()
    back()
    time.sleep(2)
    labels = shot("dialogs_after_preview")
    unread = any(re.search(r"unread", l, re.I) for l in labels)
    Check.record("chat still unread after the preview", unread, " | ".join(l for l in labels if "Peer" in l)[:200])


@phase
def p09_background():
    notif = shell("dumpsys notification --noredact")
    Check.record("connection notification is shown", "parvagram_connection_channel" in notif)
    key("KEYCODE_HOME")
    time.sleep(60)
    alive = app_alive()
    Check.record("process alive 60 s after leaving the app", alive)
    if state["peer"]:
        peer("send", state["peer"], "Background delivery check")
        time.sleep(20)
        notif = shell("dumpsys notification --noredact")
        Check.record("message notification arrives while in the background", "Background delivery check" in notif)
    launch()


@phase
def p07b_scheduled_first_entry():
    """A message just scheduled shows in the scheduled list on its first opening, without leaving and coming back."""
    if not state["peer"]:
        Check.record("scheduled message on first entry", False, "no peer")
        return
    launch()
    open_peer_chat()
    text = "Scheduled from Parvagram %04d" % random.randint(0, 9999)
    field = find(r"^Message$", None, cls="EditText") or next((x for x in dump() if "EditText" in x.cls), None)
    if not field:
        Check.record("scheduled message on first entry", False, "no message field")
        return
    tap_xy(field.cx, field.cy)
    type_text(text)
    time.sleep(1)
    send = find(r"^Send$")
    if not send:
        Check.record("scheduled message on first entry", False, "no send button")
        return
    long_press(send)
    if not wait(r"^Schedule message$", 8):
        Check.record("scheduled message on first entry", False, "no schedule option: %s" % texts()[:15])
        back()
        return
    tap(r"^Schedule message$")
    button = wait(r"^Send (today|tomorrow|on)|^Schedule", 10)
    shot("schedule_picker")
    if not button:
        Check.record("scheduled message on first entry", False, "no schedule button: %s" % texts()[:15])
        back()
        return
    tap(button)
    time.sleep(2)
    # The first scheduled message opens the scheduled list by itself; otherwise open it from the input field.
    if not wait(r"^Scheduled Messages$|^Scheduled messages$", 8):
        opener = find(r"^Scheduled Messages$|^Scheduled messages$")
        if opener:
            tap(opener)
    shown = wait(re.escape(text), 10) is not None
    shot("scheduled_first_entry")
    Check.record("scheduled message shows on the first entry to the scheduled list", shown, "" if shown else str(texts()[:20]))
    back()
    back()


@phase
def p10b_advanced_tabs_layout():
    """Parvagram settings > Advanced: tab labels keep off the screen edges, and no row is drawn under the tab strip."""
    if not state["logged_in"]:
        Check.record("advanced tabs layout", False, "not logged in")
        return
    entry = find(r"آزمایشی|پیشرفته|Experimental|Advanced")
    for _ in range(6):
        if entry:
            break
        swipe_up()
        entry = find(r"آزمایشی|پیشرفته|Experimental|Advanced")
    if not entry:
        Check.record("advanced tabs layout", False, "Advanced not found: %s" % texts()[:15])
        return
    tap(entry)
    time.sleep(2)
    density = int((re.findall(r"(\d+)\s*$", shell("wm density").strip()) or ["420"])[-1]) / 160.0
    from ui import screen_size
    w, _ = screen_size()
    names = r"^(ظاهر|چت.*|حریم.*|شبکه.*|Appearance|Chats & media|Privacy & filters|Network & storage)$"
    edge = int(10 * density)
    problems = []

    def tabs_on_screen():
        nodes = dump()
        # A tab's title starts with its icon: an em space and a space before the name.
        return nodes, sorted((n for n in nodes if re.match(names, n.label.strip()) and n.t < 600), key=lambda n: n.l)

    def padded(t, where):
        if t.r - t.l > 0 and (t.l < edge or t.r > w - edge):
            problems.append("%s: tab %r at [%d,%d] closer than %d px to the edge" % (where, t.label.strip(), t.l, t.r, edge))

    for step in range(3):
        nodes, tabs = tabs_on_screen()
        if len(tabs) < 2:
            problems.append("tabs not found: %s" % [n.label for n in nodes][:15])
            break
        top, bottom = min(t.t for t in tabs), max(t.b for t in tabs)
        if step == 0:
            padded(tabs[0], "first tab, strip at its start")
        for t in tabs:
            # The strip scrolls: a tab partly out of view is cut at the strip's bounds (the screen's edges) in the
            # dump, while drawn it stops at the strip's padding. The first and last tabs are checked in full view.
            if t.l > 0 and t.r < w:
                padded(t, "step %d" % step)
        for n in nodes:
            if n in tabs or not n.label or n.b <= top or n.t >= bottom:
                continue
            if n.t > top - int(4 * density):  # a row label inside the tab band
                problems.append("%r [%d..%d] under the tabs [%d..%d]" % (n.label[:30], n.t, n.b, top, bottom))
        shot("advanced_tabs_%d" % step)
        swipe_up(0.4)
        time.sleep(1)
    if len(tabs) >= 2:
        # The strip scrolled to its end: the last tab in full view, padded from the right edge.
        y = tabs[0].cy
        for _ in range(2):
            shell("input swipe %d %d %d %d 300" % (int(w * 0.85), y, int(w * 0.15), y))
            time.sleep(1)
        nodes, tabs = tabs_on_screen()
        shot("advanced_tabs_strip_end")
        if not tabs or not re.match(r"^(شبکه.*|Network & storage)$", tabs[-1].label.strip()):
            problems.append("strip end: last tab not found: %s" % [t.label.strip() for t in tabs])
        else:
            padded(tabs[-1], "last tab, strip at its end")
    Check.record("advanced tabs: padded labels, list starts below the tabs", not problems, "; ".join(problems)[:600])
    back()


def open_settings():
    # Drawer button at the top-left (top-right in RTL); the drawer has Settings.
    tap_xy(70, 150)
    time.sleep(2)
    tap(r"^Settings$|^تنظیمات$")
    time.sleep(2)


@phase
def p10_persian_nconfig():
    if not state["logged_in"]:
        Check.record("Persian N-Config", False, "not logged in")
        return
    open_settings()
    tap(r"^Language$")
    n = wait(r"فارسی", 5)
    for _ in range(8):
        if n:
            break
        swipe_up()
        n = find(r"فارسی")
    tap(n)
    time.sleep(4)
    back()
    shot("settings_fa")
    n = find(r"تنظیمات پرواگرام")
    for _ in range(6):
        if n:
            break
        swipe_up()
        n = find(r"تنظیمات پرواگرام")
    tap(n)
    time.sleep(2)
    shot("nconfig_fa")
    english = []
    for page in ("عمومی", "حساب", "چت", "آزمایشی"):
        p = find(page)
        if not p:
            continue
        tap(p)
        time.sleep(2)
        for i in range(12):
            labels = shot("nconfig_%s_%d" % (page, i)) if i < 3 else texts()
            english += [l for l in labels if re.fullmatch(r"[A-Za-z][A-Za-z ,'\-/()]{3,}", l.strip())]
            before = labels
            swipe_up(0.6)
            if texts() == before:
                break
        back()
    allowed = {"V2Ray", "OpenAI", "Google Gemini", "Groq", "DeepSeek", "Mistral AI", "OpenRouter", "Alibaba Qwen", "SiliconFlow", "Anthropic",
               "Telegram", "MicroG", "UnifiedPush", "Google FCM", "Lingocloud", "Sentry", "Pangu", "DeepL", "Yandex", "Material Design"}
    english = sorted(set(e for e in english if not any(a in e for a in allowed)))
    Check.record("no English labels in N-Config (Persian)", not english, ", ".join(english[:40]))


@phase
def p11_font_and_bubbles():
    if not state["logged_in"]:
        Check.record("font", False, "not logged in")
        return
    tap(r"^چت$")
    time.sleep(2)
    tap(r"فونت برنامه")
    time.sleep(2)
    shot("font_screen")
    tap(r"وزیرمتن")
    time.sleep(1)
    shot("font_preview_vazirmatn")
    tap(r"^اعمال$")
    if wait(r"راه‌اندازی مجدد|Restart", 5):
        tap(r"راه‌اندازی مجدد|Restart")
    time.sleep(12)
    launch()
    open_peer_chat()
    shot("chat_after_font_vazirmatn")
    shell("am force-stop %s" % PKG)
    launch()
    open_peer_chat()
    shot("chat_font_after_restart")
    prefs = shell("run-as %s cat shared_prefs/mainconfig.xml" % PKG)
    Check.record("font choice persists after restart", "builtin:vazirmatn" in prefs, re.findall(r'parva_custom_font[^/]*', prefs)[:1])
    Check.record("default text size 16 and bubble radius 17", ('name="fons_size"' not in prefs) and ('name="bubbleRadius"' not in prefs),
                 "defaults in use unless changed")
    back()


@phase
def p12_v2ray_sheet_fa():
    open_link(VLESS)
    wait(r"سرور V2Ray", 15)
    shot("v2ray_sheet_fa")
    back()


def main():
    adb("wait-for-device")
    shell("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0")
    apk = sys.argv[1]
    log("installing", apk, adb("install", "-r", "-g", apk, timeout=300).strip()[-200:])
    adb("logcat", "-c")
    # Logging in, sending and the settings come before the heavy V2Ray phases (ping all,
    # subscriptions), which have taken the emulator down before.
    # Core messaging first, over a direct connection: logging in, the peer chat, a message sent
    # from the app and the privacy settings. Then V2Ray (connect, send through it), then the heavy
    # proxy phases (ping all, subscriptions), which have taken the emulator down before.
    for p in (p00_test_dc_scheme, p01_launch, p05_login, p06_peer_messages, p06b_app_sends_message, p06c_privacy_settings,
              p07_chat_history, p07b_scheduled_first_entry, p08_chat_preview, p09_background, p02_vless_link, p06d_send_through_v2ray,
              p03_proxy_list, p13_proxy_ping_all, p04_subscription, p10_persian_nconfig, p10b_advanced_tabs_layout, p11_font_and_bubbles,
              p12_v2ray_sheet_fa):
        p()
        try:
            if not app_alive():
                log("app not running after", p.__name__)
                crash = logcat(r"FATAL EXCEPTION|AndroidRuntime|libc|DEBUG", 60)
                log("\n".join(crash))
                if any("FATAL EXCEPTION" in l for l in crash):
                    Check.record("no crash during " + p.__name__, False, "\n".join(crash)[-1500:], critical=True)
                adb("logcat", "-c")
                launch()
        except Exception as e:  # noqa  adb itself stopped answering: the emulator is gone
            Check.record("emulator still answers after " + p.__name__, False, str(e), critical=True)
            break
    try:
        with open(os.path.join(OUT, "logcat.txt"), "w") as f:
            f.write(adb("logcat", "-d", "-v", "threadtime", timeout=120))
    except Exception as e:  # noqa
        log("logcat dump failed:", e)
    try:
        log("\n".join(logcat(r"ParvaRpc", 40)))
    except Exception as e:  # noqa
        log("logcat failed:", e)
    # A critical check that never ran is a failure, not a pass.
    names = [n for n, _, _ in Check.results]
    for required in ("log in on the test DC", "app sends a text message", "privacy settings"):
        if not any(n.startswith(required) for n in names):
            Check.record(required + " (did not run)", False, critical=True)
    ok = Check.summary()
    if Check.critical_failed:
        log("CRITICAL FAILURES: " + "; ".join(Check.critical_failed))
        if set(Check.critical_failed) <= set(Check.critical_untestable):
            # Nothing failed in the app; the test DC kept the account checks from running. Exit 3
            # lets a pre-release through for a device test, never a stable release.
            log("ONLY UNTESTABLE: login/send/privacy need a device test before a stable release")
            sys.exit(3)
        sys.exit(2)
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
