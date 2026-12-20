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
    public static final Shape current = new Sq(9);
    public static int guarded(@Nullable Shape s) {
        final var current$e1 = s;
        switch (current$e1) {
            case null -> {
                return 0;
            }
            default -> {
                if (current$e1 instanceof Sq current$2) {
                    return current$2.side();
                }
                if (current$e1 instanceof Circle current$3) {
                    return current$3.r();
                }
                return -1;
            }
        }
    }
    public static void main(String[] args) {
        System.out.println(size(new Sq(5)));
        System.out.println(size(new Circle(1)));
        System.out.println(guarded(new Circle(3)));
        System.out.println(guarded(new Sq(7)));
        System.out.println(guarded(null));
    }
}
