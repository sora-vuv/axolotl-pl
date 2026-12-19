package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.IOException;
import java.io.StringReader;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@NullMarked public final class Main {
    private Main() {}
    public static @Nullable String error(@Nullable String text, AtomicInteger calls) {
        Nulls.param(calls, "calls");
        calls.incrementAndGet();
        return text;
    }
    public static Result<Integer, @Nullable String> parse(@Nullable String text, String digits, AtomicInteger calls) {
        Nulls.param(digits, "digits");
        Nulls.param(calls, "calls");
        final java.util.function.Function<java.lang.Exception, @Nullable String> $t1 = $ex1 -> {
            final @Nullable String $t2 = error(text, calls);
            return $t2;
        };
        final var $t3 = Attempts.attempt(() -> Integer.parseInt(digits), $t1);
        if ($t3.isErr()) return Attempts.propagate($t3);
        final var number = Attempts.unwrap($t3);
        return new Ok<>(number);
    }
    public static Result<Integer, @Nullable Integer> numeric(@Nullable Integer error, String digits) {
        Nulls.param(digits, "digits");
        final java.util.function.Function<java.lang.Exception, @Nullable Integer> $t1 = $ex1 -> {
            final @Nullable Integer $t2 = error;
            return $t2;
        };
        final var $t3 = Attempts.attempt(() -> Integer.parseInt(digits), $t1);
        if ($t3.isErr()) return Attempts.propagate($t3);
        final var number = Attempts.unwrap($t3);
        return new Ok<>(number);
    }
    public static Result<Integer, @Nullable List<@Nullable String>> nested(@Nullable String text, String digits) {
        Nulls.param(digits, "digits");
        final java.util.function.Function<java.lang.Exception, @Nullable List<@Nullable String>> $t1 = $ex1 -> {
            final @Nullable List<@Nullable String> $t2 = Collections.singletonList(text);
            return $t2;
        };
        final var $t3 = Attempts.attempt(() -> Integer.parseInt(digits), $t1);
        if ($t3.isErr()) return Attempts.propagate($t3);
        final var number = Attempts.unwrap($t3);
        return new Ok<>(number);
    }
    public static <E extends @Nullable Object> Result<Integer, @Nullable E> generic(@Nullable E error, String digits) {
        Nulls.param(digits, "digits");
        final java.util.function.Function<java.lang.Exception, @Nullable E> $t1 = $ex1 -> {
            final @Nullable E $t2 = error;
            return $t2;
        };
        final var $t3 = Attempts.attempt(() -> Integer.parseInt(digits), $t1);
        if ($t3.isErr()) return Attempts.propagate($t3);
        final var number = Attempts.unwrap($t3);
        return new Ok<>(number);
    }
    public static Result<Integer, @Nullable String> closed(StringReader reader) {
        Nulls.param(reader, "reader");
        final java.util.function.Function<IOException, @Nullable String> $t1 = e -> {
            final @Nullable String $t2 = null;
            return $t2;
        };
        final var $t3 = Attempts.attempt(() -> reader.read(), $t1, IOException.class);
        if ($t3.isErr()) return Attempts.propagate($t3);
        final var number = Attempts.unwrap($t3);
        return new Ok<>(number);
    }
    public static String shown(Result<Integer, @Nullable String> value) {
        Nulls.param(value, "value");
        if (value instanceof Err(var value$1)) {
            return Nulls.or(value$1, () -> "null-error");
        }
        return "value-" + Attempts.unwrap(value);
    }
    public static int numericError(Result<Integer, @Nullable Integer> value) {
        Nulls.param(value, "value");
        if (value instanceof Ok(var value$1)) {
            return -1;
        }
        return Nulls.or(Attempts.unwrapError(value), 0);
    }
    public static int listError(Result<Integer, @Nullable List<@Nullable String>> value) {
        Nulls.param(value, "value");
        if (value instanceof Ok(var value$1)) {
            return -1;
        }
        final var $t1 = Nulls.map(Attempts.unwrapError(value), $n1 -> Nulls.map($n1.get(0), $n2 -> $n2.length()));
        return Nulls.or($t1, 0);
    }
    public static void main(String[] args) {
        final var calls = new AtomicInteger();
        System.out.println(shown(parse(null, "7", calls)));
        System.out.println(calls.get());
        System.out.println(shown(parse(null, "invalid", calls)));
        System.out.println(shown(parse("failed", "invalid", calls)));
        System.out.println(calls.get());
        System.out.println(numericError(numeric(null, "invalid")));
        System.out.println(numericError(numeric(42, "invalid")));
        System.out.println(listError(nested(null, "invalid")));
        System.out.println(listError(nested("word", "invalid")));
        System.out.println(shown(generic("generic", "invalid")));
        final var reader = new StringReader("");
        reader.close();
        System.out.println(shown(closed(reader)));
    }
}
