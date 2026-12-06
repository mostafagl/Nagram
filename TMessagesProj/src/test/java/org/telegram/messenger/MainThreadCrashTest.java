package org.telegram.messenger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MainThreadCrashTest {

    private Thread.UncaughtExceptionHandler saved;
    private final List<String> calls = new ArrayList<>();

    @Before
    public void save() {
        saved = Thread.getDefaultUncaughtExceptionHandler();
    }

    @After
    public void restore() {
        Thread.setDefaultUncaughtExceptionHandler(saved);
    }

    private MainThreadCrash handler() {
        return new MainThreadCrash((thread, error) -> calls.add("log " + error.getMessage()), () -> calls.add("kill"));
    }

    @Test
    public void aMainThreadCrashIsLoggedThenHandedToTheDefaultHandler() {
        final Throwable[] seen = new Throwable[1];
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            calls.add("default");
            seen[0] = error;
        });
        final RuntimeException error = new RuntimeException("boom");
        handler().uncaughtException(Thread.currentThread(), error);
        assertEquals(Arrays.asList("log boom", "default"), calls);
        assertSame(error, seen[0]);
    }

    @Test
    public void withoutADefaultHandlerTheProcessIsEnded() {
        Thread.setDefaultUncaughtExceptionHandler(null);
        handler().uncaughtException(Thread.currentThread(), new IllegalStateException("x"));
        assertEquals(Arrays.asList("log x", "kill"), calls);
    }

    @Test
    public void aFailingLogDoesNotKeepTheProcessAlive() {
        Thread.setDefaultUncaughtExceptionHandler(null);
        final MainThreadCrash crash = new MainThreadCrash((thread, error) -> {
            throw new RuntimeException("log failed");
        }, () -> calls.add("kill"));
        crash.uncaughtException(Thread.currentThread(), new RuntimeException("y"));
        assertEquals(Arrays.asList("kill"), calls);
    }
}
