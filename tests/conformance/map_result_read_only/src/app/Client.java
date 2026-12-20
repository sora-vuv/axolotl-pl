package app;

import java.util.ArrayList;
import java.util.List;

public final class Client {
    private static void readOnly(Runnable mutation) {
        try {
            mutation.run();
            throw new AssertionError("mapResult exposed its mutable list");
        } catch (UnsupportedOperationException expected) {
            // Same contract as a pipe ending in map.
        }
    }

    public static void main(String[] args) {
        var ids = Orders.ids(List.of("11", "12")).orElseThrow();
        readOnly(() -> ids.add(99));
        readOnly(() -> ids.set(0, 99));
        readOnly(() -> ids.subList(0, 1).clear());
        var empty = Orders.ids(List.of()).orElseThrow();
        readOnly(() -> empty.add(1));
        var copy = new ArrayList<>(ids);
        copy.add(13);
        System.out.println(ids);
        System.out.println(copy);

        var labels = Orders.labels(List.of("11", "0", "12")).orElseThrow();
        readOnly(() -> labels.remove(1));
        System.out.println(labels);
        System.out.println(Orders.labels(List.of("bad", "worse")));
    }
}
