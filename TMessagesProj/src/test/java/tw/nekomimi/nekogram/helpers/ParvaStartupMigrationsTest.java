package tw.nekomimi.nekogram.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.telegram.messenger.ApplicationLoader;

import tw.nekomimi.nekogram.NekoConfig;

/** Translation comes back once (to Persian when no target was set), local Premium's value is deleted. */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 28)
public class ParvaStartupMigrationsTest {

    @Test
    public void translationRestoredOnceThenUserChoiceKept() {
        Context context = ApplicationProvider.getApplicationContext();
        ApplicationLoader.applicationContext = context;
        NekoConfig.preferences.edit().remove(ParvaStartupMigrations.KEY_TRANSLATE_RESTORED).putBoolean("localPremium", true).commit();
        NekoConfig.showTranslate.setConfigBool(false); // forced off by the build before
        NekoConfig.translateToLang.setConfigString("");

        ParvaStartupMigrations.apply();
        assertTrue(NekoConfig.showTranslate.Bool());
        assertEquals("fa", NekoConfig.translateToLang.String());
        assertFalse(NekoConfig.preferences.contains("localPremium"));

        // the user turns it off and picks English: later starts keep that
        NekoConfig.showTranslate.setConfigBool(false);
        NekoConfig.translateToLang.setConfigString("en");
        ParvaStartupMigrations.apply();
        assertFalse(NekoConfig.showTranslate.Bool());
        assertEquals("en", NekoConfig.translateToLang.String());
    }
}
