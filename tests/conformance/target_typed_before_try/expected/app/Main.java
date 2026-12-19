package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@NullMarked public final class Main {
    private Main() {}
    public static Result<Integer, String> g() {
        return new Ok<>(1);
    }
    public static int take(Optional<String> o, int n) {
        Nulls.param(o, "o");
        return n;
    }
    public static int sortBy(Comparator<String> c, int n) {
        Nulls.param(c, "c");
        return n;
    }
    public static int wrapped(Result<List<String>, String> r, int n) {
        Nulls.param(r, "r");
        return n;
    }
    public static int copied(List<String> xs, int n) {
        Nulls.param(xs, "xs");
        return n;
    }
    public static Result<Integer, String> sum() {
        final Optional<String> $t1 = Optional.empty();
        final var $t2 = g();
        if ($t2.isErr()) return Attempts.propagate($t2);
        final var a = take($t1, Attempts.unwrap($t2));
        final Comparator<String> $t3 = Comparator.naturalOrder();
        final var $t4 = g();
        if ($t4.isErr()) return Attempts.propagate($t4);
        final var b = sortBy($t3, Attempts.unwrap($t4));
        final Result<List<String>, String> $t5 = new Ok<>(List.of());
        final var $t6 = g();
        if ($t6.isErr()) return Attempts.propagate($t6);
        final var c = wrapped($t5, Attempts.unwrap($t6));
        final List<String> $t7 = new ArrayList<>(List.of());
        final var $t8 = g();
        if ($t8.isErr()) return Attempts.propagate($t8);
        final var d = copied($t7, Attempts.unwrap($t8));
        return new Ok<>(a + b + c + d);
    }
    public static void main(String[] args) {
        System.out.println(sum());
    }
}
