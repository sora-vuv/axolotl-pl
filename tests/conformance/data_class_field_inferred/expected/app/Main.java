package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import static app.Views.view;

@NullMarked public final class Main {
    private Main() {}
    public record Input(@Nullable String title, int priority) {
        /**
         * Returns a copy with {@code title} set to the given value.
         *
         * @param title the new value
         * @return the copy
         */
        public Input withTitle(@Nullable String title) {
            return new Input(title, priority);
        }
        /**
         * Returns a copy with {@code priority} set to the given value.
         *
         * @param priority the new value
         * @return the copy
         */
        public Input withPriority(int priority) {
            return new Input(title, priority);
        }
    }
    public record Pair(String left, int right) {
        /** Creates the record, checking the values of its fields. */
        public Pair {
            Nulls.param(left, "left");
        }
        /**
         * Returns a copy with {@code left} set to the given value.
         *
         * @param left the new value
         * @return the copy
         */
        public Pair withLeft(String left) {
            return new Pair(left, right);
        }
        /**
         * Returns a copy with {@code right} set to the given value.
         *
         * @param right the new value
         * @return the copy
         */
        public Pair withRight(int right) {
            return new Pair(left, right);
        }
    }
    public static final class Plain {
        public final String left;
        public Plain(String left) {
            Nulls.param(left, "left");
            this.left = left;
        }
    }
    public static Result<List<String>, String> titles(List<Input> inputs) {
        Nulls.param(inputs, "inputs");
        final java.util.List<String> $p1 = new java.util.ArrayList<>();
        for (final var it : inputs) {
            final Result<String, String> $t1 = (it.title() == null ? new Err<>("no title") : new Ok<>(it.title()));
            if ($t1.isErr()) return Attempts.propagate($t1);
            $p1.add(Attempts.<String>mappedValue($t1));
        }
        final java.util.List<String> $p2 = java.util.Collections.unmodifiableList($p1);
        final List<String> titles = $p2;
        return new Ok<>(titles);
    }
    public static void main(String[] args) {
        System.out.println(titles(List.of(new Input("a", 1), new Input("b", 2))));
        System.out.println(titles(List.of(new Input(null, 1))));
        final var f = CompletableFuture.completedFuture(new Pair("x", 1))
                .thenCombine(CompletableFuture.completedFuture(2), (p, n) -> p.right() + n);
        System.out.println(f.join());
        final var first = Optional.of(new Pair("y", 3)).get();
        System.out.println(first.left() + first.right());
        final var nested = Optional.of(new Input("z", 4)).get();
        if (nested.title() != null) {
            System.out.println(nested.title().length());
        }
        final var a = view("1");
        System.out.println(a.tags());
        List.of("2").forEach(t -> {
            final var c = view(t);
            System.out.println(c.id());
        });
        final var plain = Optional.of(new Plain("p")).get();
        System.out.println(plain.left);
    }
}
