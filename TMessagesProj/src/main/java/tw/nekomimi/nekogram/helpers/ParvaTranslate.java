package tw.nekomimi.nekogram.helpers;

/**
 * When Parvagram offers "Translate" for a message, and the choices of its translation settings.
 * Translation itself goes through Nagram's {@code Translator} (Google by default, no key needed).
 */
public final class ParvaTranslate {

    public static final String DEFAULT_TARGET = "fa";

    /** Target languages offered in Parvagram settings; "" follows the app language. */
    public static final String[] TARGETS = {"fa", "en", "ar", "tr", "ru", "de", "fr", ""};

    /** Free providers that need no key: Translator.providerGoogle and Translator.providerMicrosoft. */
    public static final int[] PROVIDERS = {1, 5};

    private static final int SCRIPT_LATIN = 1;
    private static final int SCRIPT_ARABIC = 2;
    private static final int SCRIPT_CYRILLIC = 3;
    private static final int SCRIPT_OTHER = 4;

    /** Share of the letters that must be in another script than the target's before translation is offered. */
    private static final float FOREIGN_SHARE = 0.3f;
    private static final int MIN_FOREIGN_LETTERS = 2;

    private ParvaTranslate() {
    }

    public static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /**
     * Whether a message with this text is worth translating into {@code targetLang}: it must have at
     * least two letters, and at least 30% of them in another script than the target language's. So with
     * the default target (Persian) an English message gets "Translate" and a Persian one does not. For a
     * target whose script isn't known here, any text with letters qualifies.
     */
    public static boolean shouldOffer(CharSequence text, String targetLang) {
        if (text == null) {
            return false;
        }
        final int targetScript = scriptOfLanguage(targetLang);
        int letters = 0;
        int foreign = 0;
        for (int i = 0; i < text.length(); ) {
            final int cp = Character.codePointAt(text, i);
            i += Character.charCount(cp);
            if (!Character.isLetter(cp)) {
                continue;
            }
            letters++;
            if (targetScript == SCRIPT_OTHER || scriptOf(cp) != targetScript) {
                foreign++;
            }
        }
        return foreign >= MIN_FOREIGN_LETTERS && foreign >= letters * FOREIGN_SHARE;
    }

    static int scriptOfLanguage(String lang) {
        if (lang == null) {
            return SCRIPT_OTHER;
        }
        final String l = lang.trim().toLowerCase();
        final int dash = l.indexOf('-') >= 0 ? l.indexOf('-') : l.indexOf('_');
        switch (dash >= 0 ? l.substring(0, dash) : l) {
            case "fa": case "ar": case "ur": case "ps": case "ku": case "ckb":
                return SCRIPT_ARABIC;
            case "ru": case "uk": case "be": case "bg": case "sr": case "kk": case "mk": case "tg":
                return SCRIPT_CYRILLIC;
            case "en": case "de": case "fr": case "es": case "it": case "pt": case "nl": case "tr":
            case "pl": case "id": case "ms": case "sv": case "da": case "no": case "fi": case "cs":
            case "ro": case "hu": case "vi": case "az": case "uz":
                return SCRIPT_LATIN;
            default:
                return SCRIPT_OTHER;
        }
    }

    private static int scriptOf(int codePoint) {
        final Character.UnicodeScript script;
        try {
            script = Character.UnicodeScript.of(codePoint);
        } catch (IllegalArgumentException e) {
            return SCRIPT_OTHER;
        }
        switch (script) {
            case LATIN:
                return SCRIPT_LATIN;
            case ARABIC:
                return SCRIPT_ARABIC;
            case CYRILLIC:
                return SCRIPT_CYRILLIC;
            default:
                return SCRIPT_OTHER;
        }
    }

    /** Language the message translation goes to: the stored target, or the app language when it is "". */
    public static String effectiveTarget(String stored, String appLanguage) {
        return isBlank(stored) ? appLanguage : stored;
    }
}
