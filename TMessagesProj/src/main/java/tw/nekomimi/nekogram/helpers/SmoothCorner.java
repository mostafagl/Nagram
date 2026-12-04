package tw.nekomimi.nekogram.helpers;

/**
 * Smooth ("continuous", squircle-like) corner, as in Figma's corner smoothing: instead of a circular arc
 * that meets the straight edges abruptly, the corner eases in and out of the edges with a cubic on each
 * side and keeps a shorter circular arc of radius {@code r} in the middle.
 * <p>
 * Local frame: the corner starts at (0, 0) on the incoming edge (the edge runs along +x), the square
 * corner is at (p, 0) and the corner ends at (p, p) on the outgoing edge (running along +y). {@code p}
 * is the length of each edge the corner uses, {@code r} the radius of its middle arc, and the smoothing
 * is {@code p / r - 1}, at most {@link #SMOOTHING}.
 */
public final class SmoothCorner {

    /** Corner smoothing (0 is a plain circular corner); 0.6 is iOS-like. */
    public static final float SMOOTHING = 0.6f;

    private SmoothCorner() {
    }

    /** Edge length a corner of visual radius {@code r} uses at full smoothing. */
    public static float budget(float r) {
        return r * (1f + SMOOTHING);
    }

    /** Smoothing a corner of radius {@code r} gets in {@code p}: less when the bubble is too short for the full one. */
    public static float smoothingFor(float p, float r) {
        if (r <= 0) {
            return 0;
        }
        return Math.max(0f, Math.min(SMOOTHING, p / r - 1f));
    }

    /**
     * The corner as three cubics in the local frame, starting at (0, 0): 18 floats, three
     * (control1, control2, end) triples of (x, y). The middle cubic approximates the arc.
     * Returns false when there is nothing to smooth (use a plain arc then).
     */
    public static boolean cubics(float p, float r, float[] out) {
        if (p <= 0 || r <= 0 || out == null || out.length < 18) {
            return false;
        }
        r = Math.min(r, p);
        final float s = smoothingFor(p, r);
        if (s < 0.01f) {
            return false;
        }
        final double arcMeasure = 90.0 * (1 - s);
        final double arcSection = Math.sin(Math.toRadians(arcMeasure / 2)) * r * Math.sqrt(2);
        final double alpha = (90.0 - arcMeasure) / 2;
        final double p3ToP4 = r * Math.tan(Math.toRadians(alpha / 2));
        final double beta = 45.0 * s;
        final double c = p3ToP4 * Math.cos(Math.toRadians(beta));
        final double d = c * Math.tan(Math.toRadians(beta));
        final double b = (p - arcSection - c - d) / 3;
        final double a = 2 * b;
        if (b < 0) {
            return false;
        }
        final double p1x = a + b + c, p1y = d;
        final double p2x = p - d, p2y = p - a - b - c;
        final double ox = p - r, oy = r; // centre of the middle arc
        final double h = 4.0 / 3.0 * Math.tan(Math.toRadians(arcMeasure) / 4) * r;
        double rx = p1x - ox, ry = p1y - oy, n = Math.hypot(rx, ry);
        final double t1x = -ry / n, t1y = rx / n;
        rx = p2x - ox;
        ry = p2y - oy;
        n = Math.hypot(rx, ry);
        final double t2x = -ry / n, t2y = rx / n;

        int i = 0;
        out[i++] = (float) a; out[i++] = 0;
        out[i++] = (float) (a + b); out[i++] = 0;
        out[i++] = (float) p1x; out[i++] = (float) p1y;

        out[i++] = (float) (p1x + h * t1x); out[i++] = (float) (p1y + h * t1y);
        out[i++] = (float) (p2x - h * t2x); out[i++] = (float) (p2y - h * t2y);
        out[i++] = (float) p2x; out[i++] = (float) p2y;

        out[i++] = (float) (p2x + d); out[i++] = (float) (p2y + c);
        out[i++] = (float) (p2x + d); out[i++] = (float) (p2y + b + c);
        out[i++] = p; out[i] = p;
        return true;
    }
}
