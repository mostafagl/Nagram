package tw.nekomimi.nekogram.helpers;

import android.content.SharedPreferences;

import tw.nekomimi.nekogram.NekoConfig;
import xyz.nextalone.nagram.NaConfig;

/**
 * One-time and every-start fixes of stored settings, run at the start of {@code LaunchActivity.onCreate}.
 * <ul>
 * <li>Parvagram doesn't offer Pangu spacing or full-width conversion. Their rows are gone, so a value
 *     switched on before would stay on with no way to turn it off: they are turned off on every start.</li>
 * <li>Translation is back (English to Persian by default). The build before this one forced the message
 *     translate option off, so it is switched back on once, and an unset target language becomes Persian.</li>
 * <li>Local Premium was removed: its stored value is deleted.</li>
 * </ul>
 */
public final class ParvaStartupMigrations {

    static final String KEY_TRANSLATE_RESTORED = "parvaTranslateRestoredV1";

    private ParvaStartupMigrations() {
    }

    public static void apply() {
        try {
            if (NaConfig.INSTANCE.getEnablePanguOnSending().Bool()) NaConfig.INSTANCE.getEnablePanguOnSending().setConfigBool(false);
            if (NaConfig.INSTANCE.getEnablePanguOnEditing().Bool()) NaConfig.INSTANCE.getEnablePanguOnEditing().setConfigBool(false);
            if (NaConfig.INSTANCE.getEnablePanguOnReceiving().Bool()) NaConfig.INSTANCE.getEnablePanguOnReceiving().setConfigBool(false);
            if (NekoConfig.localeToDBC.Bool()) NekoConfig.localeToDBC.setConfigBool(false);
        } catch (Throwable ignore) {
        }
        try {
            final SharedPreferences prefs = NekoConfig.preferences;
            if (!prefs.getBoolean(KEY_TRANSLATE_RESTORED, false)) {
                NekoConfig.showTranslate.setConfigBool(true);
                if (ParvaTranslate.isBlank(NekoConfig.translateToLang.String())) {
                    NekoConfig.translateToLang.setConfigString(ParvaTranslate.DEFAULT_TARGET);
                }
                prefs.edit().putBoolean(KEY_TRANSLATE_RESTORED, true).apply();
            }
            if (prefs.contains("localPremium")) {
                prefs.edit().remove("localPremium").apply();
            }
        } catch (Throwable ignore) {
        }
    }
}
