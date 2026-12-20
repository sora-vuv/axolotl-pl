package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    /**
     * A shelf of books.
     *
     * Two paragraphs.
     * @param pageSize Rows per page when the client does not ask for a size.
     * @param titles The titles,
     * in order.
     */
    public record Shelf(
            int pageSize,
            List<String> titles) {
        /** Creates the record, checking the values of its fields. */
        public Shelf {
            Nulls.elements(titles, "titles");
        }
        /**
         * Returns a copy with {@code pageSize} set to the given value.
         *
         * @param pageSize the new value
         * @return the copy
         */
        public Shelf withPageSize(int pageSize) {
            return new Shelf(pageSize, titles);
        }
        /**
         * Returns a copy with {@code titles} set to the given value.
         *
         * @param titles the new value
         * @return the copy
         */
        public Shelf withTitles(List<String> titles) {
            return new Shelf(pageSize, titles);
        }
    }
    /**
     * Only its fields are documented.
     * @param y The height.
     */
    public record Point(int x, int y) {
        /**
         * Returns a copy with {@code x} set to the given value.
         *
         * @param x the new value
         * @return the copy
         */
        public Point withX(int x) {
            return new Point(x, y);
        }
        /**
         * Returns a copy with {@code y} set to the given value.
         *
         * @param y the new value
         * @return the copy
         */
        public Point withY(int y) {
            return new Point(x, y);
        }
    }
    /** @param value The one field. */
    public record Bare(int value) {
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Bare withValue(int value) {
            return new Bare(value);
        }
    }
    /** A color. */
    public enum Color { /** Red, the first. */ RED, /** Green, the second. */ GREEN, BLUE }
    /** Something with a name. */
    public interface Named {
        /** The name. */
        String name();
        /** What it says. */
        String greeting();
        /** Says hello. */
        default String hello() {
            return "hello " + name();
        }
    }
    /** Counts from a start, see C:\u005cusers for nothing. */
    public static final class Counter implements Named {
        /** The start. */
        public final int start;
        /** The count so far. */
        public int count;
        public Counter(int start) {
            this.start = start;
            this.count = 0;
        }
        /** A counter from zero. */
        public Counter() {
            this(0);
        }
        /**
         * Adds to the count.
         * @param by how many
         * @return the new count
         */
        public int add(int by) {
            count += by;
            return count;
        }
        @Override public String name() {
            return "counter";
        }
        @Override public String greeting() {
            return "hi";
        }
    }
    /** The answer. */
    public static final int answer = 42;
    /** Runs. */
    public static void main(String[] args) {
        final var c = new Counter();
        System.out.println(c.add(2) + answer);
        System.out.println(c.hello());
        System.out.println(Color.GREEN);
        System.out.println(new Shelf(1, List.of("a")));
        System.out.println(new Point(1, 2).y() + new Bare(3).value());
    }
}
