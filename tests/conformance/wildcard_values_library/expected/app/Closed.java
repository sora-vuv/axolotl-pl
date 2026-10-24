package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public record Closed<T>(T value) {
    /** Creates the record, checking the values of its fields. */
    public Closed {
        Nulls.param(value, "value");
    }
    /**
     * Returns a copy with {@code value} set to the given value.
     *
     * @param value the new value
     * @return the copy
     */
    public Closed<T> withValue(T value) {
        return new Closed<>(value);
    }
}
