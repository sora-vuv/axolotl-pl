package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Shape {}
    public record Circle(double radius) implements Shape {
        /**
         * Returns a copy with {@code radius} set to the given value.
         *
         * @param radius the new value
         * @return the copy
         */
        public Circle withRadius(double radius) {
            return new Circle(radius);
        }
    }
    public record Square(double side) implements Shape {
        /**
         * Returns a copy with {@code side} set to the given value.
         *
         * @param side the new value
         * @return the copy
         */
        public Square withSide(double side) {
            return new Square(side);
        }
    }
    public enum Color { RED, GREEN }
    public static String word(@Nullable String s) {
        switch (s) {
            case "a" -> {
                return "A";
            }
            case null -> {
                return "none";
            }
            default -> {
                return "other";
            }
        }
    }
    public static String shape(@Nullable Shape s) {
        switch (s) {
            case Circle s$1 -> {
                return "circle";
            }
            case null -> {
                return "nothing";
            }
            default -> {
                return "another shape";
            }
        }
    }
    public static String color(@Nullable Color c) {
        switch (c) {
            case Color.RED -> {
                return "red";
            }
            case null -> {
                return "no color";
            }
            default -> {
                return "another color";
            }
        }
    }
    public static void main(String[] args) {
        System.out.println(word("a") + " " + word(null) + " " + word("b"));
        System.out.println(shape(new Circle(1.0)) + " " + shape(null) + " " + shape(new Square(2.0)));
        System.out.println(color(Color.RED) + " " + color(null) + " " + color(Color.GREEN));
    }
}
