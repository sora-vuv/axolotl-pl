package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;
import java.util.Set;

@NullMarked public final class Main {
    private Main() {}
    public record Line(String sku, int qty, long cents) {
        /** Creates the record, checking the values of its fields. */
        public Line {
            Nulls.param(sku, "sku");
        }
        /**
         * Returns a copy with {@code sku} set to the given value.
         *
         * @param sku the new value
         * @return the copy
         */
        public Line withSku(String sku) {
            return new Line(sku, qty, cents);
        }
        /**
         * Returns a copy with {@code qty} set to the given value.
         *
         * @param qty the new value
         * @return the copy
         */
        public Line withQty(int qty) {
            return new Line(sku, qty, cents);
        }
        /**
         * Returns a copy with {@code cents} set to the given value.
         *
         * @param cents the new value
         * @return the copy
         */
        public Line withCents(long cents) {
            return new Line(sku, qty, cents);
        }
    }
    public record Order(String id, String customer, List<Line> lines) {
        /** Creates the record, checking the values of its fields. */
        public Order {
            Nulls.param(id, "id");
            Nulls.param(customer, "customer");
            Nulls.elements(lines, "lines");
        }
        /**
         * Returns a copy with {@code id} set to the given value.
         *
         * @param id the new value
         * @return the copy
         */
        public Order withId(String id) {
            return new Order(id, customer, lines);
        }
        /**
         * Returns a copy with {@code customer} set to the given value.
         *
         * @param customer the new value
         * @return the copy
         */
        public Order withCustomer(String customer) {
            return new Order(id, customer, lines);
        }
        /**
         * Returns a copy with {@code lines} set to the given value.
         *
         * @param lines the new value
         * @return the copy
         */
        public Order withLines(List<Line> lines) {
            return new Order(id, customer, lines);
        }
    }
    public static void main(String[] args) {
        final var orders = List.of(
                new Order("1", "ann", List.of(new Line("pen", 2, 150L), new Line("ink", 1, 900L))),
                new Order("2", "bob", List.of(new Line("pen", 5, 150L))),
                new Order("3", "ann", List.of()));
        final var lines = orders.stream().flatMap(Nulls.flat(it -> it.lines())).toList();
        System.out.println(Nulls.stream(lines).map(Nulls.nonNull(it -> it.sku())).distinct().toList());
        final Set<String> skus = new java.util.LinkedHashSet<>(Nulls.stream(lines).map(Nulls.asGiven(it -> it.sku())).toList());
        System.out.println(skus);
        System.out.println(orders.stream().map(Nulls.asGiven(it -> it.id())).map(Object::toString).collect(java.util.stream.Collectors.joining(", ")));
        System.out.println(orders.stream().map(Nulls.asGiven(it -> it.id())).map(Object::toString).collect(java.util.stream.Collectors.joining()));
        final Map<String, List<Order>> byCustomer = Nulls.groupBy(orders.stream(), it -> it.customer());
        for (final var entry : byCustomer.entrySet()) {
            System.out.println(entry.getKey() + ": " + (Nulls.stream(entry.getValue()).map(Nulls.asGiven(o -> o.id())).map(Object::toString).collect(java.util.stream.Collectors.joining("+"))));
        }
        final var pieces = Nulls.sum(new Nulls.Ordered<>(Nulls.stream(lines).map(Nulls.asGiven(it -> it.qty()))).reduce(Nulls::plus), 0);
        final var cents = Nulls.sum(new Nulls.Ordered<>(Nulls.stream(lines).map(Nulls.asGiven(it -> it.qty() * it.cents()))).reduce(Nulls::plus), 0);
        final var ratio = Nulls.sum(List.of(0.5, 0.25).stream().mapToDouble(Double::doubleValue));
        System.out.println("pieces " + pieces + ", cents " + cents + ", ratio " + ratio);
        final List<Integer> none = List.of();
        System.out.println(none.stream().mapToInt(Integer::intValue).sum());
        System.out.println(new java.util.LinkedHashSet<>(none.stream().filter(it -> it > 0).toList()));
        System.out.println(List.of(1, 2, 3).stream().map(Object::toString).collect(java.util.stream.Collectors.joining(" < ")));
    }
}
