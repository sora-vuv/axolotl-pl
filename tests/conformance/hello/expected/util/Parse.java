package util;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Parse {
    private Parse() {}
    public static Result<Integer, String> parse(String s) {
        Nulls.param(s, "s");
        return Attempts.attempt(() -> Integer.parseInt(s), e -> "not a number: " + s + " (" + Nulls.or(e.getMessage(), () -> "") + ")");
    }
    private static int twice(int n) {
        return n * 2;
    }
    public static Result<Integer, String> doubled(String s) {
        Nulls.param(s, "s");
        final var $t1 = parse(s);
        if ($t1.isErr()) return Attempts.propagate($t1);
        final var n = Attempts.unwrap($t1);
        return new Ok<>(twice(n));
    }
}
