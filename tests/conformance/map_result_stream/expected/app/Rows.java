package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.stream.Stream;

@NullMarked public final class Rows {
    private Rows() {}
    public static Result<Integer, String> id(String row) {
        Nulls.param(row, "row");
        return Attempts.attempt(() -> Integer.parseInt(row), $ex1 -> "invalid " + row);
    }
    public static Result<List<Integer>, String> direct(Stream<String> rows) {
        Nulls.param(rows, "rows");
        final java.util.List<Integer> $p1 = new java.util.ArrayList<>();
        for (final var it : Nulls.once(rows)) {
            final var $t1 = id(it);
            if ($t1.isErr()) return Attempts.propagate($t1);
            $p1.add(Attempts.<Integer>mappedValue($t1));
        }
        final java.util.List<Integer> $p2 = java.util.Collections.unmodifiableList($p1);
        final var ids = $p2;
        return new Ok<>(ids);
    }
    public static Result<List<Integer>, String> cleaned(Stream<String> rows) {
        Nulls.param(rows, "rows");
        try (var lines = rows) {
            final java.util.List<Integer> $p1 = new java.util.ArrayList<>();
            for (final var row : Nulls.once(lines
                    .map(Nulls.nonNull(it -> it.trim()))
                    .filter(it -> !it.isEmpty()))) {
                final var $t1 = id(row);
                if ($t1.isErr()) return Attempts.propagate($t1);
                $p1.add(Attempts.<Integer>mappedValue($t1));
            }
            final java.util.List<Integer> $p2 = java.util.Collections.unmodifiableList($p1);
            final var ids = $p2;
            return new Ok<>(ids);
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            return new Err<>("read failed");
        }
    }
    public static Result<Integer, String> fromList(List<String> rows) {
        Nulls.param(rows, "rows");
        final java.util.List<Integer> $p1 = new java.util.ArrayList<>();
        for (final var it : Nulls.once(rows.stream().map(Nulls.nonNull(it -> Client.read(it))))) {
            final var $t1 = id(it);
            if ($t1.isErr()) return Attempts.propagate($t1);
            $p1.add(Attempts.<Integer>mappedValue($t1));
        }
        final var ids = Nulls.sum(new Nulls.Ordered<>(Nulls.stream($p1)).reduce(Nulls::plus), 0);
        return new Ok<>(ids);
    }
}
