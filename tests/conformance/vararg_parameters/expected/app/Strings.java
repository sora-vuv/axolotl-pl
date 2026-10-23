package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;

@NullMarked public final class Strings {
    private Strings() {}
    public static String join(String separator, String... parts) {
        Nulls.param(separator, "separator");
        List<String> parts$ = Nulls.varargs(parts, "parts");
        return String.join(separator, parts$);
    }
    public static int sum(int... xs) {
        List<Integer> xs$ = Nulls.varargs(Nulls.param(xs, "xs"));
        var total = 0;
        for (final var x : xs$) {
            total += x;
        }
        return total;
    }
    @SafeVarargs public static <T extends @Nullable Object> List<T> listOf(T... items) {
        List<T> items$ = Nulls.varargs(Nulls.param(items, "items"));
        return items$;
    }
    public static long count(@Nullable String... names) {
        List<@Nullable String> names$ = Nulls.varargs(Nulls.param(names, "names"));
        return Nulls.nonNulls(names$.stream().filter(it -> it != null)).count();
    }
    public static String widths(@Nullable Long... sizes) {
        List<@Nullable Long> sizes$ = Nulls.varargs(Nulls.param(sizes, "sizes"));
        return sizes$.toString();
    }
    public static String widened() {
        return widths(2L, null);
    }
    public static String describe(String name) {
        Nulls.param(name, "name");
        return "one " + name;
    }
    public static String describe(String... names) {
        List<String> names$ = Nulls.varargs(names, "names");
        return "many " + names$.size();
    }
    public static String size(List<String> names) {
        Nulls.param(names, "names");
        return "list of " + names.size();
    }
    public static String size(String... names) {
        List<String> names$ = Nulls.varargs(names, "names");
        return "values " + names$.size();
    }
    private static int hidden(String... names) {
        List<String> names$ = Nulls.varargs(names);
        return names$.size();
    }
    public static int shown(String... names) {
        List<String> names$ = Nulls.varargs(names, "names");
        return hidden(Nulls.<String>spread(names$));
    }
    public static final class Tags {
        public final List<String> names;
        public Tags(List<String> names) {
            Nulls.param(names, "names");
            this.names = names;
        }
        public Tags(String... names) {
            this(Nulls.varargs(names, "names"));
        }
        public Tags with(String... more) {
            List<String> more$ = Nulls.varargs(more, "more");
            final var all = new ArrayList<String>(names);
            all.addAll(more$);
            return new Tags(all);
        }
    }
    public static final class Box<T extends @Nullable Object> {
        public final List<T> items;
        public Box(List<T> items) {
            Nulls.param(items, "items");
            this.items = items;
        }
        @SafeVarargs public Box(T... items) {
            this(Nulls.varargs(Nulls.param(items, "items")));
        }
        @SafeVarargs public final List<T> plus(T... more) {
            List<T> more$ = Nulls.varargs(Nulls.param(more, "more"));
            final var all = new ArrayList<T>(items);
            all.addAll(more$);
            return all;
        }
    }
    public interface Shout {
        String shout(String... words);
        default String twice(String... words) {
            List<String> words$ = Nulls.varargs(words, "words");
            return shout(Nulls.<String>spread(words$)) + shout(Nulls.<String>spread(words$));
        }
    }
    public record Prefix(String text) implements Shout {
        /** Creates the record, checking the values of its fields. */
        public Prefix {
            Nulls.param(text, "text");
        }
        /**
         * Returns a copy with {@code text} set to the given value.
         *
         * @param text the new value
         * @return the copy
         */
        public Prefix withText(String text) {
            return new Prefix(text);
        }
        @Override public String shout(String... words) {
            List<String> words$ = Nulls.varargs(words, "words");
            return text + String.join(" ", words$).toUpperCase();
        }
    }
    public enum Level implements Shout {
        LOW, HIGH;
        @Override public String shout(String... words) {
            List<String> words$ = Nulls.varargs(words, "words");
            return name() + ":" + words$.size();
        }
    }
    public static int objects(Object... values) {
        List<Object> values$ = Nulls.varargs(values, "values");
        return values$.size();
    }
    /**
     * The lengths of the words, each with the number of words added.
     *
     * @param words the words, as many as there are
     */
    public static List<Integer> lengths(String... words) {
        List<String> words$ = Nulls.varargs(words, "words");
        return words$.stream().map(Nulls.nonNull(w -> w.length() + words$.size())).toList();
    }
}
