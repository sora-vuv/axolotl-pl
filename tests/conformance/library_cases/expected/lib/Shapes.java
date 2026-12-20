package lib;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Shapes {
    private Shapes() {}
    public sealed interface Shape {}
    public record Circle(int r) implements Shape {
        /**
         * Returns a copy with {@code r} set to the given value.
         *
         * @param r the new value
         * @return the copy
         */
        public Circle withR(int r) {
            return new Circle(r);
        }
    }
    public record Square(int side) implements Shape {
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
    public record Dot(int x) implements Shape {
        /**
         * Returns a copy with {@code x} set to the given value.
         *
         * @param x the new value
         * @return the copy
         */
        public Dot withX(int x) {
            return new Dot(x);
        }
    }
    public enum Level { LOW, MID, HIGH }
}
