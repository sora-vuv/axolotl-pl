package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.math.BigDecimal;

@NullMarked public final class Main {
    private Main() {}
    public static int sum(Result<Integer, String> a, Result<Integer, String> b, boolean stop) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        if (a instanceof Err(var a$1) || b instanceof Err(var b$2) || stop) {
            return 0;
        }
        return Attempts.unwrap(a) + Attempts.unwrap(b);
    }
    public static int checked(Result<Integer, String> a) {
        Nulls.param(a, "a");
        if (a instanceof Err(var a$1) || Attempts.unwrap(a) < 0) {
            return 0;
        }
        return Attempts.unwrap(a);
    }
    public static int negated(Result<Integer, String> a) {
        Nulls.param(a, "a");
        return (!(a instanceof Err(var a$1)) ? Attempts.unwrap(a) : a$1.length());
    }
    public static String error(Result<Integer, String> a, boolean stop) {
        Nulls.param(a, "a");
        if (a instanceof Ok(var a$1) || stop) {
            return "-";
        }
        return Attempts.unwrapError(a);
    }
    public static int nullable(@Nullable Result<Integer, String> a, boolean stop) {
        if (a == null || a instanceof Err(var a$1) || stop) {
            return 0;
        }
        return Attempts.unwrap(a);
    }
    public static int local(String text) {
        Nulls.param(text, "text");
        final var parsed = Attempts.attempt(() -> Integer.parseInt(text), $ex1 -> "invalid");
        if (parsed instanceof Err(var parsed$1) || text.isEmpty()) {
            return 0;
        }
        return Attempts.unwrap(parsed);
    }
    public static void main(String[] args) {
        System.out.println(sum(new Ok<>(2), new Ok<>(3), false));
        System.out.println(sum(new Err<>("a"), new Ok<>(3), false));
        System.out.println(sum(new Ok<>(2), new Err<>("b"), false));
        System.out.println(sum(new Ok<>(2), new Ok<>(3), true));
        System.out.println(checked(new Ok<>(7)));
        System.out.println(checked(new Ok<>(-1)));
        System.out.println(checked(new Err<>("bad")));
        System.out.println(negated(new Ok<>(9)));
        System.out.println(negated(new Err<>("bad")));
        System.out.println(error(new Err<>("message"), false));
        System.out.println(error(new Ok<>(2), false));
        System.out.println(nullable(null, false));
        System.out.println(nullable(new Err<>("bad"), false));
        System.out.println(nullable(new Ok<>(11), false));
        System.out.println(local("17"));
        System.out.println(local("oops"));
        System.out.println(NarrowingOr.negative(new Ok<>(new BigDecimal("-1"))));
        System.out.println(NarrowingOr.negative(new Ok<>(new BigDecimal("1"))));
        System.out.println(NarrowingOr.negative(new Err<>("bad")));
    }
}
