package tw.nekomimi.nekogram.helpers;

import android.content.Context;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * "Warn before story": with story ghost mode off, opening someone else's story first asks,
 * offering to open it without being seen. "Without being seen" lasts until the story viewer
 * closes and uses the existing story-read filter (no separate mechanism).
 */
public final class StoryViewWarning {

    private static volatile boolean hiddenUntilClosed;

    private StoryViewWarning() {
    }

    /** Pure decision, for tests: warn only when it is on, story reads are sent, and the story isn't ours. */
    public static boolean shouldWarn(boolean warnEnabled, boolean storyReadsSent, long peerId, long selfId) {
        return warnEnabled && storyReadsSent && peerId != 0 && peerId != selfId;
    }

    public static boolean shouldWarn(int account, long peerId) {
        return shouldWarn(NekoConfig.warnBeforeStory, NekoConfig.sendReadStoryPackets, peerId,
                UserConfig.getInstance(account).getClientUserId());
    }

    /** Whether story views are being hidden for the story viewer that is open now. */
    public static boolean isHiddenUntilClosed() {
        return hiddenUntilClosed;
    }

    public static void setHiddenUntilClosed(boolean hidden) {
        hiddenUntilClosed = hidden;
    }

    public interface Choice {
        void onChosen(boolean hidden);
    }

    public static void show(Context context, int account, long peerId, Choice choice) {
        final String name;
        if (peerId > 0) {
            final TLRPC.User user = MessagesController.getInstance(account).getUser(peerId);
            name = user != null ? UserObject.getFirstName(user) : "";
        } else {
            final TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-peerId);
            name = chat != null ? chat.title : "";
        }
        new AlertDialog.Builder(context)
                .setTitle(LocaleController.getString(R.string.StoryViewWarningTitle))
                .setMessage(LocaleController.formatString(R.string.StoryViewWarningText, name))
                .setPositiveButton(LocaleController.getString(R.string.StoryViewWarningOpen), (d, w) -> choice.onChosen(false))
                .setNeutralButton(LocaleController.getString(R.string.StoryViewWarningOpenHidden), (d, w) -> choice.onChosen(true))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .show();
    }
}
