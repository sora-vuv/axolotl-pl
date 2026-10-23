package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static boolean same(@Nullable Float x, @Nullable Float y) {
        return Nulls.same(x, y);
    }
    public static boolean sameDouble(@Nullable Double x, double y) {
        return Nulls.same(x, y) || Nulls.same(y, x);
    }
    public static boolean different(@Nullable Double x, @Nullable Double y) {
        return !Nulls.same(x, y);
    }
    public static void main(String[] args) {
        final double nan = 0.0 / 0.0;
        final double zero = 0.0;
        final double minusZero = -0.0;
        System.out.println(same(1.5f, 1.5f));
        System.out.println(same(1.5f, null));
        System.out.println(same(null, null));
        System.out.println(same(0.0f / 0.0f, 0.0f / 0.0f));
        System.out.println(sameDouble(nan, nan));
        System.out.println(sameDouble(zero, minusZero));
        System.out.println(sameDouble(null, 2.0));
        System.out.println(different(nan, nan));
        System.out.println(different(zero, minusZero));
        System.out.println(different(null, 1.0));
        System.out.println(different(null, null));
    }
}
