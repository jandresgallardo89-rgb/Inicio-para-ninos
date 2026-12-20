package app.miinicio.launcher;

/** Wall-clock time for all schedule and usage logic. Tests can pin it to a fixed moment. */
final class Clock {
    private static volatile long fixed = -1;

    private Clock() {
    }

    static long now() {
        long f = fixed;
        return f >= 0 ? f : System.currentTimeMillis();
    }

    /** Test hook: pin the clock (ms since epoch), or pass -1 to use the real time. */
    static void setForTests(long millis) {
        fixed = millis;
    }
}
