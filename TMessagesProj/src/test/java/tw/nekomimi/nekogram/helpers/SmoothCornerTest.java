package tw.nekomimi.nekogram.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Geometry of the smooth bubble corner: joins, tangents, arc radius and fallback to a plain arc. */
public class SmoothCornerTest {

    private static final float EPS = 1e-3f;

    @Test
    public void fullSmoothingAtDefaultRadius() {
        final float r = 17f, p = SmoothCorner.budget(r);
        assertEquals(27.2f, p, EPS);
        assertEquals(0.6f, SmoothCorner.smoothingFor(p, r), EPS);
        final float[] b = new float[18];
        assertTrue(SmoothCorner.cubics(p, r, b));
        // ends exactly at the end of the corner on the outgoing edge
        assertEquals(p, b[16], EPS);
        assertEquals(p, b[17], EPS);
        // first cubic leaves along the incoming edge, last one arrives along the outgoing edge (no kink)
        assertEquals(0f, b[1], EPS);
        assertEquals(0f, b[3], EPS);
        assertEquals(b[12], b[14], EPS);
        assertEquals(b[14], b[16], EPS);
        // the middle arc's ends are on the circle of radius r centred (p - r, r)
        assertEquals(r, (float) Math.hypot(b[4] - (p - r), b[5] - r), EPS);
        assertEquals(r, (float) Math.hypot(b[10] - (p - r), b[11] - r), EPS);
        // tangent continuity at both joins: the direction into a join equals the direction out of it
        assertParallel(b[4] - b[2], b[5] - b[3], b[6] - b[4], b[7] - b[5]);
        assertParallel(b[10] - b[8], b[11] - b[9], b[12] - b[10], b[13] - b[11]);
        // symmetric about the corner's diagonal
        assertEquals(b[4], p - b[11], EPS);
        assertEquals(b[5], p - b[10], EPS);
        // everything stays inside the corner square
        for (int i = 0; i < 18; i++) {
            assertTrue(b[i] >= -EPS && b[i] <= p + EPS);
        }
    }

    @Test
    public void shortBubbleGetsLessSmoothingNotSmallerCorner() {
        // a one-line bubble leaves ~19dp for a 17dp corner: smoothing drops, the radius stays 17
        assertEquals(19f / 17f - 1f, SmoothCorner.smoothingFor(19f, 17f), EPS);
        final float[] b = new float[18];
        assertTrue(SmoothCorner.cubics(19f, 17f, b));
        assertEquals(17f, (float) Math.hypot(b[4] - 2f, b[5] - 17f), EPS);
    }

    @Test
    public void noRoomFallsBackToPlainArc() {
        final float[] b = new float[18];
        assertFalse(SmoothCorner.cubics(17f, 17f, b)); // no extra edge length: circular corner
        assertFalse(SmoothCorner.cubics(10f, 17f, b));
        assertFalse(SmoothCorner.cubics(0f, 17f, b));
        assertFalse(SmoothCorner.cubics(27f, 0f, b));
        assertFalse(SmoothCorner.cubics(27f, 17f, new float[4]));
        assertEquals(0f, SmoothCorner.smoothingFor(10f, 17f), EPS);
        assertEquals(0.6f, SmoothCorner.smoothingFor(100f, 17f), EPS); // capped
    }

    private static void assertParallel(float ax, float ay, float bx, float by) {
        final double na = Math.hypot(ax, ay), nb = Math.hypot(bx, by);
        assertTrue(na > 0 && nb > 0);
        assertEquals(1.0, (ax * bx + ay * by) / (na * nb), 1e-3);
    }
}
