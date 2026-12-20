package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public record Box<T extends @Nullable Object>(T value, String label) {
    /** Creates the record, checking the values of its fields. */
    public Box {
        Nulls.param(label, "label");
    }
    /**
     * Returns a copy with {@code value} set to the given value.
     *
     * @param value the new value
     * @return the copy
     */
    public Box<T> withValue(T value) {
        return new Box<>(value, label);
    }
    /**
     * Returns a copy with {@code label} set to the given value.
     *
     * @param label the new value
     * @return the copy
     */
    public Box<T> withLabel(String label) {
        return new Box<>(value, label);
    }
    public static final class Holder<T extends @Nullable Object> {
        private final T item;
        public Holder(T item) {
            this.item = item;
        }
        public T get() {
            return item;
        }
    }
}
