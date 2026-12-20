package org.junit;

public class Assert {

    public interface ThrowingRunnable {
        void run() throws Throwable;
    }

    public static <T extends Throwable> T assertThrows(Class<T> expected, ThrowingRunnable runnable) {
        try {
            runnable.run();
        } catch (Throwable thrown) {
            if (expected.isInstance(thrown)) {
                return expected.cast(thrown);
            }
            throw new AssertionError(thrown);
        }
        throw new AssertionError("nothing was thrown");
    }
}
