package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public record Sale(@Nullable Double discount, @Nullable Float tax, @Nullable Long cents) {
        /**
         * Returns a copy with {@code discount} set to the given value.
         *
         * @param discount the new value
         * @return the copy
         */
        public Sale withDiscount(@Nullable Double discount) {
            return new Sale(discount, tax, cents);
        }
        /**
         * Returns a copy with {@code tax} set to the given value.
         *
         * @param tax the new value
         * @return the copy
         */
        public Sale withTax(@Nullable Float tax) {
            return new Sale(discount, tax, cents);
        }
        /**
         * Returns a copy with {@code cents} set to the given value.
         *
         * @param cents the new value
         * @return the copy
         */
        public Sale withCents(@Nullable Long cents) {
            return new Sale(discount, tax, cents);
        }
    }
    public record Report(@Nullable Double rate, @Nullable Double it) {
        /**
         * Returns a copy with {@code rate} set to the given value.
         *
         * @param rate the new value
         * @return the copy
         */
        public Report withRate(@Nullable Double rate) {
            return new Report(rate, it);
        }
        /**
         * Returns a copy with {@code it} set to the given value.
         *
         * @param it the new value
         * @return the copy
         */
        public Report withIt(@Nullable Double it) {
            return new Report(rate, it);
        }
        public void check(List<@Nullable Object> values, @Nullable Double d) {
            Nulls.param(values, "values");
            System.out.println(values.stream().map(Nulls.asGiven((@Nullable Object rate) -> rate)).filter(it -> java.util.Objects.equals(it, d)).count());
            System.out.println(values.stream().map(Nulls.asGiven(it -> it)).filter(value -> java.util.Objects.equals(value, d)).count());
            System.out.println(Nulls.same(rate, d));
            System.out.println(Nulls.same(it, d));
        }
    }
    public static void matches(List<Sale> sales, @Nullable Double discount, @Nullable Float tax) {
        Nulls.param(sales, "sales");
        System.out.println(sales.stream().filter(it -> Nulls.same(it.discount(), discount)).count());
        System.out.println(sales.stream().map(Nulls.asGiven(it -> it.discount())).filter(it -> Nulls.same(it, discount)).count());
        System.out.println(sales.stream().map(Nulls.asGiven(it -> it.discount())).distinct().filter(it -> !Nulls.same(discount, it)).count());
        System.out.println(sales.stream().map(Nulls.asGiven(it -> it.tax())).map(Nulls.asGiven(it -> it)).anyMatch(it -> Nulls.same(it, tax)));
        System.out.println(sales.stream().map(Nulls.asGiven(it -> it.tax())).filter((@Nullable Float x) -> Nulls.same(x, tax)).count());
        final List<@Nullable Double> rates = sales.stream().map(Nulls.nullable(it -> it.discount())).toList();
        System.out.println(rates.stream().map(Nulls.asGiven(it -> it)).filter(it -> Nulls.same(it, discount)).count());
        System.out.println(rates.stream().map(Nulls.asGiven((@Nullable Object rate) -> rate)).filter(it -> java.util.Objects.equals(it, discount)).count());
        final List<List<Sale>> batches = List.of(sales);
        System.out.println(batches.stream().flatMap(Nulls.flat(it -> it)).map(Nulls.asGiven((Sale sale) -> Nulls.param(sale, "sale").discount())).filter(it -> Nulls.same(it, discount)).count());
    }
    public static void main(String[] args) {
        final var sales = List.of(new Sale(-0.0, -0.0f, 1000L), new Sale(Double.NaN, Float.NaN, null), new Sale(null, null, 0L));
        matches(sales, 0.0, 0.0f);
        matches(sales, Double.NaN, Float.NaN);
        matches(sales, null, null);
        System.out.println(sales.stream().map(Nulls.asGiven(it -> it.cents())).filter(it -> Nulls.equal(it, 1000L)).count());
        System.out.println(sales.stream().map(Nulls.asGiven(it -> it.discount())).filter(it -> Nulls.same(it, 0.0)).count());
        final List<@Nullable Object> values = List.of(-0.0);
        new Report(-0.0, -0.0).check(values, 0.0);
    }
}
