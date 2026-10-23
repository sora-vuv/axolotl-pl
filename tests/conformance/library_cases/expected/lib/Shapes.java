package lib;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Shapes {
    private Shapes() {}
    public sealed interface Shape {}
    public record Circle(int r) implements Shape {
        public Circle withR(int r) {
            return new Circle(r);
        }
    }
    public record Square(int side) implements Shape {
        public Square withSide(int side) {
            return new Square(side);
        }
    }
    public record Dot(int x) implements Shape {
        public Dot withX(int x) {
            return new Dot(x);
        }
    }
    public enum Level { LOW, MID, HIGH }
}
