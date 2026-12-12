package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Names {
    private Names() {}
    public static Result<String, String> name(int n) {
        return new Ok<>("item " + n);
    }
    public static Result<List<@Nullable String>, String> names(List<Integer> ids) {
        Nulls.param(ids, "ids");
        final java.util.List<@Nullable String> $p1 = new java.util.ArrayList<>();
        for (final var it : ids) {
            final var $t1 = name(it);
            if ($t1.isErr()) return Attempts.propagate($t1);
            $p1.add(Attempts.<@Nullable String>mappedValue($t1));
        }
        final java.util.List<@Nullable String> $p2 = java.util.Collections.unmodifiableList($p1);
        final List<@Nullable String> values = $p2;
        return new Ok<>(values);
    }
    public static Result<List<@Nullable String>, String> copy(List<String> rows) {
        Nulls.param(rows, "rows");
        final java.util.List<@Nullable String> $p1 = new java.util.ArrayList<>();
        for (final var it : rows) {
            final var $t1 = new Ok<>(it);
            $p1.add(Attempts.<@Nullable String>mappedValue($t1));
        }
        final java.util.List<@Nullable String> $p2 = java.util.Collections.unmodifiableList($p1);
        final List<@Nullable String> values = $p2;
        return new Ok<>(values);
    }
    public static Result<List<String>, String> checked(List<@Nullable String> rows) {
        Nulls.param(rows, "rows");
        final java.util.List<String> $p1 = new java.util.ArrayList<>();
        for (final var it : rows) {
            final var $t1 = new Ok<>(java.util.Objects.requireNonNull(it));
            $p1.add(Attempts.<String>mappedValue($t1));
        }
        final java.util.List<String> $p2 = java.util.Collections.unmodifiableList($p1);
        final List<String> values = $p2;
        return new Ok<>(values);
    }
    public static Result<Integer, String> id(String row) {
        Nulls.param(row, "row");
        return Attempts.attempt(() -> Integer.parseInt(row), $ex1 -> "bad id " + row);
    }
    public static Result<List<Number>, String> numbers(List<String> rows) {
        Nulls.param(rows, "rows");
        final java.util.List<Number> $p1 = new java.util.ArrayList<>();
        for (final var it : rows) {
            final var $t1 = id(it);
            if ($t1.isErr()) return Attempts.propagate($t1);
            $p1.add(Attempts.<Number>mappedValue($t1));
        }
        final java.util.List<Number> $p2 = java.util.Collections.unmodifiableList($p1);
        final List<Number> values = $p2;
        return new Ok<>(values);
    }
    public static void main(String[] args) {
        System.out.println(names(List.of(1, 2)));
        System.out.println(copy(List.of("alpha")));
        System.out.println(checked(java.util.Arrays.asList("safe")));
        System.out.println(numbers(List.of("3", "5")));
        System.out.println(numbers(List.of("7", "bad", "8")));
    }
}
