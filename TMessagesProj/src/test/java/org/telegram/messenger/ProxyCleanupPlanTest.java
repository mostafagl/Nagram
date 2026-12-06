package org.telegram.messenger;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The rules of "delete configs without ping": see ProxyCleanupPlan. */
public class ProxyCleanupPlanTest {

    private static final class Config {
        final String name;
        Config(String name) { this.name = name; }
        @Override public String toString() { return name; }
    }

    private final Config ok = new Config("ok"), dead = new Config("dead"), flaky = new Config("flaky"),
            unknown = new Config("unknown"), edited = new Config("edited");
    private final Set<Config> answering = new HashSet<>();
    private final Set<Config> changed = new HashSet<>();
    private final ProxyCleanupPlan.Test<Config> unchanged = c -> !changed.contains(c);
    private final ProxyCleanupPlan.Test<Config> responded = answering::contains;

    private static List<Config> list(Config... c) { return new ArrayList<>(Arrays.asList(c)); }

    @Test public void onlyConfigsThatFailTwoValidChecksAreOffered() {
        answering.add(ok);
        ProxyCleanupPlan<Config> plan = ProxyCleanupPlan.firstPass(list(ok, dead, flaky), list(ok, dead, flaky), unchanged, responded);
        assertEquals(list(dead, flaky), plan.firstFailed);
        answering.add(flaky); // answers the second time
        ProxyCleanupPlan.Result<Config> r = plan.secondPass(list(dead, flaky), unchanged, responded);
        assertEquals(list(dead), r.failedTwice);
        assertTrue(r.offerDeletion());
        assertEquals(0, r.skipped);
    }

    @Test public void inconclusiveFirstCheckIsSkippedAndDoesNotStopTheOthers() {
        answering.add(ok);
        // "unknown" has no valid result (direct route refused, checker failed): not in the measured list.
        ProxyCleanupPlan<Config> plan = ProxyCleanupPlan.firstPass(list(ok, dead, unknown), list(ok, dead), unchanged, responded);
        assertEquals(list(dead), plan.firstFailed);
        ProxyCleanupPlan.Result<Config> r = plan.secondPass(list(dead), unchanged, responded);
        assertEquals(list(dead), r.failedTwice);
        assertFalse(r.failedTwice.contains(unknown));
        assertTrue(r.offerDeletion());
        assertEquals(1, r.skipped);
    }

    @Test public void inconclusiveSecondCheckIsNeverADeletion() {
        answering.add(ok);
        ProxyCleanupPlan<Config> plan = ProxyCleanupPlan.firstPass(list(ok, dead, unknown), list(ok, dead, unknown), unchanged, responded);
        // The second pass measured only "dead"; "unknown" got no valid second result.
        ProxyCleanupPlan.Result<Config> r = plan.secondPass(list(dead), unchanged, responded);
        assertEquals(list(dead), r.failedTwice);
        assertEquals(1, r.skipped);
    }

    @Test public void nothingIsOfferedWhenNoConfigAnswered() {
        ProxyCleanupPlan<Config> plan = ProxyCleanupPlan.firstPass(list(dead, flaky), list(dead, flaky), unchanged, responded);
        ProxyCleanupPlan.Result<Config> r = plan.secondPass(list(dead, flaky), unchanged, responded);
        assertEquals(2, r.failedTwice.size());
        assertFalse(r.anyResponded);
        assertFalse(r.offerDeletion());
    }

    @Test public void nothingIsOfferedWhenEveryCheckWasInconclusive() {
        ProxyCleanupPlan<Config> plan = ProxyCleanupPlan.firstPass(list(dead, unknown), list(), unchanged, responded);
        assertFalse(plan.needsSecondPass());
        ProxyCleanupPlan.Result<Config> r = plan.withoutSecondPass(unchanged);
        assertFalse(r.offerDeletion());
        assertEquals(2, r.skipped);
    }

    @Test public void aConfigEditedDuringTheCheckIsSkipped() {
        answering.add(ok);
        ProxyCleanupPlan<Config> plan = ProxyCleanupPlan.firstPass(list(ok, dead, edited), list(ok, dead, edited), unchanged, responded);
        changed.add(edited); // edited before the second result came back
        ProxyCleanupPlan.Result<Config> r = plan.secondPass(list(dead, edited), unchanged, responded);
        assertEquals(list(dead), r.failedTwice);
        assertEquals(1, r.skipped);
    }

    @Test public void nothingFailedMeansNothingToOffer() {
        answering.add(ok);
        ProxyCleanupPlan<Config> plan = ProxyCleanupPlan.firstPass(list(ok), list(ok), unchanged, responded);
        assertFalse(plan.needsSecondPass());
        ProxyCleanupPlan.Result<Config> r = plan.withoutSecondPass(unchanged);
        assertTrue(r.anyResponded);
        assertFalse(r.offerDeletion());
    }
}
