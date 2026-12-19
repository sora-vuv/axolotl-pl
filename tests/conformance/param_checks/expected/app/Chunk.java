package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public record Chunk(int position, List<String> lines, @Nullable String origin) {
    /** Creates the record, checking the values of its fields. */
    public Chunk {
        Nulls.elements(lines, "lines");
    }
    /**
     * Returns a copy with {@code position} set to the given value.
     *
     * @param position the new value
     * @return the copy
     */
    public Chunk withPosition(int position) {
        return new Chunk(position, lines, origin);
    }
    /**
     * Returns a copy with {@code lines} set to the given value.
     *
     * @param lines the new value
     * @return the copy
     */
    public Chunk withLines(List<String> lines) {
        return new Chunk(position, lines, origin);
    }
    /**
     * Returns a copy with {@code origin} set to the given value.
     *
     * @param origin the new value
     * @return the copy
     */
    public Chunk withOrigin(@Nullable String origin) {
        return new Chunk(position, lines, origin);
    }
    public Chunk shifted(int by, String reason) {
        Nulls.param(reason, "reason");
        return new Chunk(position + by, lines, reason);
    }
    public record Box<T extends @Nullable Object>(T value, String label) {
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
    }
    public record Ranked<T extends Comparable<T>>(T value) {
        /** Creates the record, checking the values of its fields. */
        public Ranked {
            Nulls.param(value, "value");
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Ranked<T> withValue(T value) {
            return new Ranked<>(value);
        }
    }
    public record Rows<Id extends @Nullable Object, Key extends @org.jspecify.annotations.NonNull Id>(List<List<Key>> keys) {
        private static final class Checks$Rows {
            static final Nulls.Check keys = Nulls.collectionOf(Nulls.collectionOf(Nulls.REQUIRED));
        }
        /** Creates the record, checking the values of its fields. */
        public Rows {
            Nulls.nested(keys, "keys", Checks$Rows.keys);
        }
        /**
         * Returns a copy with {@code keys} set to the given value.
         *
         * @param keys the new value
         * @return the copy
         */
        public Rows<Id, Key> withKeys(List<List<Key>> keys) {
            return new Rows<>(keys);
        }
    }
    @SuppressWarnings("EffectivelyPrivate") private record Pair(String left, String right) {}
    public static int last(Chunk c) {
        Nulls.param(c, "c");
        return c.position() + c.lines().size() - 1;
    }
    public static <T extends @Nullable Object> T first(List<T> items, T fallback) {
        Nulls.param(items, "items");
        return (items.isEmpty() ? fallback : items.get(0));
    }
    public static <T extends Comparable<T>> T largest(T a, T b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return (a.compareTo(b) >= 0 ? a : b);
    }
    public static <Id extends @Nullable Object, Key extends @org.jspecify.annotations.NonNull Id> Key key(Key value) {
        Nulls.param(value, "value");
        return value;
    }
    public static <Key extends @org.jspecify.annotations.NonNull Id, Id extends @Nullable Object> Key reverse(Key value) {
        Nulls.param(value, "value");
        return value;
    }
    public static <Id extends @Nullable Object, Key extends @Nullable Id> Key optional(Key value) {
        return value;
    }
    public static String joined(String a, @Nullable String b, long count, boolean flag, double ratio) {
        Nulls.param(a, "a");
        return secret(a) + String.valueOf(b) + count + flag + ratio;
    }
    private static String secret(String text) {
        return new Pair(text, text).left();
    }
}
