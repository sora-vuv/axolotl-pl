package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public record Grid(List<List<String>> cells) implements Presets {
    private static final class Checks$Grid {
        static final Nulls.Check cells = Nulls.collectionOf(Nulls.collectionOf(Nulls.REQUIRED));
    }
    /** Creates the record, checking the values of its fields. */
    public Grid {
        Nulls.nested(cells, "cells", Checks$Grid.cells);
    }
    /**
     * Returns a copy with {@code cells} set to the given value.
     *
     * @param cells the new value
     * @return the copy
     */
    public Grid withCells(List<List<String>> cells) {
        return new Grid(cells);
    }
    public static final Grid basic = new Grid(List.of(List.of("local")));
}
