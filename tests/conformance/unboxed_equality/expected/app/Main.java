package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.HashMap;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public static boolean counted(Map<String, Integer> counts, String key) {
        Nulls.param(counts, "counts");
        Nulls.param(key, "key");
        return Nulls.equal(counts.get(key), 3);
    }
    public static boolean reversed(Map<String, Integer> counts, String key) {
        Nulls.param(counts, "counts");
        Nulls.param(key, "key");
        return Nulls.equal(3, counts.get(key));
    }
    public static boolean missing(Map<String, Integer> counts, String key) {
        Nulls.param(counts, "counts");
        Nulls.param(key, "key");
        return !Nulls.equal(counts.get(key), 3);
    }
    public static boolean sized(Map<String, Long> sizes, String key) {
        Nulls.param(sizes, "sizes");
        Nulls.param(key, "key");
        return Nulls.equal(sizes.get(key), 3L);
    }
    public static boolean big(Map<String, Long> sizes, String key, long limit) {
        Nulls.param(sizes, "sizes");
        Nulls.param(key, "key");
        return Nulls.equal(sizes.get(key), limit);
    }
    public static boolean flagged(Map<String, Boolean> flags, String key) {
        Nulls.param(flags, "flags");
        Nulls.param(key, "key");
        return Nulls.equal(flags.get(key), true);
    }
    public static boolean marked(Map<String, Character> marks, String key) {
        Nulls.param(marks, "marks");
        Nulls.param(key, "key");
        return Nulls.equal(marks.get(key), 'x');
    }
    public static void main(String[] args) {
        final var counts = new HashMap<String, Integer>();
        counts.put("a", 3);
        counts.put("b", 1000);
        System.out.println(counted(counts, "a"));
        System.out.println(counted(counts, "b"));
        System.out.println(counted(counts, "c"));
        System.out.println(reversed(counts, "a"));
        System.out.println(reversed(counts, "c"));
        System.out.println(missing(counts, "a"));
        System.out.println(missing(counts, "c"));
        final var sizes = new HashMap<String, Long>();
        sizes.put("a", 3L);
        sizes.put("b", 5000000000L);
        System.out.println(sized(sizes, "a"));
        System.out.println(sized(sizes, "c"));
        System.out.println(big(sizes, "b", 5000000000L));
        System.out.println(big(sizes, "c", 5000000000L));
        final var flags = new HashMap<String, Boolean>();
        flags.put("a", true);
        flags.put("b", false);
        System.out.println(flagged(flags, "a"));
        System.out.println(flagged(flags, "b"));
        System.out.println(flagged(flags, "c"));
        final var marks = new HashMap<String, Character>();
        marks.put("a", 'x');
        marks.put("b", 'y');
        System.out.println(marked(marks, "a"));
        System.out.println(marked(marks, "b"));
        System.out.println(marked(marks, "c"));
    }
}
