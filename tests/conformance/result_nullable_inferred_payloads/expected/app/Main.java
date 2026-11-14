package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public static Result<Integer, String> checked(@Nullable String text) {
        final var $t1 = Attempts.attempt(() -> Collections.singletonList(text), $ex1 -> "failed");
        if ($t1.isErr()) return Attempts.propagate($t1);
        final List<@Nullable String> values = Attempts.unwrap($t1);
        final var $t2 = Nulls.map(values.get(0), $n1 -> $n1.length());
        return new Ok<>(Nulls.or($t2, 0));
    }
    public static Result<Integer, String> nested(@Nullable String text) {
        final var $t1 = Attempts.attempt(() -> Map.of("k", Collections.singletonList(text)), $ex1 -> "failed");
        if ($t1.isErr()) return Attempts.propagate($t1);
        final Map<String, List<@Nullable String>> values = Attempts.unwrap($t1);
        final var inner = values.get("k");
        if (inner == null) {
            return new Err<>("missing");
        }
        final var $t2 = Nulls.map(inner.get(0), $n1 -> $n1.length());
        return new Ok<>(Nulls.or($t2, 0));
    }
    public static int error(@Nullable String text, String digits) {
        Nulls.param(digits, "digits");
        final var outcome = Attempts.attempt(() -> Integer.parseInt(digits), $ex1 -> Collections.singletonList(text));
        if (outcome instanceof Ok(var outcome$1)) {
            return -1;
        }
        final List<@Nullable String> errors = Attempts.unwrapError(outcome);
        final var $t1 = Nulls.map(errors.get(0), $n1 -> $n1.length());
        return Nulls.or($t1, 0);
    }
    public static int shown(Result<Integer, String> value) {
        Nulls.param(value, "value");
        return (value instanceof Ok(var value$1) ? value$1 : Integer.valueOf(-1));
    }
    public static void main(String[] args) {
        System.out.println(shown(checked(null)));
        System.out.println(shown(checked("text")));
        System.out.println(shown(nested(null)));
        System.out.println(shown(nested("word")));
        System.out.println(error(null, "invalid"));
        System.out.println(error("word", "invalid"));
        System.out.println(error(null, "1"));
    }
}
