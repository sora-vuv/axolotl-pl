package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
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
    public record Rect(double width, double height) implements Shape {
        /**
         * Returns a copy with {@code width} set to the given value.
         *
         * @param width the new value
         * @return the copy
         */
        public Rect withWidth(double width) {
            return new Rect(width, height);
        }
        /**
         * Returns a copy with {@code height} set to the given value.
         *
         * @param height the new value
         * @return the copy
         */
        public Rect withHeight(double height) {
            return new Rect(width, height);
        }
    }
    public record Empty(@Nullable String label) implements Shape {
        /**
         * Returns a copy with {@code label} set to the given value.
         *
         * @param label the new value
         * @return the copy
         */
        public Empty withLabel(@Nullable String label) {
            return new Empty(label);
        }
    }
    public static double area(Shape shape) {
        Nulls.param(shape, "shape");
        switch (shape) {
            case Circle shape$1 -> {
                return 3.0 * shape$1.radius() * shape$1.radius();
            }
            case Rect shape$2 -> {
                return shape$2.width() * shape$2.height();
            }
            case Empty shape$3 -> {
                return 0.0;
            }
        }
    }
    public static String name(Shape shape) {
        Nulls.param(shape, "shape");
        switch (shape) {
            case Circle shape$1 -> {
                return "circle";
            }
            case Rect shape$2 -> {
                final var big = shape$2.width() > 10.0;
                return "rect " + big;
            }
            case Empty shape$3 -> {
                return Nulls.<String>or(shape$3.label(), () -> "nothing");
            }
        }
    }
    public static String size(int n) {
        switch (n) {
            case 0 -> {
                return "none";
            }
            case 1, 2 -> {
                return "few";
            }
            default -> {
                return "many";
            }
        }
    }
    public static int kind(String word) {
        Nulls.param(word, "word");
        final var length = switch (word) {
            case "a" -> 1;
            case "bb" -> 2;
            default -> {
                yield word.length() * 10;
            }
        };
        return length + 1;
    }
    public static void show(Shape shape) {
        Nulls.param(shape, "shape");
        switch (shape) {
            case Circle shape$1 -> {
                System.out.println("circle " + shape$1.radius());
            }
            case Rect shape$2 -> {
                System.out.println("rect");
                System.out.println(shape$2.width());
            }
            case Empty shape$3 -> {
                System.out.println("empty");
            }
        }
    }
    public static Shape pick() {
        return new Rect(2.0, 3.0);
    }
    public static String bound() {
        final var e$e1 = pick();
        switch (e$e1) {
            case Circle e$2 -> {
                return "c";
            }
            case Rect e$3 -> {
                return "r " + e$3.width();
            }
            default -> {
                return "other";
            }
        }
    }
    public static final Shape shape = new Circle(9.0);
    public static double nested() {
        final var shape$e1 = pick();
        switch (shape$e1) {
            case Rect shape$2 -> {
                switch (shape$e1) {
                    case Circle shape$3 -> {
                        return shape$3.radius();
                    }
                    case Rect shape$4 -> {
                        return shape$4.width();
                    }
                    case Empty shape$5 -> {
                        return 0.0;
                    }
                }
            }
            default -> {
                return -1.0;
            }
        }
    }
    public static String nestedNumber() {
        final var n$e1 = 1;
        switch (n$e1) {
            case 1 -> {
                switch (n$e1) {
                    case 1 -> {
                        return "one";
                    }
                    default -> {
                        return "wrong";
                    }
                }
            }
            default -> {
                return "other";
            }
        }
    }
    public static final String key = "outer";
    public static String nestedLong() {
        final var key$e1 = 17L;
        switch (key$e1 == 17L ? 0 : -1) {
            case 0 -> {
                final var $e2 = key$e1;
                switch ($e2 == 17 ? 0 : -1) {
                    case 0 -> {
                        return "long";
                    }
                    default -> {
                        return "wrong";
                    }
                }
            }
            default -> {
                return "other";
            }
        }
    }
    public static void main(String[] args) {
        System.out.println(area(new Circle(2.0)));
        System.out.println(area(new Rect(2.0, 3.0)));
        System.out.println(name(new Rect(20.0, 1.0)));
        System.out.println(name(new Empty(null)));
        System.out.println(size(0) + size(2) + size(9));
        System.out.println(kind("a") + kind("zzz"));
        show(new Circle(1.0));
        show(new Rect(1.0, 2.0));
        show(new Empty(null));
        System.out.println(bound());
        System.out.println(nested());
        System.out.println(nestedNumber());
        System.out.println(area(shape));
        System.out.println(nestedLong());
        System.out.println(key);
    }
}
