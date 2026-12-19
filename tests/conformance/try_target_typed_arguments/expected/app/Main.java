package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static Result<Integer, String> ok(int v) {
        return new Ok<>(v);
    }
    public static int two() {
        return 2;
    }
    public static String take(Result<Integer, String> r, int n) {
        Nulls.param(r, "r");
        return r.toString() + n;
    }
    public static int size(List<String> xs, int n) {
        Nulls.param(xs, "xs");
        return xs.size() + n;
    }
    public static Result<String, String> run() {
        final Result<Integer, String> $t1 = new Ok<>(two());
        final var $t2 = ok(3);
        if ($t2.isErr()) return Attempts.propagate($t2);
        final var x = take($t1, Attempts.unwrap($t2));
        final Result<Integer, String> $t3 = new Err<>("e" + two());
        final var $t4 = ok(4);
        if ($t4.isErr()) return Attempts.propagate($t4);
        final var y = take($t3, Attempts.unwrap($t4));
        final List<String> $t5 = List.of();
        final var $t6 = ok(1);
        if ($t6.isErr()) return Attempts.propagate($t6);
        final var a = size($t5, Attempts.unwrap($t6));
        final List<String> $t7 = new ArrayList<>();
        final var $t8 = ok(2);
        if ($t8.isErr()) return Attempts.propagate($t8);
        final var b = size($t7, Attempts.unwrap($t8));
        return new Ok<>(x + y + a + b);
    }
    public static void main(String[] args) {
        System.out.println(run());
    }
}
