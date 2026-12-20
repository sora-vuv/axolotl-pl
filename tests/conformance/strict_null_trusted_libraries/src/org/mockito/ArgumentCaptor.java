package org.mockito;

public class ArgumentCaptor<T> {

    public static <U, S extends U> ArgumentCaptor<U> forClass(Class<S> type) {
        return new ArgumentCaptor<>();
    }

    public T getValue() {
        return null;
    }
}
