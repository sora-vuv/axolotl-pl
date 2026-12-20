package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Model {
    private Model() {}
    public enum Level { LOW, MID, HIGH }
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
}
