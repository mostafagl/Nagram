package tw.nekomimi.nekogram.helpers;

import android.app.Activity;
import android.view.View;

/**
 * "Keep the screen on" (Parvagram › Chats & messages › Appearance). The flag is put on the
 * activity's content view rather than as the window's FLAG_KEEP_SCREEN_ON: the photo/video viewer,
 * round video recorder, secret media viewer and embedded players clear that window flag when they
 * close, which would silently switch this setting off. A view flag only applies while the app's
 * window is visible, so the screen times out normally once Parvagram is in the background.
 */
public final class KeepScreenOn {

    private KeepScreenOn() {
    }

    public static void apply(Activity activity, boolean enabled) {
        if (activity == null) {
            return;
        }
        final View content = activity.findViewById(android.R.id.content);
        if (content != null && content.getKeepScreenOn() != enabled) {
            content.setKeepScreenOn(enabled);
        }
    }
}
