package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Shape {}
    public record Circle(int radius) implements Shape {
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
    public static int length(String s) {
        Nulls.param(s, "s");
        if (s.isEmpty()) {
            throw new IllegalArgumentException("empty");
        }
        final var n = s.length();
        return n;
    }
    public static int radius(Shape shape) {
        Nulls.param(shape, "shape");
        if (!(shape instanceof Circle shape$1)) {
            throw new IllegalArgumentException("not a circle: " + ((Square) shape));
        }
        final var r = shape$1.radius();
        return r;
    }
    public static int side(Shape shape) {
        Nulls.param(shape, "shape");
        if (!(shape instanceof Square shape$1)) {
            throw new IllegalArgumentException("not a square");
        }
        return shape$1.side();
    }
    public static int half(int n) {
        if (n % 2 != 0) {
            throw new IllegalArgumentException(n + " is odd");
        }
        return n / 2;
    }
    public static String sign(int n) {
        if (n < -100) {
            throw new IllegalArgumentException("too small");
        }
        if (n > 100) {
            throw new IllegalArgumentException("too large");
        }
        return (n < 0 ? "negative" : "not negative");
    }
    public static List<Integer> doubled(List<Integer> xs) {
        Nulls.param(xs, "xs");
        return xs.stream().map(Nulls.nonNull(it -> switch (0) {
            default -> {
                if (it < 0) {
                    throw new IllegalArgumentException("negative " + it);
                } else {
                    yield it * 2;
                }
            }
        })).toList();
    }
    public static String labelled(@Nullable String name) {
        if (name == null) {
            throw new IllegalStateException("no name");
        }
        return "name: " + (name.trim());
    }
    public static void show(String label, java.util.function.Supplier<Object> run) {
        Nulls.param(label, "label");
        Nulls.param(run, "run");
        final var text = Attempts.attempt(() -> run.get().toString(), e -> "failed: " + Nulls.or(e.getMessage(), () -> ""));
        System.out.println(label + " " + text);
    }
    public static void main(String[] args) {
        show("length", () -> length("four"));
        show("length", () -> length(""));
        show("radius", () -> radius(new Circle(3)));
        show("radius", () -> radius(new Square(2)));
        show("side", () -> side(new Square(2)));
        show("side", () -> side(new Circle(1)));
        show("half", () -> half(8));
        show("half", () -> half(7));
        show("sign", () -> sign(-5));
        show("sign", () -> sign(500));
        show("sign", () -> sign(-500));
        show("doubled", () -> doubled(List.of(1, 2)));
        show("doubled", () -> doubled(List.of(1, -2)));
        show("labelled", () -> labelled(" Ann "));
        show("labelled", () -> labelled(null));
    }
}
