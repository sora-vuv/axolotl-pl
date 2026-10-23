package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.HashMap;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public static boolean nullable(Map<String, Integer> m, @Nullable Integer n, @Nullable Integer k) {
        Nulls.param(m, "m");
        return java.util.Objects.equals(m.get("a"), 1) || java.util.Objects.equals(n, 2) || java.util.Objects.equals(n, k);
    }
    public static boolean local(Map<String, Integer> m) {
        Nulls.param(m, "m");
        final var found = m.get("a");
        return java.util.Objects.equals(found, 1);
    }
    public static void main(String[] args) {
        final var m = new HashMap<String, Integer>();
        System.out.println(nullable(m, null, null));
        System.out.println(nullable(m, null, 3));
        System.out.println(nullable(m, 1000, 1001));
        System.out.println(nullable(m, 1000, 1000));
        System.out.println(nullable(m, 2, 3));
        m.put("a", 1);
        System.out.println(nullable(m, null, 3));
        System.out.println(local(m));
        m.put("a", 1000);
        System.out.println(local(m));
    }
}
