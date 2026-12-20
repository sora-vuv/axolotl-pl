package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.function.Function;
import java.util.function.Supplier;

@NullMarked public final class Main {
    private Main() {}
    public static Result<Integer, String> half(int n) {
        return (n % 2 == 0 ? new Ok<>(n / 2) : new Err<>("odd " + n));
    }
    public static Result<Integer, String> wrap(int n) {
        return new Ok<>(n + 1);
    }
    public interface Step<T extends @Nullable Object> {
        Result<T, String> run(int n);
    }
    public interface Plain<T extends @Nullable Object> {
        T get(int n);
    }
    public static Function<Integer, Result<Integer, String>> quarter() {
        return n -> {
            final var $t1 = half(n);
            if ($t1.isErr()) return Attempts.propagate($t1);
            final var h = Attempts.unwrap($t1);
            return half(h);
        };
    }
    public static Result<Integer, String> apply(Function<Integer, Result<Integer, String>> f, int n) {
        Nulls.param(f, "f");
        return f.apply(n);
    }
    public static Result<Integer, String> runStep(Step<Integer> step, int n) {
        Nulls.param(step, "step");
        return step.run(n);
    }
    public static Result<Integer, String> runPlain(Plain<Result<Integer, String>> plain, int n) {
        Nulls.param(plain, "plain");
        return plain.get(n);
    }
    public static final class Chain {
        public final Function<Integer, Result<Integer, String>> next;
        public final Step<Integer> twice;
        public Chain(Function<Integer, Result<Integer, String>> next) {
            Nulls.param(next, "next");
            this.next = next;
            this.twice = n -> {
                final var $t1 = Chain.this.next.apply(n);
                if ($t1.isErr()) return Attempts.propagate($t1);
                final var a = Attempts.unwrap($t1);
                return Chain.this.next.apply(a);
            };
        }
    }
    public static void main(String[] args) {
        System.out.println(quarter().apply(8));
        System.out.println(quarter().apply(6));
        System.out.println(apply(n -> {
            final var $t1 = half(n);
            if ($t1.isErr()) return Attempts.propagate($t1);
            final var $t2 = half(n + 2);
            if ($t2.isErr()) return Attempts.propagate($t2);
            return new Ok<>(Attempts.unwrap($t1) + Attempts.unwrap($t2));
        }, 4));
        System.out.println(apply(n -> {
            final var $t3 = half(n);
            if ($t3.isErr()) return Attempts.propagate($t3);
            final var h = Attempts.unwrap($t3);
            final var $t4 = wrap(h);
            if ($t4.isErr()) return Attempts.propagate($t4);
            final var g = Attempts.unwrap($t4);
            return new Ok<>(g * 10);
        },
                8));
        System.out.println(apply(n -> {
            final var $t5 = half(n);
            if ($t5.isErr()) return Attempts.propagate($t5);
            return wrap(Attempts.unwrap($t5));
        }, 6));
        System.out.println(apply(n -> {
            final var $t6 = half(n);
            if ($t6.isErr()) return Attempts.propagate($t6);
            return wrap(Attempts.unwrap($t6));
        }, 5));
        System.out.println(runStep(n -> {
            final var $t7 = half(n);
            if ($t7.isErr()) return Attempts.propagate($t7);
            final var h = Attempts.unwrap($t7);
            return new Ok<>(h);
        },
                10));
        System.out.println(runPlain(n -> {
            final var $t8 = half(n);
            if ($t8.isErr()) return Attempts.propagate($t8);
            final var h = Attempts.unwrap($t8);
            return new Ok<>(h + 1);
        },
                3));
        final Supplier<Result<Integer, String>> supplier = () -> {
            final var $t9 = half(8);
            if ($t9.isErr()) return Attempts.propagate($t9);
            final var h = Attempts.unwrap($t9);
            return new Ok<>(h);
        };
        System.out.println(supplier.get());
        final var chain = new Chain(n -> half(n));
        System.out.println(chain.twice.run(8));
        System.out.println(chain.twice.run(6));
    }
}
