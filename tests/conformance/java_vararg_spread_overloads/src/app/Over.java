package app;

import java.util.List;
import org.jspecify.annotations.NonNull;

public final class Over {
    private static String describe(String selected, Object[] xs) {
        return selected + " " + xs.getClass().getSimpleName() + " " + xs.length;
    }

    public static String objectFirst(Object... xs) { return describe("objects", xs); }
    public static String objectFirst(String... xs) { return describe("strings", xs); }
    public static String stringFirst(String... xs) { return describe("strings", xs); }
    public static String stringFirst(Object... xs) { return describe("objects", xs); }

    public static String staticFirst(Object... xs) { return describe("static", xs); }
    public String staticFirst(String... xs) { return describe("instance", xs); }
    public String instanceFirst(String... xs) { return describe("instance", xs); }
    public static String instanceFirst(Object... xs) { return describe("static", xs); }

    public static String store(Object... xs) { return describe("objects", xs); }
    public static String store(CharSequence... xs) {
        xs[0] = new StringBuilder();
        return describe("sequences", xs);
    }

    public static String prefixed(String label, Object... xs) {
        xs[0] = 1;
        return describe(label, xs);
    }
    public static String prefixed(int label, String... xs) { return describe("wrong", xs); }

    public static String erasedPrefix(List<String> label, Object... xs) { return prefixed("prefix", xs); }
    public static String erasedPrefix(List<Integer> label, String... xs) { return describe("wrong", xs); }

    public static String erasedElement(Object... xs) { return prefixed("nested", xs); }
    @SafeVarargs
    public static String erasedElement(List<Integer>... xs) { return "wrong"; }

    public static @NonNull String boxedFirst(Integer... xs) { return "boxed " + xs[0]; }
    public static @NonNull String boxedFirst(int... xs) { return "primitive " + xs[0]; }

    public static String numbers(String label, long... xs) { return label + " " + xs.getClass().getSimpleName(); }
    public static String numbers(String label, int... xs) { return label + " " + xs.getClass().getSimpleName(); }
    public static String numbers(String label, Integer... xs) { return label + " " + xs.getClass().getSimpleName(); }
}
