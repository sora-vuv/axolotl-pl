package app;
import axl.lang.*;
import org.jspecify.annotations.*;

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
        public int next() {
            count += 1;
            return count;
        }
    }
    public enum Size {
        SMALL(10), LARGE(30);
        public final int cm;
        Size(
                int cm) {
            this.cm = cm;
        }
    }
    public static void main(String[] args) {
        System.out.println(new Order("a1", 3));
        System.out.println(new Counter("c", 0).next());
        System.out.println(Size.LARGE.cm);
    }
}
