package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public interface Named {}
    public sealed interface Item {}
    public sealed interface Shape {}
    public record Circle(int radius) implements Shape, Named, Item {
        /**
         * Returns a copy with {@code radius} set to the given value.
         *
         * @param radius the new value
         * @return the copy
         */
        public Circle withRadius(int radius) {
            return new Circle(radius);
        }
    }
    public record Square(int side) implements Shape, Named, Item {
        /**
         * Returns a copy with {@code side} set to the given value.
         *
         * @param side the new value
         * @return the copy
         */
        public Square withSide(int side) {
            return new Square(side);
        }
    }
    public record Text(String text) implements Item {
        /** Creates the record, checking the values of its fields. */
        public Text {
            Nulls.param(text, "text");
        }
        /**
         * Returns a copy with {@code text} set to the given value.
         *
         * @param text the new value
         * @return the copy
         */
        public Text withText(String text) {
            return new Text(text);
        }
    }
    public static int measure(Shape s) {
        Nulls.param(s, "s");
        switch (s) {
            case Circle s$1 -> {
                return s$1.radius();
            }
            case Square s$2 -> {
                return s$2.side();
            }
        }
    }
    public static Shape choose() {
        return new Square(5);
    }
    public static int selected() {
        switch (choose()) {
            case Circle $s1 -> {
                return 1;
            }
            case Square $s2 -> {
                return 2;
            }
        }
    }
    public static void main(String[] args) {
        System.out.println(measure(new Circle(3)));
        System.out.println(measure(choose()));
        System.out.println(selected());
    }
}
