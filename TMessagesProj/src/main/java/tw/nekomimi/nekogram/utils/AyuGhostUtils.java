package tw.nekomimi.nekogram.utils;
import org.telegram.tgnet.TLRPC;
import tw.nekomimi.nekogram.NekoConfig;

public class AyuGhostUtils {
    private static class AyuStateVariable {
        private final Object sync = new Object();
        public boolean val;
        public int resetAfter;

        public boolean peek() {
            synchronized (sync) {
                return val;
            }
        }

        public void set(boolean value, int count) {
            synchronized (sync) {
                val = value && (count == -1 || count > 0);
                resetAfter = count;
            }
        }

        public boolean process() {
            synchronized (sync) {
                if (resetAfter == -1) {
                    return val;
                }

                resetAfter -= 1;
                boolean currentVal = val;

                if (resetAfter == 0) {
                    val = false;
                }

                return currentVal;
            }
        }
    }

    private static final AyuStateVariable allowReadPacket = new AyuStateVariable();

    public static void setAllowReadPacket(boolean val, int resetAfter) {
        allowReadPacket.set(val, resetAfter);
    }

    /** For UI/storage guards. Only the actual receipt transport consumes a permit. */
    public static boolean canSendReadPacket() {
        return NekoConfig.sendReadMessagePackets || allowReadPacket.peek();
    }

    public static boolean getAllowReadPacket() {
        return NekoConfig.sendReadMessagePackets || allowReadPacket.process();
    }

    private static final AyuStateVariable automaticallyScheduled = new AyuStateVariable();

    /** Whether the message just sent was scheduled by ghost mode (so the scheduled list isn't opened). */
    public static boolean getAutomaticallyScheduled() {
        return automaticallyScheduled.process();
    }

    /**
     * With "send as scheduled" on, a message is scheduled a few seconds ahead instead of sent
     * right away: the server then delivers it without marking the sender online. Telegram sends
     * anything scheduled less than 10 seconds ahead immediately, so the margin is a bit larger.
     */
    public static int applyScheduledSend(int account, long peer, int scheduleDate, boolean media) {
        if (!NekoConfig.useScheduledMessages || scheduleDate != 0 || peer == 0 || org.telegram.messenger.DialogObject.isEncryptedDialog(peer)) {
            return scheduleDate;
        }
        if (peer == org.telegram.messenger.UserConfig.getInstance(account).getClientUserId()) {
            return scheduleDate;
        }
        automaticallyScheduled.val = true;
        automaticallyScheduled.resetAfter = 1;
        return org.telegram.tgnet.ConnectionsManager.getInstance(account).getCurrentTime() + (media ? 26 : 11);
    }

    /**
     * Requests that tell others a message was read: chats, channels, secret chats, voice/round
     * "listened", forum topics and channel comments ({@code readDiscussion}) and channel direct
     * messages ({@code readSavedHistory}). Ghost mode drops these unless a permit allows one.
     */
    public static boolean isReadReceipt(org.telegram.tgnet.TLObject object) {
        return object instanceof TLRPC.TL_messages_readHistory
                || object instanceof TLRPC.TL_messages_readMessageContents
                || object instanceof TLRPC.TL_channels_readHistory
                || object instanceof TLRPC.TL_channels_readMessageContents
                || object instanceof TLRPC.TL_messages_readEncryptedHistory
                || object instanceof TLRPC.TL_messages_readDiscussion
                || object instanceof TLRPC.TL_messages_readSavedHistory;
    }

    /**
     * Actions after which the server shows the user online: sending, forwarding, sending an
     * inline bot result and reacting. "Go offline after online" follows each of them with
     * {@code account.updateStatus(offline)}.
     */
    public static boolean isOnlineAction(org.telegram.tgnet.TLObject object) {
        return object instanceof TLRPC.TL_messages_sendMessage
                || object instanceof TLRPC.TL_messages_sendMedia
                || object instanceof TLRPC.TL_messages_sendMultiMedia
                || object instanceof TLRPC.TL_messages_forwardMessages
                || object instanceof TLRPC.TL_messages_sendInlineBotResult
                || object instanceof TLRPC.TL_messages_sendReaction;
    }

    private static final java.util.Set<org.telegram.tgnet.TLObject> allowedOnce =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Lets exactly this request object through the ghost filter once. */
    public static void allowOnce(org.telegram.tgnet.TLObject request) {
        synchronized (allowedOnce) {
            allowedOnce.add(request);
        }
    }

    public static boolean consumeAllowedOnce(org.telegram.tgnet.TLObject request) {
        synchronized (allowedOnce) {
            return allowedOnce.remove(request);
        }
    }

    /**
     * The receipt sent after the user replies or reacts ("seen on interaction"): a forum topic is
     * read with {@code readDiscussion} for that topic only, a channel or supergroup with
     * {@code channels.readHistory} (messages.readHistory fails for them), anything else with
     * {@code messages.readHistory}.
     */
    public static org.telegram.tgnet.TLObject readRequestAfterAction(TLRPC.InputPeer peer, int topicId, int maxId) {
        if (topicId != 0 && peer instanceof TLRPC.TL_inputPeerChannel) {
            final TLRPC.TL_messages_readDiscussion read = new TLRPC.TL_messages_readDiscussion();
            read.peer = peer;
            read.msg_id = topicId;
            read.read_max_id = maxId;
            return read;
        }
        if (peer instanceof TLRPC.TL_inputPeerChannel) {
            final TLRPC.TL_channels_readHistory read = new TLRPC.TL_channels_readHistory();
            final TLRPC.TL_inputChannel channel = new TLRPC.TL_inputChannel();
            channel.channel_id = peer.channel_id;
            channel.access_hash = peer.access_hash;
            read.channel = channel;
            read.max_id = maxId;
            return read;
        }
        final TLRPC.TL_messages_readHistory read = new TLRPC.TL_messages_readHistory();
        read.peer = peer;
        read.max_id = maxId;
        return read;
    }

    public static Long getDialogId(TLRPC.InputPeer peer) {
        long dialogId;
        if (peer.chat_id != 0) {
            dialogId = -peer.chat_id;
        } else if (peer.channel_id != 0) {
            dialogId = -peer.channel_id;
        } else {
            dialogId = peer.user_id;
        }

        return dialogId;
    }

    public static Long getDialogId(TLRPC.InputChannel peer) {
        return -peer.channel_id;
    }
}
