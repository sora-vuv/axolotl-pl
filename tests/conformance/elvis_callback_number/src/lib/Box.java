package lib;

import java.util.List;
import java.util.function.Function;
import java.util.function.IntSupplier;
import org.jspecify.annotations.Nullable;

public final class Box {
    public static <T> @Nullable T read(boolean present, Function<String, T> parse) {
        return present ? parse.apply("37") : null;
    }

    public static <T> @Nullable T missing(Function<String, String> key) { return null; }

    public static <T> List<T> provide() { return List.of(); }

    public static long combine(List<String> names, long count) { return names.size() + count; }

    public static byte small(Function<String, String> f) { return 7; }

    public static short medium(Function<String, String> f) { return 9; }

    public static String current = "abc";

    public static Integer change(Function<String, String> f) {
        current = f.apply("x");
        return 0;
    }

    public static int use(IntSupplier length, int n) { return length.getAsInt() + n; }
}
