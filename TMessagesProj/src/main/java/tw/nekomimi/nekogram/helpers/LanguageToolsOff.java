package tw.nekomimi.nekogram.helpers;

import tw.nekomimi.nekogram.NekoConfig;
import xyz.nextalone.nagram.NaConfig;

/**
 * Parvagram doesn't offer Nagram's language tools (Pangu spacing, full-width conversion, the message
 * translate option). Their settings rows are gone, so a value switched on before would stay on with no
 * way to turn it off: this turns them off at startup.
 */
public final class LanguageToolsOff {

    private LanguageToolsOff() {
    }

    public static void apply() {
        try {
            if (NaConfig.INSTANCE.getEnablePanguOnSending().Bool()) NaConfig.INSTANCE.getEnablePanguOnSending().setConfigBool(false);
            if (NaConfig.INSTANCE.getEnablePanguOnEditing().Bool()) NaConfig.INSTANCE.getEnablePanguOnEditing().setConfigBool(false);
            if (NaConfig.INSTANCE.getEnablePanguOnReceiving().Bool()) NaConfig.INSTANCE.getEnablePanguOnReceiving().setConfigBool(false);
            if (NekoConfig.localeToDBC.Bool()) NekoConfig.localeToDBC.setConfigBool(false);
            if (NekoConfig.showTranslate.Bool()) NekoConfig.showTranslate.setConfigBool(false);
        } catch (Throwable ignore) {
        }
    }
}
