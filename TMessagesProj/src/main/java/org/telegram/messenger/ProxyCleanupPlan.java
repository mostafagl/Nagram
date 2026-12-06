package org.telegram.messenger;

import java.util.ArrayList;
import java.util.List;

/**
 * The decision behind "delete configs without ping" (ProxyListActivity), kept apart from the UI so that it is tested.
 * A config is offered for deletion only when two valid checks of the same, unchanged config got no answer, and only
 * when some config did answer (otherwise the network, not the configs, is the likely problem). An inconclusive check
 * (not in a pass's measured list, see ManualProxyChecks) or a config changed or removed meanwhile is skipped: never
 * counted as a failure and never a reason to stop the cleanup of the others.
 */
public final class ProxyCleanupPlan<T> {

    public interface Test<T> {
        boolean test(T item);
    }

    /** The configs that answered the first pass, those to check a second time, and how many were skipped. */
    public final List<T> firstResponded = new ArrayList<>();
    public final List<T> firstFailed = new ArrayList<>();
    public final int firstSkipped;

    private ProxyCleanupPlan(List<T> scope, List<T> measured, Test<T> unchanged, Test<T> responded) {
        for (T item : measured) {
            if (!has(scope, item) || !unchanged.test(item) || has(firstResponded, item) || has(firstFailed, item)) continue;
            if (responded.test(item)) firstResponded.add(item);
            else firstFailed.add(item);
        }
        firstSkipped = scope.size() - firstResponded.size() - firstFailed.size();
    }

    public static <T> ProxyCleanupPlan<T> firstPass(List<T> scope, List<T> measured, Test<T> unchanged, Test<T> responded) {
        return new ProxyCleanupPlan<>(scope, measured, unchanged, responded);
    }

    /** No second pass is needed when nothing failed the first one. */
    public boolean needsSecondPass() {
        return !firstFailed.isEmpty();
    }

    /** The outcome without a second pass (nothing failed the first one). */
    public Result<T> withoutSecondPass(Test<T> unchanged) {
        return secondPass(new ArrayList<>(), unchanged, item -> false);
    }

    /** The outcome after the second pass over firstFailed: `retested` holds the configs it measured. */
    public Result<T> secondPass(List<T> retested, Test<T> unchanged, Test<T> responded) {
        Result<T> result = new Result<>();
        for (T item : firstResponded) {
            if (unchanged.test(item)) result.anyResponded = true;
        }
        int verified = 0;
        for (T item : retested) {
            if (!has(firstFailed, item) || !unchanged.test(item) || has(result.failedTwice, item)) continue;
            verified++;
            if (responded.test(item)) result.anyResponded = true;
            else result.failedTwice.add(item);
        }
        result.skipped = firstSkipped + (needsSecondPass() ? firstFailed.size() - verified : 0);
        return result;
    }

    // By identity: two configs with the same settings are still two entries of the list.
    private static <T> boolean has(List<T> list, T item) {
        for (T x : list) if (x == item) return true;
        return false;
    }

    public static final class Result<T> {
        public final List<T> failedTwice = new ArrayList<>();
        public int skipped;
        public boolean anyResponded;

        /** Deletion is offered (and still needs the user's confirmation) only for configs that failed twice, and
         *  only when another config answered. */
        public boolean offerDeletion() {
            return anyResponded && !failedTwice.isEmpty();
        }
    }
}
