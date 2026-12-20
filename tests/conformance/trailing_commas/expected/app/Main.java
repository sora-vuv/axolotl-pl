package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public record Order(
            String id,
            int total) {
        /** Creates the record, checking the values of its fields. */
        public Order {
            Nulls.param(id, "id");
        }
        /**
         * Returns a copy with {@code id} set to the given value.
         *
         * @param id the new value
         * @return the copy
         */
        public Order withId(String id) {
            return new Order(id, total);
        }
        /**
         * Returns a copy with {@code total} set to the given value.
         *
         * @param total the new value
         * @return the copy
         */
        public Order withTotal(int total) {
            return new Order(id, total);
        }
    }
    public static final class Counter {
        public final String name;
        private int count;
        public Counter(String name, int count) {
            Nulls.param(name, "name");
            this.name = name;
            this.count = count;
        }
        public Counter(
                String name) {
            this(Nulls.param(name, "name"), 0);
        }
        public int next(
                int step) {
            count += step;
            return count;
        }
    }
    public static final class Failure extends RuntimeException {
        public final int code;
        public Failure(int code) {
            super("failed");
            this.code = code;
        }
    }
    public interface Shape {
        int area(
                int scale);
    }
    public enum Size {
        SMALL(10), LARGE(30);
        public final int cm;
        Size(
                int cm) {
            this.cm = cm;
        }
    }
    public static int total(
            int a,
            int b) {
        return a + b;
    }
    @SuppressWarnings("unused") public static void main(String[] args) {
        final var order = new Order(
                "a1",
                3);
        System.out.println(order);
        final var items = List.of(
                1,
                2);
        System.out.println(items);
        System.out.println(total(
                1,
                2));
        final var counter = new Counter(
                "c");
        System.out.println(counter.next(
                5));
        System.out.println(Size.LARGE.cm);
        System.out.println(new Failure(7).getMessage());
        final var copy = new ArrayList<Integer>(
                items);
        System.out.println(copy.stream().limit(1).toList());
    }
}
