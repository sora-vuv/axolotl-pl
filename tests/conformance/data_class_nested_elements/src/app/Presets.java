package app;

import java.util.List;

// A default method makes the JVM initialize this interface before Grid's static fields.
public interface Presets {
    Grid FIRST = new Grid(List.of(List.of("first")));

    default String summary() {
        return FIRST.cells().getFirst().getFirst();
    }
}
