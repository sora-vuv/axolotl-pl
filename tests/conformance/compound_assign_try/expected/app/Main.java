package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static Result<Integer, String> bump(Box b) {
        Nulls.param(b, "b");
        b.value = 100;
        return new Ok<>(1);
    }
    public static Box target(Box b) {
        Nulls.param(b, "b");
        System.out.println("target");
        return b;
    }
    public static Result<Integer, String> reject(Box b) {
        Nulls.param(b, "b");
        b.value = 7;
        return new Err<>("stop");
    }
    public static Result<Integer, String> early(Box b) {
        Nulls.param(b, "b");
        var $t1 = b.value;
        final var $t2 = reject(b);
        if ($t2.isErr()) return Attempts.propagate($t2);
        $t1 -= Attempts.unwrap($t2) + b.value;
        b.value = $t1;
        return new Ok<>(b.value);
    }
    public static Result<Integer, String> divide(Box b) {
        Nulls.param(b, "b");
        var $t1 = b.value;
        final var $t2 = bump(b);
        if ($t2.isErr()) return Attempts.propagate($t2);
        $t1 /= Attempts.unwrap($t2) - 1;
        b.value = $t1;
        return new Ok<>(b.value);
    }
    public static Result<Integer, String> run() {
        final var b = new Box();
        var $t1 = b.value;
        final var $t2 = bump(b);
        if ($t2.isErr()) return Attempts.propagate($t2);
        $t1 += Attempts.unwrap($t2);
        b.value = $t1;
        System.out.println(b.value);
        final var c = new Box();
        final var $t3 = c.value;
        final var $t4 = bump(c);
        if ($t4.isErr()) return Attempts.propagate($t4);
        c.value = $t3 + Attempts.unwrap($t4);
        System.out.println(c.value);
        b.value = 2;
        final var $t5 = target(b);
        var $t6 = $t5.value;
        final var $t7 = bump(b);
        if ($t7.isErr()) return Attempts.propagate($t7);
        $t6 += Attempts.unwrap($t7) + b.value;
        $t5.value = $t6;
        System.out.println(b.value);
        System.out.println(early(b));
        System.out.println(b.value);
        try {
            System.out.println(divide(b));
        } catch (ArithmeticException e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("division failed");
        }
        System.out.println(b.value);
        return new Ok<>(0);
    }
    public static void main(String[] args) {
        System.out.println(run());
    }
}
