package tw.nekomimi.nekogram.helpers;

/**
 * Where Parvagram's media redesigns apply. Every rule is false under "Telegram's default look", and
 * anything a rule does not name (albums, link previews, paid or hidden media, secret chats) keeps
 * Telegram's own drawing. Pure logic, so the rules are unit tested.
 */
public final class ParvaRedesign {

    private ParvaRedesign() {
    }

    /** The playing ring around a video message. */
    public static boolean roundRing(boolean redesign, boolean hasLinkPreview) {
        return redesign && !hasLinkPreview;
    }

    /** The download ring and the border that traces a photo or video as it downloads. */
    public static boolean mediaTrace(boolean redesign, boolean grouped, boolean hiddenPreview, boolean secretChat) {
        return redesign && !grouped && !hiddenPreview && !secretChat;
    }

    /** The voice button's squircle-to-cookie shape: off under Telegram's default look, and for video messages. */
    public static boolean voiceShape(boolean redesign, boolean isVoice) {
        return redesign && isVoice;
    }

    /**
     * Radius of the voice button's outline at angle theta, relative to Telegram's circle radius.
     * morph 0 is a squircle (superellipse, n = 4) scaled to the circle's visual weight; morph 1 is a
     * cookie with 8 soft scallops. In between it blends, so the outline never jumps.
     */
    public static float voiceShapeRadius(double theta, float morph) {
        morph = Math.max(0f, Math.min(1f, morph));
        final double c = Math.abs(Math.cos(theta)), s = Math.abs(Math.sin(theta));
        final double squircle = 0.93 / Math.pow(Math.pow(c, 4) + Math.pow(s, 4), 0.25);
        final double cookie = 0.95 + 0.055 * Math.cos(8 * theta);
        return (float) (squircle + (cookie - squircle) * morph);
    }

    /** Moves the shown morph toward its target at a fixed speed: about 280 ms for a full change. */
    public static float stepMorph(float current, float target, long dtMs) {
        final float step = Math.max(0, dtMs) / 280f;
        if (current < target) {
            return Math.min(target, current + step);
        }
        return Math.max(target, current - step);
    }

    public static final int VOICE_LABEL_NONE = 0, VOICE_LABEL_DOWNLOADING = 1, VOICE_LABEL_PLAYING = 2, VOICE_LABEL_UNPLAYED = 3;

    /** Which label the voice footer shows. A running download wins; "not played" is Telegram's own unread flag. */
    public static int voiceLabel(boolean downloading, boolean playing, boolean contentUnread) {
        if (downloading) return VOICE_LABEL_DOWNLOADING;
        if (playing) return VOICE_LABEL_PLAYING;
        if (contentUnread) return VOICE_LABEL_UNPLAYED;
        return VOICE_LABEL_NONE;
    }

    /** Alpha of the n-th piece of the playing ring's tail behind its head: bright near the head, gone at the end. */
    public static float tailAlpha(int index, int count) {
        if (count <= 0 || index < 0 || index >= count) {
            return 0f;
        }
        final float f = 1f - (float) index / count;
        return f * f;
    }

    /**
     * The traced border's length as a fraction of the perimeter. It follows the download and, once it
     * is done, stays full while it fades: fade is 0 while downloading and goes to 1 after completion.
     */
    public static float traceAlpha(float fade) {
        if (fade <= 0f) {
            return 1f;
        }
        return fade >= 1f ? 0f : 1f - fade;
    }
}
