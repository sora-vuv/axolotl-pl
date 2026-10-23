package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Shape {}
    public record Circle(int r) implements Shape {
        /**
         * Returns a copy with {@code r} set to the given value.
         *
         * @param r the new value
         * @return the copy
         */
        public Circle withR(int r) {
            return new Circle(r);
        }
    }
    public record Square(int side) implements Shape {
        /**
         * Returns a copy with {@code side} set to the given value.
         *
         * @param side the new value
         * @return the copy
         */
        public Square withSide(int side) {
            return new Square(side);
        }
    }
    public static String health(int hp) {
        return (hp <= 0 ?
                "dead" :
                (hp < 30 ? "hurt" :
                "fine"));
    }
    public static String describe(Shape x) {
        Nulls.param(x, "x");
        return (x instanceof Circle x$1 && x$1.r() > 10 ?
                "big circle " + x$1.r() :
                (x instanceof Circle x$2 ? "circle " + x$2.r() :
                "something else"));
    }
    public static long discount(long total, boolean member) {
        final var rate = switch (0) {
            default -> {
                if (member && total > 1000L) {
                    yield 15L;
                } else if (member) {
                    yield 5L;
                } else if (total < 0L) {
                    throw new IllegalArgumentException("negative total");
                } else {
                    yield 0L;
                }
            }
        };
        return total * rate / 100L;
    }
    public static void report(List<Integer> xs) {
        Nulls.param(xs, "xs");
        var small = 0;
        for (final var x : xs) {
            if (x < 0) {
                continue;
            } else if (x > 100) {
                System.out.println("large " + x);
                break;
            } else if (x < 10) {
                small += 1;
            } else {
                System.out.println("plain " + x);
            }
        }
        System.out.println("small " + small);
    }
    public static void main(String[] args) {
        System.out.println(health(0) + " " + health(10) + " " + health(90));
        System.out.println(describe(new Circle(20)) + ", " + describe(new Circle(2)) + ", " + describe(new Square(1)));
        System.out.println(discount(2000L, true));
        System.out.println(discount(200L, true));
        System.out.println(discount(200L, false));
        report(List.of(1, -5, 50, 3, 500, 7));
        final var labels = List.of(1, 15, 30).stream().map(Nulls.nonNull(n -> {
            if (n < 10) {
                return "low";
            } else if (n < 20) {
                return "mid";
            } else {
                return "high";
            }
        })).toList();
        System.out.println(labels);
        if (labels.isEmpty()) {
            System.out.println("none");
        }
    }
}
