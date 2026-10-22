package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.HashMap;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public static boolean same(Map<String, Integer> m) {
        Nulls.param(m, "m");
        final var a = java.util.Objects.requireNonNull(m.get("a"));
        final var b = java.util.Objects.requireNonNull(m.get("b"));
        return ((int) a) == ((int) b) && ((int) java.util.Objects.requireNonNull(m.get("a"))) == ((int) java.util.Objects.requireNonNull(m.get("b"))) && ((int) a) != 3;
    }
    public static void main(String[] args) {
        final var m = new HashMap<String, Integer>();
        m.put("a", 1000);
        m.put("b", 1000);
        System.out.println(same(m));
        m.put("b", 1001);
        System.out.println(same(m));
    }
}
