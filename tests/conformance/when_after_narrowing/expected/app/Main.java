package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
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
    public record Sq(int side) implements Shape {
        /**
         * Returns a copy with {@code side} set to the given value.
         *
         * @param side the new value
         * @return the copy
         */
        public Sq withSide(int side) {
            return new Sq(side);
        }
    }
    public static int size(Shape s) {
        Nulls.param(s, "s");
        if (!(s instanceof Sq s$1)) {
            return 0;
        }
        switch (s) {
            case Circle s$2 -> {
                return 1;
            }
            case Sq s$3 -> {
                return s$3.side();
            }
        }
    }
    public static void main(String[] args) {
        System.out.println(size(new Sq(5)));
        System.out.println(size(new Circle(1)));
    }
}
