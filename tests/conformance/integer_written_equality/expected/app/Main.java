package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static boolean same(Integer a, Integer b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return java.util.Objects.equals(a, b);
    }
    public static boolean differ(java.lang.Long a, java.lang.Long b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return !java.util.Objects.equals(a, b);
    }
    public static void main(String[] args) {
        System.out.println(same(1000, 1000));
        System.out.println(differ(5000000000L, 5000000000L));
    }
}
