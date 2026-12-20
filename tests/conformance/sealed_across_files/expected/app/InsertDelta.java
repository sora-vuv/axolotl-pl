package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public record InsertDelta(List<String> lines) implements Delta {
    /** Creates the record, checking the values of its fields. */
    public InsertDelta {
        Nulls.elements(lines, "lines");
    }
    /**
     * Returns a copy with {@code lines} set to the given value.
     *
     * @param lines the new value
     * @return the copy
     */
    public InsertDelta withLines(List<String> lines) {
        return new InsertDelta(lines);
    }
}
