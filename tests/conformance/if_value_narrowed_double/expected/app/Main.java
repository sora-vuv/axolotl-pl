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
    public record Dot() implements Shape {}
    public static double size(Shape s) {
        Nulls.param(s, "s");
        return (s instanceof Circle s$1 ? Double.valueOf(s$1.radius()) : Nulls.toDouble((s instanceof Square s$2 ? s$2.side() : 0.0)));
    }
    public static String label(Shape s) {
        Nulls.param(s, "s");
        return (s instanceof Circle s$1 ? "circle " + s$1.radius() : (s instanceof Square s$2 ? "square " + s$2.side() : "dot"));
    }
    public static void main(String[] args) {
        System.out.println(size(new Circle(1.5)));
        System.out.println(size(new Square(2.0)));
        System.out.println(size(new Dot()));
        System.out.println(label(new Square(3.0)));
    }
}
