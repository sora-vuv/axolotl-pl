package io.grpc;

/** `current()` never gives null; `getDeadline()` and `Key.get()` give null outside a call and are not annotated. */
public class Context {
    private static final Context ROOT = new Context();

    public static Context current() {
        return ROOT;
    }

    public static <T> Key<T> key(String name) {
        return new Key<>();
    }

    public Object getDeadline() {
        return null;
    }

    public static final class Key<T> {
        public T get() {
            return null;
        }
    }
}
