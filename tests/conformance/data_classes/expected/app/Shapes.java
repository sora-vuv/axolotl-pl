package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Shapes {
    private Shapes() {}
    public sealed interface Shape {
        String name();
    }
    public sealed interface Round extends Shape {}
    public record Circle(String name, double radius) implements Round {
        /** Creates the record, checking the values of its fields. */
        public Circle {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Circle withName(String name) {
            return new Circle(name, radius);
        }
        /**
         * Returns a copy with {@code radius} set to the given value.
         *
         * @param radius the new value
         * @return the copy
         */
        public Circle withRadius(double radius) {
            return new Circle(name, radius);
        }
    }
    public record Square(String name, double side, @Nullable String label) implements Shape {
        /** Creates the record, checking the values of its fields. */
        public Square {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Square withName(String name) {
            return new Square(name, side, label);
        }
        /**
         * Returns a copy with {@code side} set to the given value.
         *
         * @param side the new value
         * @return the copy
         */
        public Square withSide(double side) {
            return new Square(name, side, label);
        }
        /**
         * Returns a copy with {@code label} set to the given value.
         *
         * @param label the new value
         * @return the copy
         */
        public Square withLabel(@Nullable String label) {
            return new Square(name, side, label);
        }
    }
    @SuppressWarnings("EffectivelyPrivate") private record Hidden(int id) {}
    public static double area(Shape shape) {
        Nulls.param(shape, "shape");
        return 0.0;
    }
    public static String describe(@Nullable String label) {
        return Nulls.<String>or(label, () -> "none");
    }
}
