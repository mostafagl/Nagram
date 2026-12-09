package tw.nekomimi.nekogram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.Build;
import android.os.SystemClock;

import androidx.core.graphics.ColorUtils;

import tw.nekomimi.nekogram.helpers.ParvaRedesign;

/**
 * Drawing for Parvagram's media redesigns. Draw-only: taps, playback and downloads stay on the
 * cell's own paths. Nothing here changes Telegram's shared drawables.
 */
public final class ParvaMediaDraw {

    private static final int TAIL_PIECES = 14;
    private static final float TAIL_DEGREES = 42f;
    private static final int VIOLET = 0xffa78bfa;

    private static final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Matrix matrix = new Matrix();
    private static final RectF tmp = new RectF();
    private static SweepGradient sweep;
    private static float sweepX = Float.NaN, sweepY = Float.NaN;
    private static int sweepColor;

    static {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
    }

    private ParvaMediaDraw() {
    }

    private static final android.graphics.Path shape = new android.graphics.Path();
    private static final int SHAPE_POINTS = 96;

    /**
     * The voice play button's shape: a squircle at rest (morph 0) that becomes a scalloped "cookie"
     * while playing (morph 1), turned by rotation degrees. Same visual size as Telegram's circle.
     */
    public static void drawVoiceShape(Canvas canvas, float cx, float cy, float radius, int color, float morph, float rotation) {
        shape.reset();
        final double rot = Math.toRadians(rotation);
        for (int i = 0; i <= SHAPE_POINTS; i++) {
            final double theta = 2 * Math.PI * i / SHAPE_POINTS;
            final float r = radius * ParvaRedesign.voiceShapeRadius(theta - rot, morph);
            final float x = (float) (cx + Math.cos(theta) * r);
            final float y = (float) (cy + Math.sin(theta) * r);
            if (i == 0) {
                shape.moveTo(x, y);
            } else {
                shape.lineTo(x, y);
            }
        }
        shape.close();
        fill.setShader(null);
        fill.setColor(color);
        canvas.drawPath(shape, fill);
    }

