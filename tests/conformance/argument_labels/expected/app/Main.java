package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public record Customer(String name, String email) {
        /** Creates the record, checking the values of its fields. */
        public Customer {
            Nulls.param(name, "name");
            Nulls.param(email, "email");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Customer withName(String name) {
            return new Customer(name, email);
        }
        /**
         * Returns a copy with {@code email} set to the given value.
         *
         * @param email the new value
         * @return the copy
         */
        public Customer withEmail(String email) {
            return new Customer(name, email);
        }
    }
    public record Order(String id, Customer customer, String subtotal, String discount, long total) {
        /** Creates the record, checking the values of its fields. */
        public Order {
            Nulls.param(id, "id");
            Nulls.param(customer, "customer");
            Nulls.param(subtotal, "subtotal");
            Nulls.param(discount, "discount");
        }
        /**
         * Returns a copy with {@code id} set to the given value.
         *
         * @param id the new value
         * @return the copy
         */
        public Order withId(String id) {
            return new Order(id, customer, subtotal, discount, total);
        }
        /**
         * Returns a copy with {@code customer} set to the given value.
         *
         * @param customer the new value
         * @return the copy
         */
        public Order withCustomer(Customer customer) {
            return new Order(id, customer, subtotal, discount, total);
        }
        /**
         * Returns a copy with {@code subtotal} set to the given value.
         *
         * @param subtotal the new value
         * @return the copy
         */
        public Order withSubtotal(String subtotal) {
            return new Order(id, customer, subtotal, discount, total);
        }
        /**
         * Returns a copy with {@code discount} set to the given value.
         *
         * @param discount the new value
         * @return the copy
         */
        public Order withDiscount(String discount) {
            return new Order(id, customer, subtotal, discount, total);
        }
        /**
         * Returns a copy with {@code total} set to the given value.
         *
         * @param total the new value
         * @return the copy
         */
        public Order withTotal(long total) {
            return new Order(id, customer, subtotal, discount, total);
        }
        public String summary(String prefix, String suffix) {
            Nulls.param(prefix, "prefix");
            Nulls.param(suffix, "suffix");
            return prefix + id + " for " + customer.name() + suffix;
        }
    }
    public record Box<T extends @Nullable Object>(T value, String label) {
        /** Creates the record, checking the values of its fields. */
        public Box {
            Nulls.param(label, "label");
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Box<T> withValue(T value) {
            return new Box<>(value, label);
        }
        /**
         * Returns a copy with {@code label} set to the given value.
         *
         * @param label the new value
         * @return the copy
         */
        public Box<T> withLabel(String label) {
            return new Box<>(value, label);
        }
    }
    public static final class Counter {
        public final String name;
        public int step;
        public Counter(String name, int step) {
            Nulls.param(name, "name");
            this.name = name;
            this.step = step;
        }
        public Counter(String name) {
            this(Nulls.param(name, "name"), 1);
        }
        public int next(int times) {
            return step * times;
        }
    }
    public static String joinAll(String separator, String... parts) {
        Nulls.param(separator, "separator");
        List<String> parts$ = Nulls.varargs(parts, "parts");
        return String.join(separator, parts$);
    }
    public static String describe(Order order, boolean verbose) {
        Nulls.param(order, "order");
        return (verbose ? order.toString() : order.id());
    }
    public static void main(String[] args) {
        final var ann = new Customer("Ann", "ann@example.com");
        final var order = new Order("1", ann, "10.00", "1.00", 900L);
        System.out.println(describe(order, false));
        System.out.println(describe(order, true));
        System.out.println(order.summary("#", "!"));
        System.out.println(order.withTotal(800L).total());
        final var box = new Box<String>("x", "first");
        System.out.println(box);
        final var counter = new Counter("c", 2);
        System.out.println(counter.next(3) + new Counter("d").next(1));
        System.out.println(joinAll("-", "a", "b", "c"));
        System.out.println(joinAll("+"));
        System.out.println(Greeter.greet("Bob", 2));
        System.out.println(new Greeter("Hi").to("Cy"));
        final List<String> names = List.of("x");
        System.out.println(names);
    }
}
