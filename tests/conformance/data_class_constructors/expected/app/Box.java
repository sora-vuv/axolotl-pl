package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public record Box<T>(T value, int count) {
    /** Creates the record, checking the values of its fields. */
    public Box {
        Nulls.param(value, "value");
    }
    public Box(T value) {
        this(Nulls.param(value, "value"), 1);
    }
    @SafeVarargs public Box(T... values) {
        this(Nulls.varargs(values, "values").get(0), Nulls.varargs(values, "values").size());
    }
    /**
     * Returns a copy with {@code value} set to the given value.
     *
     * @param value the new value
     * @return the copy
     */
    public Box<T> withValue(T value) {
        return new Box<>(value, count);
    }
    /**
     * Returns a copy with {@code count} set to the given value.
     *
     * @param count the new value
     * @return the copy
     */
    public Box<T> withCount(int count) {
        return new Box<>(value, count);
    }
}
