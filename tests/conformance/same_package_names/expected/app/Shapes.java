package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Shapes {
    private Shapes() {}
    public sealed interface Shape {}
    public record Circle(double r) implements Shape {
        /**
         * Returns a copy with {@code r} set to the given value.
         *
         * @param r the new value
         * @return the copy
         */
        public Circle withR(double r) {
            return new Circle(r);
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
    public enum Level { LOW, HIGH }
    public static final double unit = 1.0;
    public static double area(Shape s) {
        Nulls.param(s, "s");
        switch (s) {
            case Circle s$1 -> {
                return 3.0 * s$1.r() * s$1.r() * unit;
            }
            case Square s$2 -> {
                return s$2.side() * s$2.side();
            }
        }
    }
    public static int twice(int n) {
        return n * 2;
    }
}
