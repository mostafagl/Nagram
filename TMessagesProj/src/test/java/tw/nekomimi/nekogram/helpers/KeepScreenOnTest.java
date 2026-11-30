package tw.nekomimi.nekogram.helpers;

import android.app.Activity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 28)
public class KeepScreenOnTest {

    private Activity activity() {
        final Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setContentView(new FrameLayout(activity));
        return activity;
    }

    private static View content(Activity activity) {
        return activity.findViewById(android.R.id.content);
    }

    @Test
    public void enabledKeepsTheContentViewAwake() {
        final Activity activity = activity();
        KeepScreenOn.apply(activity, true);
        assertTrue(content(activity).getKeepScreenOn());
    }

    @Test
    public void survivesViewersClearingTheWindowFlag() {
        // PhotoViewer, InstantCameraView, EmbedBottomSheet and SecretMediaViewer clear the window flag when they close.
        final Activity activity = activity();
        KeepScreenOn.apply(activity, true);
        activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        assertTrue(content(activity).getKeepScreenOn());
    }

    @Test
    public void disablingReleasesTheScreenAndLeavesTheWindowFlagAlone() {
        final Activity activity = activity();
        KeepScreenOn.apply(activity, true);
        // A playing video owns the window flag; turning the setting off must not stop it.
        activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        KeepScreenOn.apply(activity, false);
        assertFalse(content(activity).getKeepScreenOn());
        assertTrue((activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0);
    }

    @Test
    public void offByDefaultAndNullSafe() {
        final Activity activity = activity();
        assertFalse(content(activity).getKeepScreenOn());
        KeepScreenOn.apply(null, true);
    }
}
