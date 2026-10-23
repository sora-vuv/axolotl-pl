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
        public Circle {
            Nulls.param(name, "name");
        }
        public Circle withName(String name) {
            return new Circle(name, radius);
        }
        public Circle withRadius(double radius) {
            return new Circle(name, radius);
        }
    }
    public record Square(String name, double side, @Nullable String label) implements Shape {
        public Square {
            Nulls.param(name, "name");
        }
        public Square withName(String name) {
            return new Square(name, side, label);
        }
        public Square withSide(double side) {
            return new Square(name, side, label);
        }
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
