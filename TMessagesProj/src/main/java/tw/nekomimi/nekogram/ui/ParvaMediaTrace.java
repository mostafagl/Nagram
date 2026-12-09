package tw.nekomimi.nekogram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.os.SystemClock;

import androidx.core.graphics.ColorUtils;

import tw.nekomimi.nekogram.helpers.ParvaRedesign;

/**
 * The border that traces a photo or video while it downloads or uploads, next to Telegram's own
 * circular progress. Starts at the top centre and runs clockwise; once the transfer is done it stays
 * full for a moment, glows and fades. One instance per cell; draw-only.
 */
public final class ParvaMediaTrace {

    private static final long FADE_MS = 650;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path segment = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final RectF rect = new RectF();
    private float pathL = Float.NaN, pathT, pathR, pathB, pathRadius;
    private float length;
    private Object owner;
    private boolean wasLoading;
    private long doneAt;

    public ParvaMediaTrace() {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    /**
     * @param owner     the message shown; a new one resets the state so a recycled cell never fades in
     *                  another message's border
     * @param loading   a download or upload is running
     * @param progress  0..1 of that transfer
     * @param complete  the file is fully on the device (or sent)
     * @return true while it animates, so the caller keeps redrawing
     */
    public boolean draw(Canvas canvas, Object owner, float left, float top, float right, float bottom, float radius,
                        boolean loading, float progress, boolean complete, int accent) {
        if (this.owner != owner) {
            this.owner = owner;
            wasLoading = false;
            doneAt = 0;
        }
        final long now = SystemClock.uptimeMillis();
        if (loading) {
            wasLoading = true;
            doneAt = 0;
        } else if (wasLoading) {
            wasLoading = false;
            doneAt = complete ? now : 0;
        }
        final float fade;
        if (loading) {
            fade = 0f;
        } else if (doneAt != 0) {
            fade = Math.min(1f, (now - doneAt) / (float) FADE_MS);
            if (fade >= 1f) {
                doneAt = 0;
                return false;
            }
        } else {
            return false;
        }
        final float alpha = ParvaRedesign.traceAlpha(fade);
        final float width = dp(3);
        final float inset = width / 2f;
        ensurePath(left + inset, top + inset, right - inset, bottom - inset, Math.max(0f, radius - inset));
        final float fraction = loading ? Math.max(0.02f, Math.min(1f, progress)) : 1f;

        if (!loading) {
            // finished: a wider soft stroke under the full border reads as a glow while it fades
            paint.setStrokeWidth(width * 2.6f);
            paint.setColor(ColorUtils.setAlphaComponent(accent, (int) (90 * alpha)));
            canvas.drawPath(path, paint);
        }
        paint.setStrokeWidth(width);
        paint.setColor(ColorUtils.setAlphaComponent(0xffffffff, (int) (70 * alpha)));
        if (loading) {
            canvas.drawPath(path, paint);
        }
        paint.setColor(ColorUtils.setAlphaComponent(accent, (int) (255 * alpha)));
        if (fraction >= 1f) {
            canvas.drawPath(path, paint);
        } else {
            segment.reset();
            measure.getSegment(0, length * fraction, segment, true);
            canvas.drawPath(segment, paint);
        }
        return !loading;
    }

    private void ensurePath(float l, float t, float r, float b, float radius) {
        if (l == pathL && t == pathT && r == pathR && b == pathB && radius == pathRadius) {
            return;
        }
        pathL = l;
        pathT = t;
        pathR = r;
        pathB = b;
        pathRadius = radius;
        // a rounded rectangle drawn from the top centre, clockwise, so the trace starts there
        final float cx = (l + r) / 2f;
        final float rad = Math.min(radius, Math.min(r - l, b - t) / 2f);
        path.reset();
        path.moveTo(cx, t);
        path.lineTo(r - rad, t);
        rect.set(r - 2 * rad, t, r, t + 2 * rad);
        path.arcTo(rect, -90, 90, false);
        path.lineTo(r, b - rad);
        rect.set(r - 2 * rad, b - 2 * rad, r, b);
        path.arcTo(rect, 0, 90, false);
        path.lineTo(l + rad, b);
        rect.set(l, b - 2 * rad, l + 2 * rad, b);
        path.arcTo(rect, 90, 90, false);
        path.lineTo(l, t + rad);
        rect.set(l, t, l + 2 * rad, t + 2 * rad);
        path.arcTo(rect, 180, 90, false);
        path.close();
        measure.setPath(path, true);
        length = measure.getLength();
    }
}
