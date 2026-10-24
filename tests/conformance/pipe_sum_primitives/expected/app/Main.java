package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Collections;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public record Line(int qty, long cents, double weight) {
        /**
         * Returns a copy with {@code qty} set to the given value.
         *
         * @param qty the new value
         * @return the copy
         */
        public Line withQty(int qty) {
            return new Line(qty, cents, weight);
        }
        /**
         * Returns a copy with {@code cents} set to the given value.
         *
         * @param cents the new value
         * @return the copy
         */
        public Line withCents(long cents) {
            return new Line(qty, cents, weight);
        }
        /**
         * Returns a copy with {@code weight} set to the given value.
         *
         * @param weight the new value
         * @return the copy
         */
        public Line withWeight(double weight) {
            return new Line(qty, cents, weight);
        }
    }
    public static int pieces(List<Line> lines) {
        Nulls.param(lines, "lines");
        return lines.stream().map(Nulls.asGiven(it -> it.qty())).mapToInt(Integer::intValue).sum();
    }
    public static long cents(List<Line> lines) {
        Nulls.param(lines, "lines");
        return lines.stream().filter(it -> it.qty() > 1).map(Nulls.asGiven(it -> it.cents())).mapToLong(Long::longValue).sum();
    }
    public static double weight(List<Line> lines) {
        Nulls.param(lines, "lines");
        return lines.stream().map(Nulls.asGiven(it -> it.weight())).mapToDouble(Double::doubleValue).reduce(Nulls::plus).orElse(0.0);
    }
    public static int doubled(List<Integer> xs) {
        Nulls.param(xs, "xs");
        return xs.stream().map(Nulls.asGiven(it -> it * 2)).mapToInt(Integer::intValue).sum();
    }
    public static long total(List<Long> xs) {
        Nulls.param(xs, "xs");
        return xs.stream().mapToLong(Long::longValue).sum();
    }
    public static double tenths(int n) {
        return Collections.nCopies(n, 0.1).stream().mapToDouble(Double::doubleValue).reduce(Nulls::plus).orElse(0.0);
    }
    public static void main(String[] args) {
        final var lines = List.of(new Line(2, 150L, 0.5), new Line(1, 900L, 0.25), new Line(5, 150L, 1.0));
        System.out.println(pieces(lines));
        System.out.println(cents(lines));
        System.out.println(weight(lines));
        System.out.println(doubled(List.of(1, 2, 3)));
        System.out.println(doubled(List.of()));
        System.out.println(total(List.of(5000000000L, 5000000000L)));
        System.out.println(tenths(10));
        System.out.println(tenths(0));
        System.out.println(weight(List.of()));
    }
}
