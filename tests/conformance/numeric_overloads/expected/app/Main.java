package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.function.IntUnaryOperator;
import library.Numbers;
import static library.Numbers.external;

@NullMarked public final class Main extends Numbers {
    public static int value(float x) {
        return Math.round(x);
    }
    public static int value(int x) {
        return x;
    }
    public static String first(long x) {
        return "long";
    }
    public static String first(int x) {
        return "int";
    }
    public static String second(int x) {
        return "int";
    }
    public static String second(long x) {
        return "long";
    }
    public static String boxed(@Nullable Long x) {
        return "long";
    }
    public static String boxed(@Nullable Integer x) {
        return "int";
    }
    public static String kind(@Nullable Float x) {
        return "float";
    }
    public static String kind(Number x) {
        Nulls.param(x, "x");
        return "number";
    }
    public static String many(@Nullable Long... xs) {
        java.util.List<@Nullable Long> xs$ = Nulls.varargs(xs);
        return "long " + xs$.size();
    }
    public static String many(int... xs) {
        java.util.List<Integer> xs$ = Nulls.varargs(xs);
        return "int " + xs$.size();
    }
    public static String label(String n, String tag) {
        Nulls.param(n, "n");
        Nulls.param(tag, "tag");
        return tag + n;
    }
    public static String label(@Nullable Long n, String tag) {
        Nulls.param(tag, "tag");
        return tag + Nulls.or(n, 0L);
    }
    public static String label(@Nullable Long n, int tag) {
        return tag + " " + Nulls.or(n, 0L);
    }
    public static int count(@Nullable Long n) {
        return 1;
    }
    public static int countText(@Nullable Long n) {
        return 1;
    }
    public static long total(@Nullable Long n) {
        return Nulls.or(n, 0L);
    }
    public static long total(@Nullable Long a, @Nullable Long b) {
        return Nulls.or(a, 0L) + Nulls.or(b, 0L);
    }
    public static double amount(double n) {
        return n;
    }
    public static long exact(long n) {
        return n;
    }
    public static String local(@Nullable Long n) {
        return "outer";
    }
    public static final class Scope extends Numbers {
        public String local(long n) {
            return "wide";
        }
        public String local(int n) {
            return "inner";
        }
        public String check() {
            return local(7) + " " + inherited(7);
        }
    }
    public static int inherited(@Nullable Long n) {
        return 3;
    }
    public static void main(String[] args) {
        final IntUnaryOperator read = Main::value;
        System.out.println(value(16_777_217));
        System.out.println(Main.value(16_777_217));
        System.out.println(read.applyAsInt(16_777_217));
        System.out.println(first(7) + " " + second(-7) + " " + first(7L));
        System.out.println(boxed(7) + " " + boxed(7L) + " " + kind(7));
        System.out.println(many(1, 2) + " " + many(1L, 2L));
        System.out.println(label(-7L, "id ") + " " + label(7L, 2));
        System.out.println(count(7) + " " + count(7L) + " " + countText(7L) + " " + total(7L));
        System.out.println(total(7L, 8L));
        System.out.println(amount(-0.0) + " " + exact(-2147483648L) + " " + exact(2147483648L));
        System.out.println(new Scope().check());
        System.out.println(external(7) + " " + Numbers.external(7));
    }
}
