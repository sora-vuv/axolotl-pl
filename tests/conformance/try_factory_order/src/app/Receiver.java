package app;

import java.util.List;
import java.util.Set;

public final class Receiver {
    public static Receiver open(List<String> xs) {
        xs.add("receiver");
        return new Receiver();
    }

    public static <T> List<T> copyOf(List<? extends T> xs) {
        System.out.println("copyOf " + xs);
        return List.copyOf(xs);
    }

    public static <T> List<T> of(List<? extends T> xs) {
        System.out.println("of " + xs);
        return List.copyOf(xs);
    }

    public static int consume(Set<Integer> keys, int n) {
        return keys.size() + n;
    }

    public String take(List<Object> snapshot, int after) {
        return snapshot + " -> " + after;
    }
}
