package app;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class Incoming {
    public static void check() {
        var grid = new Grid(List.of(List.of("main")));
        System.out.println(grid + " " + Grid.basic + " " + grid.summary());
        var manifest = new Main.Manifest(List.of(List.of("Erin")), Map.of("south", List.of("Cork")), null);
        List<String> missing = Arrays.asList("Erin", null);
        receive(() -> manifest.withNotes(Arrays.asList(null, Collections.singletonMap("A", null))));
        receive(() -> manifest.withStops(List.of(missing)));
        receive(() -> manifest.withZones(Map.of("south", missing)));
        receive(() -> manifest.withNotes(Arrays.asList(null, Map.of("A", Arrays.asList(1, null)))));
        receive(() -> manifest.withNotes(List.of(Collections.singletonMap(null, List.of()))));
        receive(() -> new Main.Rows<>(List.of(missing)));
        receive(() -> new Main.Strict<>(List.of(missing)));
    }

    private static void receive(Supplier<?> create) {
        try {
            System.out.println("created " + create.get());
        } catch (NullPointerException failure) {
            System.out.println(failure.getMessage());
        }
    }
}