    /** False when the system's "remove animations" is on: then nothing pulses. */
    public static boolean motionAllowed() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    /**
     * The playing ring of a video message: a faint track, a gradient arc up to the position, a tail that
     * fades behind a glowing head, and a soft halo outside that breathes slowly while it plays.
     *
     * @return true while it animates, so the caller keeps redrawing
     */
    public static boolean drawRoundRing(Canvas canvas, RectF rect, float progress, float alpha, int accent, boolean playing) {
        if (alpha <= 0f) {
            return false;
        }
        progress = Math.max(0f, Math.min(1f, progress));
        final float cx = rect.centerX(), cy = rect.centerY();
        final float r = rect.width() / 2f;
        final float width = dp(3.5f);
        final boolean animate = playing && motionAllowed();
        final float t = animate ? (SystemClock.uptimeMillis() % 2400L) / 2400f : 0f;
        final float breath = animate ? (float) (0.5 + 0.5 * Math.sin(t * Math.PI * 2)) : 0.5f;

        // halo outside the video
        stroke.setShader(null);
        stroke.setStrokeWidth(dp(5));
        stroke.setColor(ColorUtils.setAlphaComponent(accent, (int) (255 * alpha * (0.10f + 0.10f * breath))));
        tmp.set(rect);
        tmp.inset(-dp(4.5f), -dp(4.5f));
        canvas.drawOval(tmp, stroke);

        // track
        stroke.setStrokeWidth(width);
        stroke.setColor(ColorUtils.setAlphaComponent(0xffffffff, (int) (255 * alpha * 0.18f)));
        canvas.drawOval(rect, stroke);

        if (progress <= 0f) {
            return animate;
        }
        final float sweepAngle = 360f * progress;

        // gradient arc, starting at the top like Telegram's
        stroke.setShader(sweep(cx, cy, accent));
        stroke.setAlpha((int) (255 * alpha));
        canvas.drawArc(rect, -90f, sweepAngle, false, stroke);
        stroke.setShader(null);

        // tail: white pieces fading behind the head
        final float head = -90f + sweepAngle;
        final float tail = Math.min(TAIL_DEGREES, sweepAngle);
        final float piece = tail / TAIL_PIECES;
        stroke.setStrokeCap(Paint.Cap.BUTT);
        for (int i = 0; i < TAIL_PIECES; i++) {
            final float a = ParvaRedesign.tailAlpha(i, TAIL_PIECES) * 0.6f * alpha;
            if (a <= 0.01f) continue;
            stroke.setColor(ColorUtils.setAlphaComponent(0xffffffff, (int) (255 * a)));
            canvas.drawArc(rect, head - (i + 1) * piece, piece + 0.5f, false, stroke);
        }
        stroke.setStrokeCap(Paint.Cap.ROUND);

        // glowing head
        final double angle = Math.toRadians(head);
        final float hx = (float) (cx + Math.cos(angle) * r);
        final float hy = (float) (cy + Math.sin(angle) * r);
        final float glow = dp(11);
        fill.setShader(new RadialGradient(hx, hy, glow, new int[]{ColorUtils.setAlphaComponent(0xffffffff, (int) (150 * alpha)), 0x00ffffff}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(hx, hy, glow, fill);
        fill.setShader(null);
        fill.setColor(ColorUtils.setAlphaComponent(0xffffffff, (int) (255 * alpha)));
        canvas.drawCircle(hx, hy, dp(3.2f), fill);
        return animate;
    }

    private static SweepGradient sweep(float cx, float cy, int accent) {
        if (sweep == null || sweepX != cx || sweepY != cy || sweepColor != accent) {
            sweep = new SweepGradient(cx, cy, new int[]{accent, ColorUtils.blendARGB(accent, VIOLET, 0.65f), accent}, new float[]{0f, 0.5f, 1f});
            matrix.setRotate(-90f, cx, cy);
            sweep.setLocalMatrix(matrix);
            sweepX = cx;
            sweepY = cy;
            sweepColor = accent;
        }
        return sweep;
    }

    /**
     * The ring of a video message that is not playing (same place and width as the playing ring, so the two
     * cross-fade): a faint track; a gradient ring that breathes slowly while it is not watched yet; or the
     * download's arc over the track.
     *
     * @return true while it animates, so the caller keeps redrawing
     */
    public static boolean drawRoundAtRest(Canvas canvas, RectF rect, int mode, float progress, int accent, float alpha) {
        if (alpha <= 0f) {
            return false;
        }
        final float cx = rect.centerX(), cy = rect.centerY();
        stroke.setShader(null);
        if (mode == ParvaRedesign.ROUND_RING_UNWATCHED) {
            final boolean animate = motionAllowed();
            final float t = animate ? (SystemClock.uptimeMillis() % 2400L) / 2400f : 0f;
            final float breath = animate ? (float) (0.5 + 0.5 * Math.sin(t * Math.PI * 2)) : 1f;
            stroke.setStrokeWidth(dp(5));
            stroke.setColor(ColorUtils.setAlphaComponent(accent, (int) (255 * alpha * (0.10f + 0.14f * breath))));
            tmp.set(rect);
            tmp.inset(-dp(4.5f), -dp(4.5f));
            canvas.drawOval(tmp, stroke);
            stroke.setStrokeWidth(dp(3.5f));
            stroke.setShader(sweep(cx, cy, accent));
            stroke.setAlpha((int) (255 * alpha * (0.75f + 0.25f * breath)));
            canvas.drawOval(rect, stroke);
            stroke.setShader(null);
            return animate;
        }
        stroke.setStrokeWidth(dp(3.5f));
        stroke.setColor(ColorUtils.setAlphaComponent(0xffffffff, (int) (255 * alpha * 0.18f)));
        canvas.drawOval(rect, stroke);
        if (mode == ParvaRedesign.ROUND_RING_DOWNLOAD) {
            stroke.setColor(ColorUtils.setAlphaComponent(accent, (int) (255 * alpha)));
            canvas.drawArc(rect, -90f, 360f * Math.max(0.02f, Math.min(1f, progress)), false, stroke);
        }
        return false;
    }
}
