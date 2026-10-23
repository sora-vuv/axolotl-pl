package lib;

import java.util.Collection;
import java.util.List;

// Java code without nullness annotations.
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

    public static Matcher<List<String>> names() {
        throw new UnsupportedOperationException();
    }

    public static List<List<String>> rows() {
        throw new UnsupportedOperationException();
    }
}
