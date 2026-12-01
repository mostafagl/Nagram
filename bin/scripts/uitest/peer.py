"""Second Telegram account on the test DC, used to message the app under test.

Usage:
  peer.py login <phone> <session-file>
  peer.py chat <session-file> <app-phone>      # text, edit, delete, photo
  peer.py send <session-file> <app-phone> <text>
"""
import asyncio
import struct
import sys
import zlib

from telethon import TelegramClient, errors
from telethon.sessions import StringSession
from telethon.tl.functions.contacts import ImportContactsRequest
from telethon.tl.types import InputPhoneContact

# The app's own api credentials (BuildVars); the test DC accepts them.
API_ID = 4
API_HASH = "014b35b6184100b085b0d0572f9b5103"
TEST_DC = (2, "149.154.167.40", 80)
# Telegram X's public api credentials (BuildVars.TGX_APP_ID), to tell an api_id restriction
# on the test DC apart from a changed code scheme.
ALT_API = (21724, "3e0cb5efcd52300aec5994fdfc5bdc16")


def client_for(session=""):
    client = TelegramClient(StringSession(session), API_ID, API_HASH)
    if not session:
        # A saved session keeps the test DC it logged in on.
        client.session.set_dc(*TEST_DC)
    return client


# Test DC addresses by number: a 99966X number lives on test DC X.
TEST_DCS = {1: "149.154.175.10", 2: "149.154.167.40", 3: "149.154.175.117"}


async def login(phone, session_file):
    attempts = [(phone, API_ID, API_HASH), (phone, ) + ALT_API]
    for dc in (1, 3):
        attempts.append((phone[:5] + str(dc) + phone[6:], API_ID, API_HASH))
    for number, api_id, api_hash in attempts:
        try:
            await login_with(number, session_file, api_id, api_hash)
            return
        except SystemExit as e:
            print("dc", number[5], "api_id", api_id, "->", e, flush=True)
        except errors.RPCError as e:
            print("dc", number[5], "api_id", api_id, "->", type(e).__name__, e, flush=True)
    raise SystemExit("test DC login failed on every DC and api_id")


async def login_with(phone, session_file, api_id, api_hash):
    client = TelegramClient(StringSession(""), api_id, api_hash)
    dc = int(phone[5])
    client.session.set_dc(dc, TEST_DCS[dc], 80)
    await client.connect()
    sent = await client.send_code_request(phone)
    # Log what the test DC actually sent (type and length): the documented scheme is the DC
    # digit repeated, but the length follows the sent code type, so try that length first.
    length = getattr(sent.type, "length", 0) or 5
    print("sent code:", type(sent.type).__name__, "length", getattr(sent.type, "length", None),
          "next", type(sent.next_type).__name__ if sent.next_type else None, flush=True)
    candidates = []
    for n in (length, 5, 6):
        if phone[5] * n not in candidates:
            candidates.append(phone[5] * n)
    signed = False
    for code in candidates:
        try:
            await client.sign_in(phone, code=code, phone_code_hash=sent.phone_code_hash)
            signed = True
        except errors.PhoneNumberUnoccupiedError:
            await client.sign_up(code=code, first_name="Peer", last_name="Tester",
                                 phone_code_hash=sent.phone_code_hash)
            signed = True
        except errors.PhoneCodeInvalidError:
            print("code of length", len(code), "rejected", flush=True)
            continue
        print("signed in with a code of length", len(code), flush=True)
        break
    if not signed:
        await client.disconnect()
        raise SystemExit("test DC rejected every code candidate")
    print("signed in with api_id", api_id, flush=True)
    me = await client.get_me()
    with open(session_file, "w") as f:
        f.write(client.session.save())
    print("peer logged in as", me.id, me.first_name)
    await client.disconnect()


async def target(client, app_phone):
    res = await client(ImportContactsRequest([InputPhoneContact(client_id=0, phone=app_phone, first_name="Parva", last_name="App")]))
    if not res.users:
        raise SystemExit("app account not found by phone " + app_phone)
    return res.users[0]


def png(width=320, height=200):
    rows = b"".join(b"\x00" + b"".join(bytes((x * 255 // width, y * 255 // height, 160)) for x in range(width))
                    for y in range(height))

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b""))


async def chat(session_file, app_phone):
    client = client_for(open(session_file).read().strip())
    await client.connect()
    user = await target(client, app_phone)
    await client.send_message(user, "Hello from the test peer")
    await asyncio.sleep(2)
    msg = await client.send_message(user, "Original text before edit")
    await asyncio.sleep(4)
    await client.edit_message(user, msg, "Edited text after the change")
    await asyncio.sleep(2)
    doomed = await client.send_message(user, "This message will be deleted")
    await asyncio.sleep(5)
    await client.delete_messages(user, [doomed.id], revoke=True)
    await asyncio.sleep(2)
    with open("/tmp/peer.png", "wb") as f:
        f.write(png())
    await client.send_file(user, "/tmp/peer.png", caption="A photo for the preview test")
    await client.send_message(user, "Last text message in the chat")
    print("peer chat sent: edit id", msg.id, "deleted id", doomed.id)
    await client.disconnect()


async def send(session_file, app_phone, text):
    client = client_for(open(session_file).read().strip())
    await client.connect()
    user = await target(client, app_phone)
    await client.send_message(user, text)
    print("peer sent:", text)
    await client.disconnect()


async def expect(session_file, app_phone, text, seconds):
    """Waits until the app's account has sent a message containing text; exit 1 if it never comes."""
    client = client_for(open(session_file).read().strip())
    await client.connect()
    user = await target(client, app_phone)
    for _ in range(int(seconds) // 3):
        async for m in client.iter_messages(user, limit=10):
            if m.out is False and m.message and text in m.message:
                print("peer received:", m.message)
                await client.disconnect()
                return
        await asyncio.sleep(3)
    print("peer never received:", text)
    await client.disconnect()
    sys.exit(1)


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "login":
        asyncio.run(login(sys.argv[2], sys.argv[3]))
    elif cmd == "chat":
        asyncio.run(chat(sys.argv[2], sys.argv[3]))
    elif cmd == "send":
        asyncio.run(send(sys.argv[2], sys.argv[3], sys.argv[4]))
    elif cmd == "expect":
        asyncio.run(expect(sys.argv[2], sys.argv[3], sys.argv[4], sys.argv[5] if len(sys.argv) > 5 else 60))
