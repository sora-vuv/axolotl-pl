package org.junit.jupiter.api;

public class Assertions {

    public static void assertTrue(boolean condition) {
        if (!condition) {
            throw new AssertionError("expected true");
        }
    }

    public static <T> T assertInstanceOf(Class<T> type, Object value) {
        return type.cast(value);
    }
}
