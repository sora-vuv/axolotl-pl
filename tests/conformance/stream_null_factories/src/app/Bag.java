package app;

public interface Bag<T> extends java.util.List<T> {
    static <T> java.util.List<T> of(T item) {
        return java.util.Collections.singletonList(item);
    }
}
