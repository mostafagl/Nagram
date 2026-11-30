package tw.nekomimi.nekogram.utils;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;

import tw.nekomimi.nekogram.helpers.StoryViewWarning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Which requests ghost mode treats as read receipts and "online" actions, and what it sends instead. */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 28)
public class GhostRequestFilterTest {

    @Test
    public void everyReadReceiptIsFiltered() {
        final TLObject[] receipts = {
                new TLRPC.TL_messages_readHistory(),
                new TLRPC.TL_messages_readMessageContents(),
                new TLRPC.TL_channels_readHistory(),
                new TLRPC.TL_channels_readMessageContents(),
                new TLRPC.TL_messages_readEncryptedHistory(),
                // forum topics and channel comments
                new TLRPC.TL_messages_readDiscussion(),
                // channel direct messages (monoforums)
                new TLRPC.TL_messages_readSavedHistory(),
        };
        for (TLObject receipt : receipts) {
            assertTrue(receipt.getClass().getSimpleName(), AyuGhostUtils.isReadReceipt(receipt));
        }
        assertFalse(AyuGhostUtils.isReadReceipt(new TLRPC.TL_messages_sendMessage()));
        assertFalse(AyuGhostUtils.isReadReceipt(new TL_account.updateStatus()));
        assertFalse(AyuGhostUtils.isReadReceipt(new TLRPC.TL_messages_getHistory()));
    }

    @Test
    public void onlineActionsIncludeReactionsForwardsAndInlineResults() {
        assertTrue(AyuGhostUtils.isOnlineAction(new TLRPC.TL_messages_sendMessage()));
        assertTrue(AyuGhostUtils.isOnlineAction(new TLRPC.TL_messages_sendMedia()));
        assertTrue(AyuGhostUtils.isOnlineAction(new TLRPC.TL_messages_sendMultiMedia()));
        assertTrue(AyuGhostUtils.isOnlineAction(new TLRPC.TL_messages_forwardMessages()));
        assertTrue(AyuGhostUtils.isOnlineAction(new TLRPC.TL_messages_sendInlineBotResult()));
        assertTrue(AyuGhostUtils.isOnlineAction(new TLRPC.TL_messages_sendReaction()));
        assertFalse(AyuGhostUtils.isOnlineAction(new TLRPC.TL_messages_readHistory()));
        assertFalse(AyuGhostUtils.isOnlineAction(new TL_account.updateStatus()));
    }

    @Test
    public void seenOnInteractionReadsOnlyTheTopic() {
        final TLRPC.TL_inputPeerChannel channel = new TLRPC.TL_inputPeerChannel();
        channel.channel_id = 42;
        channel.access_hash = 7;
        final TLObject topic = AyuGhostUtils.readRequestAfterAction(channel, 1234, 99);
        assertTrue(topic instanceof TLRPC.TL_messages_readDiscussion);
        assertEquals(1234, ((TLRPC.TL_messages_readDiscussion) topic).msg_id);
        assertEquals(99, ((TLRPC.TL_messages_readDiscussion) topic).read_max_id);

        final TLObject wholeChannel = AyuGhostUtils.readRequestAfterAction(channel, 0, 99);
        assertTrue(wholeChannel instanceof TLRPC.TL_channels_readHistory);
        assertEquals(42, ((TLRPC.TL_channels_readHistory) wholeChannel).channel.channel_id);
        assertEquals(7, ((TLRPC.TL_channels_readHistory) wholeChannel).channel.access_hash);

        final TLRPC.TL_inputPeerUser user = new TLRPC.TL_inputPeerUser();
        user.user_id = 5;
        final TLObject chat = AyuGhostUtils.readRequestAfterAction(user, 0, 99);
        assertTrue(chat instanceof TLRPC.TL_messages_readHistory);
        assertEquals(99, ((TLRPC.TL_messages_readHistory) chat).max_id);
    }

    @Test
    public void permitBelongsToOneRequest() {
        final TLRPC.TL_messages_readHistory ours = new TLRPC.TL_messages_readHistory();
        final TLRPC.TL_messages_readHistory otherChat = new TLRPC.TL_messages_readHistory();
        AyuGhostUtils.allowOnce(ours);
        assertFalse("another chat's receipt must not use the permit", AyuGhostUtils.consumeAllowedOnce(otherChat));
        assertTrue(AyuGhostUtils.consumeAllowedOnce(ours));
        assertFalse("a permit is used once", AyuGhostUtils.consumeAllowedOnce(ours));
    }

    @Test
    public void storyWarningOnlyForOthersStoriesWhenReadsAreSent() {
        final long self = 100;
        assertTrue(StoryViewWarning.shouldWarn(true, true, 200, self));
        assertTrue(StoryViewWarning.shouldWarn(true, true, -300, self)); // channel story
        assertFalse(StoryViewWarning.shouldWarn(true, true, self, self)); // own story
        assertFalse(StoryViewWarning.shouldWarn(true, false, 200, self)); // story ghost mode on: nothing is sent
        assertFalse(StoryViewWarning.shouldWarn(false, true, 200, self)); // option off
        assertFalse(StoryViewWarning.shouldWarn(true, true, 0, self));
    }

    @Test
    public void transfersUseRealPremiumOnly() {
        final TLRPC.TL_user user = new TLRPC.TL_user();
        user.premium = false;
        assertFalse(UserConfig.isRealPremium(user));
        user.premium = true;
        assertTrue(UserConfig.isRealPremium(user));
        assertFalse(UserConfig.isRealPremium(null));
    }
}
