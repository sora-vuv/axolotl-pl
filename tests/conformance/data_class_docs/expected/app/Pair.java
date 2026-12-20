package app;
import axl.lang.*;
import org.jspecify.annotations.*;

/**
 * A pair of values.
 * @param <A> the type parameter
 * @param <B> the type parameter
 * @param first The first value.
 * @param second The second value.
 */
@NullMarked public record Pair<A, B>(
        A first,
        B second) {
    /** Creates the record, checking the values of its fields. */
    public Pair {
        Nulls.param(first, "first");
        Nulls.param(second, "second");
    }
    /**
     * Returns a copy with {@code first} set to the given value.
     *
     * @param first the new value
     * @return the copy
     */
    public Pair<A, B> withFirst(A first) {
        return new Pair<>(first, second);
    }
    /**
     * Returns a copy with {@code second} set to the given value.
     *
     * @param second the new value
     * @return the copy
     */
    public Pair<A, B> withSecond(B second) {
        return new Pair<>(first, second);
    }
    /**
     * A box of one value.
     *
     * @param <T> what the box holds
     */
    public record Box<T>(T value) {
        /** Creates the record, checking the values of its fields. */
        public Box {
            Nulls.param(value, "value");
            if (value.toString().isEmpty()) {
                throw new IllegalArgumentException("empty");
            }
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Box<T> withValue(T value) {
            return new Box<>(value);
        }
    }
    public record Plain<T>(T value) {
        /** Creates the record, checking the values of its fields. */
        public Plain {
            Nulls.param(value, "value");
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Plain<T> withValue(T value) {
            return new Plain<>(value);
        }
    }
    /** Limits of a range. */
    public record Range(int low, @Nullable Integer high) {
        /**
         * Returns a copy with {@code low} set to the given value.
         *
         * @param low the new value
         * @return the copy
         */
        public Range withLow(int low) {
            return new Range(low, high);
        }
        /**
         * Returns a copy with {@code high} set to the given value.
         *
         * @param high the new value
         * @return the copy
         */
        public Range withHigh(@Nullable Integer high) {
            return new Range(low, high);
        }
    }
}
