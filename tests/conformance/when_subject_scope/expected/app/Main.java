package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Shape {}
    public interface Named {}
    public record Circle(int radius) implements Shape, Named {
        /**
         * Returns a copy with {@code radius} set to the given value.
         *
         * @param radius the new value
         * @return the copy
         */
        public Circle withRadius(int radius) {
            return new Circle(radius);
        }
    }
    public record Square(int side) implements Shape, Named {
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
    public static final Named s = new Square(9);
    public static Shape pick() {
        return new Circle(3);
    }
    public static int direct() {
        final var s$e1 = pick();
        final var $t1 = switch (s$e1) {
            case Circle s$2 -> s$2;
            default -> s$e1;
        };
        switch ($t1) {
            case Circle $s3 -> {
                return 3;
            }
            case Square $s4 -> {
                return 5;
            }
        }
    }
    public static int viaLocal() {
        final var s$e1 = pick();
        final var z = switch (s$e1) {
            case Circle s$2 -> s$2;
            default -> s$e1;
        };
        switch (z) {
            case Circle z$3 -> {
                return 3;
            }
            case Square z$4 -> {
                return 5;
            }
        }
    }
    public static int narrowed(Named n) {
        Nulls.param(n, "n");
        final var $t1 = switch (n) {
            case Shape n$1 -> n$1;
            default -> throw new IllegalArgumentException("expected Shape");
        };
        switch ($t1) {
            case Circle $s2 -> {
                return 3;
            }
            case Square $s3 -> {
                return 5;
            }
        }
    }
    public static int armLocal(boolean flag) {
        final var $e1 = flag;
        final var z = switch ($e1 == true ? 0 : -1) {
            case 0 -> {
                final var s = pick();
                yield s;
            }
            default -> {
                final var s = pick();
                yield s;
            }
        };
        switch (z) {
            case Circle z$2 -> {
                return 3;
            }
            case Square z$3 -> {
                return 5;
            }
        }
    }
    public static int rebound(Named n) {
        Nulls.param(n, "n");
        switch (n) {
            case Shape n$1 -> {
                final var s$e2 = n$1;
                switch (s$e2) {
                    case Circle s$3 -> {
                        return s$3.radius();
                    }
                    case Square s$4 -> {
                        return s$4.side();
                    }
                }
            }
            default -> {
                return 0;
            }
        }
    }
    public static void main(String[] args) {
        System.out.println(direct());
        System.out.println(viaLocal());
        System.out.println(narrowed(s));
        System.out.println(armLocal(true));
        System.out.println(rebound(new Circle(3)));
        System.out.println(rebound(new Square(5)));
    }
}
