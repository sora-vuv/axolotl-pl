package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Currency;

@NullMarked public final class Main {
    private Main() {}
    public record Charge(int tax, int net, String currency) {
        /** Creates the record, checking the values of its fields. */
        public Charge {
            Nulls.param(currency, "currency");
        }
        public Charge(int net, int tax, Currency currency) {
            this(tax, net, currency.getCurrencyCode());
            Nulls.param(currency, "currency");
        }
        /**
         * Returns a copy with {@code tax} set to the given value.
         *
         * @param tax the new value
         * @return the copy
         */
        public Charge withTax(int tax) {
            return new Charge(tax, net, currency);
        }
        /**
         * Returns a copy with {@code net} set to the given value.
         *
         * @param net the new value
         * @return the copy
         */
        public Charge withNet(int net) {
            return new Charge(tax, net, currency);
        }
        /**
         * Returns a copy with {@code currency} set to the given value.
         *
         * @param currency the new value
         * @return the copy
         */
        public Charge withCurrency(String currency) {
            return new Charge(tax, net, currency);
        }
        public Charge convert(int tax, int net, String currency) {
            Nulls.param(currency, "currency");
            return new Charge(tax, net, currency);
        }
        public Charge convert(int net, int tax, Currency currency) {
            Nulls.param(currency, "currency");
            return new Charge(tax, net, currency.getCurrencyCode());
        }
    }
    public static Charge charge(int tax, int net, String currency) {
        Nulls.param(currency, "currency");
        return new Charge(tax, net, currency);
    }
    public static Charge charge(int net, int tax, Currency currency) {
        Nulls.param(currency, "currency");
        return new Charge(tax, net, currency.getCurrencyCode());
    }
    public static Charge convert(Import.Row row) {
        Nulls.param(row, "row");
        final var actual = Currency.getInstance(row.currency());
        final var a = new Charge(row.vat(), row.subtotal(), row.currency());
        final var b = new Charge(row.subtotal(), row.vat(), actual);
        final var c = new Charge(row.vat(), row.subtotal(), row.currency());
        final var d = new Charge(row.subtotal(), row.vat(), actual);
        final var e = new Charge(row.vat(), row.subtotal(), row.currency());
        final var f = new Charge(row.subtotal(), row.vat(), actual);
        System.out.println(a);
        System.out.println(b);
        System.out.println(c);
        System.out.println(d);
        System.out.println(e);
        System.out.println(f);
        System.out.println(a.withNet(a.net() - 5));
        System.out.println(a.convert(row.vat(), row.subtotal(), row.currency()));
        System.out.println(a.convert(row.subtotal(), row.vat(), actual));
        System.out.println(charge(row.vat(), row.subtotal(), row.currency()));
        System.out.println(charge(row.subtotal(), row.vat(), actual));
        System.out.println(parts(1, 2));
        System.out.println(parts("a", 3));
        return a;
    }
    public static void main(String[] args) {
        Import.audit();
    }
    public static int parts(int... weights) {
        java.util.List<Integer> weights$ = Nulls.varargs(weights);
        return weights$.size();
    }
    public static int parts(String route, int count) {
        Nulls.param(route, "route");
        return route.length() + count;
    }
}
