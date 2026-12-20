package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Orders {
    private Orders() {}
    public static Result<Integer, String> id(String text) {
        Nulls.param(text, "text");
        return Attempts.attempt(() -> Integer.parseInt(text), $ex1 -> "bad id " + text);
    }
    public static Result<List<Integer>, String> ids(List<String> rows) {
        Nulls.param(rows, "rows");
        final java.util.List<Integer> $p1 = new java.util.ArrayList<>();
        for (final var it : rows) {
            final var $t1 = id(it);
            if ($t1.isErr()) return Attempts.propagate($t1);
            $p1.add(Attempts.<Integer>mappedValue($t1));
        }
        final java.util.List<Integer> $p2 = java.util.Collections.unmodifiableList($p1);
        final var parsed = $p2;
        return new Ok<>(parsed);
    }
    public static Result<@Nullable String, String> label(int n) {
        return (n == 0 ? new Ok<>(null) : new Ok<>("id " + n));
    }
    public static Result<List<@Nullable String>, String> labels(List<String> rows) {
        Nulls.param(rows, "rows");
        final java.util.List<Integer> $p1 = new java.util.ArrayList<>();
        for (final var it : rows) {
            final var $t1 = id(it);
            if ($t1.isErr()) return Attempts.propagate($t1);
            $p1.add(Attempts.<Integer>mappedValue($t1));
        }
        final java.util.List<@Nullable String> $p2 = new java.util.ArrayList<>();
        for (final var it : Nulls.once(Nulls.stream($p1))) {
            final var $t2 = label(it);
            if ($t2.isErr()) return Attempts.propagate($t2);
            $p2.add(Attempts.<@Nullable String>mappedValue($t2));
        }
        final java.util.List<@Nullable String> $p3 = java.util.Collections.unmodifiableList($p2);
        final List<@Nullable String> names = $p3;
        return new Ok<>(names);
    }
}
