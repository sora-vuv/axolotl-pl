package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public record Money(long units, String currency) {
        /** Creates the record, checking the values of its fields. */
        public Money {
            Nulls.param(currency, "currency");
            if (units < 0L) {
                throw new IllegalArgumentException("negative amount: " + units);
            }
            check(currency);
        }
        /**
         * Returns a copy with {@code units} set to the given value.
         *
         * @param units the new value
         * @return the copy
         */
        public Money withUnits(long units) {
            return new Money(units, currency);
        }
        /**
         * Returns a copy with {@code currency} set to the given value.
         *
         * @param currency the new value
         * @return the copy
         */
        public Money withCurrency(String currency) {
            return new Money(units, currency);
        }
        public Money plus(Money other) {
            Nulls.param(other, "other");
            return new Money(units + other.units(), currency);
        }
    }
    public static void check(String currency) {
        Nulls.param(currency, "currency");
        if (currency.length() != 3) {
            throw new IllegalArgumentException("not a currency: " + currency);
        }
    }
    @SuppressWarnings("EffectivelyPrivate") private record Range(int low, int high) {
        /** Creates the record, checking the values of its fields. */
        public Range {
            final var width = high - low;
            if (width < 0) {
                throw new IllegalArgumentException("empty range " + low + ".." + high);
            }
        }
    }
    public record Tags<T extends @Nullable Object>(List<T> items) {
        /** Creates the record, checking the values of its fields. */
        public Tags {
            Nulls.param(items, "items");
            if (items.isEmpty()) {
                throw new IllegalArgumentException("no tags");
            }
        }
        /**
         * Returns a copy with {@code items} set to the given value.
         *
         * @param items the new value
         * @return the copy
         */
        public Tags<T> withItems(List<T> items) {
            return new Tags<>(items);
        }
    }
    public static void tryRun(String label, Runnable run) {
        Nulls.param(label, "label");
        Nulls.param(run, "run");
        try {
            run.run();
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println(label + " failed: " + Nulls.or(e.getMessage(), () -> ""));
        }
    }
    public static void main(String[] args) {
        System.out.println(new Money(5L, "EUR").plus(new Money(7L, "EUR")));
        tryRun("negative", () -> System.out.println(new Money(-1L, "EUR")));
        tryRun("currency", () -> System.out.println(new Money(1L, "EURO")));
        tryRun("wither", () -> System.out.println(new Money(1L, "EUR").withUnits(-2L)));
        System.out.println(new Range(1, 3));
        tryRun("range", () -> System.out.println(new Range(3, 1)));
        System.out.println(new Tags<String>(List.of("a")));
        tryRun("tags", () -> System.out.println(new Tags<String>(List.of())));
    }
}
