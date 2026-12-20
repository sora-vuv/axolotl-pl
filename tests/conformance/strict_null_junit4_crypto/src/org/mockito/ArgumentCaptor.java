package org.mockito;

public class ArgumentCaptor<T> {

    private T value;

    public static <U, S extends U> ArgumentCaptor<U> forClass(Class<S> type) {
        return new ArgumentCaptor<>();
    }

    public T capture() {
        return null;
    }

    public T getValue() {
        return value;
    }
}
