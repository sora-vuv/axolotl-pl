package org.mockito;

public class Mockito {

    public static <T> T mock(Class<T> type) {
        throw new UnsupportedOperationException();
    }

    public static <T> T verify(T mock) {
        return mock;
    }
}
