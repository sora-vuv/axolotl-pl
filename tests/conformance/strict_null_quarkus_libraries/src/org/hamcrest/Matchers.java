package org.hamcrest;

import java.util.Collection;

// Stands in for Hamcrest's class of the same name.
public class Matchers {
    public static <T> Matcher<T> equalTo(T operand) {
        throw new UnsupportedOperationException();
    }

    public static <T> Matcher<Iterable<? super T>> hasItem(T item) {
        throw new UnsupportedOperationException();
    }

    public static <E> Matcher<Collection<? extends E>> hasSize(int size) {
        throw new UnsupportedOperationException();
    }
}
