package org.telegram.messenger;

/**
 * What happens when the main thread throws.
 *
 * The thread is gone either way: its looper does not run again. A handler that only logs leaves the process alive
 * with nothing to draw its windows, so the app sits on its launch screen, and every start that hits the same error
 * looks the same (a force stop does not help). The system's default handler reports the crash and ends the process,
 * so the next start is a clean one. This one logs, then hands the error to the default handler.
 */
public final class MainThreadCrash implements Thread.UncaughtExceptionHandler {

    public interface Log {
        void crash(Thread thread, Throwable error);
    }

    public interface Kill {
        void now();
    }

    private final Log log;
    private final Kill kill;

    public MainThreadCrash(Log log, Kill kill) {
        this.log = log;
        this.kill = kill;
    }

    /** Sets the handler on the calling thread (the main thread, from Application.attachBaseContext). */
    public static void install() {
        Thread.currentThread().setUncaughtExceptionHandler(new MainThreadCrash(
                (thread, error) -> android.util.Log.e("nagram", "from " + thread, error),
                () -> {
                    android.os.Process.killProcess(android.os.Process.myPid());
                    System.exit(10);
                }));
    }

    @Override
    public void uncaughtException(Thread thread, Throwable error) {
        try {
            log.crash(thread, error);
        } catch (Throwable ignore) {

        }
        // Read now, not when installed: what is set later (crash logging in BuildVars) wraps the system's handler.
        final Thread.UncaughtExceptionHandler fallback = Thread.getDefaultUncaughtExceptionHandler();
        if (fallback != null && fallback != this) {
            fallback.uncaughtException(thread, error);
            return;
        }
        kill.now();
    }
}
