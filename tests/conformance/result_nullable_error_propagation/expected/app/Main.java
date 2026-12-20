package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public static final class Flipped<A extends @Nullable Object, B extends @Nullable Object> extends HashMap<B, A> {
    }
    public static Result<Integer, List<@Nullable String>> simple(@Nullable String text, String digits) {
        Nulls.param(digits, "digits");
        final var $t1 = Attempts.attempt(() -> Integer.parseInt(digits), $ex1 -> Collections.singletonList(text));
        if ($t1.isErr()) return Attempts.propagate($t1);
        final var number = Attempts.unwrap($t1);
        return new Ok<>(number);
    }
    public static Flipped<@Nullable String, Integer> errorData(@Nullable String text) {
        final var errors = new Flipped<@Nullable String, Integer>();
        errors.put(1, text);
        return errors;
    }
    public static Result<Integer, Map<Integer, @Nullable String>> mapped(@Nullable String text, String digits) {
        Nulls.param(digits, "digits");
        final var $t1 = Attempts.attempt(() -> Integer.parseInt(digits), $ex1 -> errorData(text));
        if ($t1.isErr()) return Attempts.propagate($t1);
        final var number = Attempts.unwrap($t1);
        return new Ok<>(number);
    }
    public static Result<@Nullable List<@Nullable String>, List<@Nullable String>> nullableValue(@Nullable String text, String digits) {
        Nulls.param(digits, "digits");
        final var $t1 = Attempts.attempt(() -> Integer.parseInt(digits), $ex1 -> Collections.singletonList(text));
        if ($t1.isErr()) return Attempts.propagate($t1);
        final var number = Attempts.unwrap($t1);
        return new Ok<>(null);
    }
    public static Result<Integer, String> stars(@Nullable String text) {
        final var $t1 = Attempts.attempt(() -> Collections.singletonList(text), $ex1 -> "failed");
        if ($t1.isErr()) return Attempts.propagate($t1);
        final List<? extends @Nullable Object> values = Attempts.unwrap($t1);
        return new Ok<>(values.size());
    }
    public static Result<Integer, String> mixed(@Nullable String text) {
        final var $t1 = Attempts.attempt(() -> Collections.singletonMap(text, "value"), $ex1 -> "failed");
        if ($t1.isErr()) return Attempts.propagate($t1);
        final Map<@Nullable String, ? extends @Nullable Object> values = Attempts.unwrap($t1);
        return new Ok<>(values.size());
    }
    public static Result<Integer, List<? extends @Nullable Object>> wildcard(@Nullable String text, String digits) {
        Nulls.param(digits, "digits");
        final var $t1 = Attempts.attempt(() -> Integer.parseInt(digits), $ex1 -> Collections.singletonList(text));
        if ($t1.isErr()) return Attempts.propagate($t1);
        final var number = Attempts.unwrap($t1);
        return new Ok<>(number);
    }
    public static <T extends @Nullable Object, E extends @Nullable Object> Result<T, E> generic(Result<T, E> outcome) {
        Nulls.param(outcome, "outcome");
        final var $t1 = outcome;
        if ($t1.isErr()) return Attempts.propagate($t1);
        final var value = Attempts.unwrap($t1);
        return new Ok<>(value);
    }
    public static int listError(Result<Integer, List<@Nullable String>> value) {
        Nulls.param(value, "value");
        if (value instanceof Ok(var value$1)) {
            return -1;
        }
        final List<@Nullable String> errors = Attempts.unwrapError(value);
        final var $t1 = Nulls.map(errors.get(0), $n1 -> $n1.length());
        return Nulls.or($t1, 0);
    }
    public static int mapError(Result<Integer, Map<Integer, @Nullable String>> value) {
        Nulls.param(value, "value");
        if (value instanceof Ok(var value$1)) {
            return -1;
        }
        final Map<Integer, @Nullable String> errors = Attempts.unwrapError(value);
        final var $t1 = Nulls.map(errors.get(1), $n1 -> $n1.length());
        return Nulls.or($t1, 0);
    }
    public static int unknownError(Result<Integer, List<? extends @Nullable Object>> value) {
        Nulls.param(value, "value");
        if (value instanceof Ok(var value$1)) {
            return -1;
        }
        final List<? extends @Nullable Object> errors = Attempts.unwrapError(value);
        return errors.size();
    }
    public static int shown(Result<Integer, String> value) {
        Nulls.param(value, "value");
        return (value instanceof Ok(var value$1) ? value$1 : Integer.valueOf(-1));
    }
    public static void main(String[] args) {
        System.out.println(listError(simple(null, "invalid")));
        System.out.println(listError(simple("word", "invalid")));
        System.out.println(listError(simple(null, "1")));
        System.out.println(mapError(mapped(null, "invalid")));
        System.out.println(mapError(mapped("word", "invalid")));
        System.out.println(mapError(mapped(null, "1")));
        final var nullable = nullableValue(null, "1");
        System.out.println((nullable instanceof Ok(var nullable$1) ? nullable$1 == null : false));
        System.out.println(shown(stars(null)));
        System.out.println(listError(generic(simple(null, "invalid"))));
        final var unknown = wildcard(null, "invalid");
        System.out.println(unknownError(unknown));
        System.out.println(shown(mixed(null)));
    }
}
