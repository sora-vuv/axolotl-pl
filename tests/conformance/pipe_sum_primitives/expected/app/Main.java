package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Collections;
import java.util.List;
import java.util.Arrays;
import java.util.stream.Stream;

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
        return lines.stream().mapToInt(it -> it.qty()).sum();
    }
    public static long cents(List<Line> lines) {
        Nulls.param(lines, "lines");
        return lines.stream().filter(it -> it.qty() > 1).mapToLong(it -> it.cents()).sum();
    }
    public static double weight(List<Line> lines) {
        Nulls.param(lines, "lines");
        return Nulls.sum(lines.stream().mapToDouble(it -> it.weight()));
    }
    public static int doubled(List<Integer> xs) {
        Nulls.param(xs, "xs");
        return xs.stream().mapToInt(it -> it * 2).sum();
    }
    public static long total(List<Long> xs) {
        Nulls.param(xs, "xs");
        return xs.stream().mapToLong(Long::longValue).sum();
    }
    public static double tenths(int n) {
        return Nulls.sum(Collections.nCopies(n, 0.1).stream().mapToDouble(Double::doubleValue));
    }
    public static double mappedDoubles(List<Double> xs) {
        Nulls.param(xs, "xs");
        return Nulls.sum(xs.stream().mapToDouble(it -> it));
    }
    public static int defaults(List<@Nullable Integer> xs) {
        Nulls.param(xs, "xs");
        return xs.stream().mapToInt(it -> Nulls.or(it, 0)).sum();
    }
    public static int chained(List<Integer> xs) {
        Nulls.param(xs, "xs");
        return xs.stream().mapToInt(it -> it * 2).map(it -> it + 1).sum();
    }
    public static long chainedLongs(List<Integer> xs) {
        Nulls.param(xs, "xs");
        return xs.stream().map(Nulls.asGiven(it -> it * 2)).filter(it -> it > 0)
                .mapToLong(it -> it * 1000000000L).sum();
    }
    public static double chainedDoubles(List<Integer> xs) {
        Nulls.param(xs, "xs");
        return Nulls.sum(xs.stream().mapToInt(it -> it * 2).mapToDouble(it -> it * 0.5));
    }
    public static int objectMapper(List<Integer> xs) {
        Nulls.param(xs, "xs");
        return Nulls.sum(new Nulls.Ordered<>(xs.stream().map(Nulls.asGiven(it -> it * 2)).map(Nulls.asGiven(it -> it.intValue() + 1))).reduce(Nulls::plus), 0);
    }
    public static double widening(List<Integer> xs) {
        Nulls.param(xs, "xs");
        return Nulls.sum(xs.stream().mapToLong(it -> it * 3L).mapToDouble(it -> it * 0.5));
    }
    public static long traced(StringBuilder trace, int n) {
        Nulls.param(trace, "trace");
        trace.append(n);
        return n;
    }
    public static long ordered(List<Integer> xs, StringBuilder trace) {
        Nulls.param(xs, "xs");
        Nulls.param(trace, "trace");
        return xs.stream()
                .filter(it -> it > 0)
                .mapToLong(it -> traced(trace, it))
                .sum();
    }
    public static long tracedChain(List<Integer> xs, StringBuilder trace) {
        Nulls.param(xs, "xs");
        Nulls.param(trace, "trace");
        return xs.stream()
                .mapToLong(it -> traced(trace, it)).map(it -> it + 1L).sum();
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
        System.out.println(doubled(List.of(1073741824)));
        System.out.println(mappedDoubles(List.of(1.0e16, 1.0, 1.0, -1.0e16)));
        System.out.println(mappedDoubles(List.of(-0.0)));
        System.out.println(mappedDoubles(List.of()));
        final var xs = List.of(1.0e16, -1.0e16, 1.0);
        final Stream<Double> amounts = xs.parallelStream();
        System.out.println(Nulls.sum(amounts.mapToDouble(Double::doubleValue)));
        System.out.println(Nulls.sum(xs.parallelStream().mapToDouble(it -> it * 1.0)));
        System.out.println(Nulls.sum(new Nulls.Ordered<>(xs.parallelStream().map(Nulls.nonNull(it -> {
            return it;
        }))).reduce(Nulls::plus), 0));
        System.out.println(defaults(Arrays.asList(1, null, 3)));
        final var trace = new StringBuilder();
        System.out.println(ordered(List.of(3, -1, 2, 1), trace));
        System.out.println(trace.toString());
        System.out.println(chained(List.of(1, 2, 3)));
        System.out.println(chained(List.of()));
        System.out.println(chainedLongs(List.of(1, 2, 3)));
        System.out.println(chainedDoubles(List.of(1, 2, 3)));
        System.out.println(objectMapper(List.of(1, 2, 3)));
        System.out.println(widening(List.of(1, 2, 3)));
        trace.setLength(0);
        System.out.println(tracedChain(List.of(3, -1, 2, 1), trace));
        System.out.println(trace.toString());
    }
}
