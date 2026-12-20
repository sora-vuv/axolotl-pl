package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Delta {
        List<String> lines();
        int position();
    }
    public record Insert(int position, List<String> lines) implements Delta {
        /** Creates the record, checking the values of its fields. */
        public Insert {
            Nulls.elements(lines, "lines");
        }
        /**
         * Returns a copy with {@code position} set to the given value.
         *
         * @param position the new value
         * @return the copy
         */
        public Insert withPosition(int position) {
            return new Insert(position, lines);
        }
        /**
         * Returns a copy with {@code lines} set to the given value.
         *
         * @param lines the new value
         * @return the copy
         */
        public Insert withLines(List<String> lines) {
            return new Insert(position, lines);
        }
    }
    public record Delete(int position, List<String> lines) implements Delta {
        /** Creates the record, checking the values of its fields. */
        public Delete {
            Nulls.elements(lines, "lines");
        }
        /**
         * Returns a copy with {@code position} set to the given value.
         *
         * @param position the new value
         * @return the copy
         */
        public Delete withPosition(int position) {
            return new Delete(position, lines);
        }
        /**
         * Returns a copy with {@code lines} set to the given value.
         *
         * @param lines the new value
         * @return the copy
         */
        public Delete withLines(List<String> lines) {
            return new Delete(position, lines);
        }
    }
    public interface Keyed<K extends @Nullable Object> {
        K key();
        @Nullable String label();
    }
    public record Entry(String key, String label) implements Keyed<String> {
        /** Creates the record, checking the values of its fields. */
        public Entry {
            Nulls.param(key, "key");
            Nulls.param(label, "label");
        }
        /**
         * Returns a copy with {@code key} set to the given value.
         *
         * @param key the new value
         * @return the copy
         */
        public Entry withKey(String key) {
            return new Entry(key, label);
        }
        /**
         * Returns a copy with {@code label} set to the given value.
         *
         * @param label the new value
         * @return the copy
         */
        public Entry withLabel(String label) {
            return new Entry(key, label);
        }
    }
    public static int size(Delta d) {
        Nulls.param(d, "d");
        switch (d) {
            case Insert d$1 -> {
                return d$1.lines().size();
            }
            case Delete d$2 -> {
                return -d$2.lines().size();
            }
        }
    }
    public static String describe(Keyed<String> k) {
        Nulls.param(k, "k");
        return k.key().toUpperCase() + " " + String.valueOf(k.label());
    }
    public static void main(String[] args) {
        final List<Delta> deltas = List.<Delta>of(new Insert(0, List.of("a", "b")), new Delete(3, List.of("c")));
        for (final var d : deltas) {
            System.out.println("" + d.position() + ": " + size(d));
        }
        System.out.println(describe(new Entry("key", "answer")));
    }
}
