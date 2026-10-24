package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@NullMarked public final class Main {
    private Main() {}
    public record Parsed<T extends @Nullable Object>(T value, int next) {
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Parsed<T> withValue(T value) {
            return new Parsed<>(value, next);
        }
        /**
         * Returns a copy with {@code next} set to the given value.
         *
         * @param next the new value
         * @return the copy
         */
        public Parsed<T> withNext(int next) {
            return new Parsed<>(value, next);
        }
    }
    public static final class Cell<T extends @Nullable Object> {
        public final T content;
        public Cell(T content) {
            this.content = content;
        }
        public String describe() {
            return "cell " + content;
        }
    }
    public interface Source<T extends @Nullable Object> {
        T get();
    }
    public static Parsed<String> parsed(String text) {
        Nulls.param(text, "text");
        return new Parsed<>(text, 1);
    }
    public static List<String> names() {
        return new ArrayList<>();
    }
    public static <K extends @Nullable Object, V extends @Nullable Object> Map<K, V> frozen(Map<K, V> m) {
        Nulls.param(m, "m");
        return Collections.unmodifiableMap(new HashMap<>(m));
    }
    public static void main(String[] args) {
        System.out.println(parsed("a"));
        final List<String> xs = new ArrayList<>();
        xs.add("x");
        System.out.println(xs);
        System.out.println(names());
        final var p = new Parsed<>("b", 2);
        System.out.println(p.value().length() + p.next());
        System.out.println(new Cell<>(5).describe());
        final Map<String, Integer> m = new HashMap<>();
        m.put("k", 1);
        System.out.println(frozen(m));
        final var entry = new AbstractMap.SimpleEntry<>("key", 3);
        System.out.println(entry.getKey() + entry.getValue());
        final var ref = new java.util.concurrent.atomic.AtomicReference<>("z");
        System.out.println(ref.get());
        final var other = new AtomicReference<String>("w");
        System.out.println(other.get());
        System.out.println(List.of(new Parsed<>(1, 0), new Parsed<>(2, 1)));
    }
}
