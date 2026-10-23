package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.function.Supplier;

@NullMarked public record Pair<T extends Comparable<Pair.Part>>(Part part, @Nullable T other) implements Supplier<Pair.Part> {
    /** Creates the record, checking the values of its fields. */
    public Pair {
        Nulls.param(part, "part");
    }
    /**
     * Returns a copy with {@code part} set to the given value.
     *
     * @param part the new value
     * @return the copy
     */
    public Pair<T> withPart(Part part) {
        return new Pair<>(part, other);
    }
    /**
     * Returns a copy with {@code other} set to the given value.
     *
     * @param other the new value
     * @return the copy
     */
    public Pair<T> withOther(@Nullable T other) {
        return new Pair<>(part, other);
    }
    @Override public Part get() {
        return part;
    }
    public record Part(int n) implements Comparable<Part> {
        /**
         * Returns a copy with {@code n} set to the given value.
         *
         * @param n the new value
         * @return the copy
         */
        public Part withN(int n) {
            return new Part(n);
        }
        @Override public int compareTo(Part other) {
            Nulls.param(other, "other");
            return Integer.compare(n, other.n());
        }
    }
}
