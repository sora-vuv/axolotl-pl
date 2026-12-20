package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Shape {}
    public record Point(double x, double y) {
        /**
         * Returns a copy with {@code x} set to the given value.
         *
         * @param x the new value
         * @return the copy
         */
        public Point withX(double x) {
            return new Point(x, y);
        }
        /**
         * Returns a copy with {@code y} set to the given value.
         *
         * @param y the new value
         * @return the copy
         */
        public Point withY(double y) {
            return new Point(x, y);
        }
    }
    public record Circle(double radius, Point center) implements Shape {
        /** Creates the record, checking the values of its fields. */
        public Circle {
            Nulls.param(center, "center");
        }
        /**
         * Returns a copy with {@code radius} set to the given value.
         *
         * @param radius the new value
         * @return the copy
         */
        public Circle withRadius(double radius) {
            return new Circle(radius, center);
        }
        /**
         * Returns a copy with {@code center} set to the given value.
         *
         * @param center the new value
         * @return the copy
         */
        public Circle withCenter(Point center) {
            return new Circle(radius, center);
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
    public record Box<T extends @Nullable Object>(T item, String label) {
        /** Creates the record, checking the values of its fields. */
        public Box {
            Nulls.param(label, "label");
        }
        /**
         * Returns a copy with {@code item} set to the given value.
         *
         * @param item the new value
         * @return the copy
         */
        public Box<T> withItem(T item) {
            return new Box<>(item, label);
        }
        /**
         * Returns a copy with {@code label} set to the given value.
         *
         * @param label the new value
         * @return the copy
         */
        public Box<T> withLabel(String label) {
            return new Box<>(item, label);
        }
    }
    public static double area(Shape shape) {
        Nulls.param(shape, "shape");
        switch (shape) {
            case Circle shape$1 -> {
                return 3.0 * shape$1.radius() * shape$1.radius();
            }
            case Square shape$2 -> {
                return shape$2.side() * shape$2.side();
            }
        }
    }
    public static double radiusIf(Shape shape) {
        Nulls.param(shape, "shape");
        if (shape instanceof Circle shape$1) {
            return shape$1.radius();
        }
        return 0.0;
    }
    public static double radiusAfter(Shape x) {
        Nulls.param(x, "x");
        if (!(x instanceof Circle x$1)) {
            return 0.0;
        }
        return x$1.radius();
    }
    public static double radiusAfterOther(Shape x) {
        Nulls.param(x, "x");
        if (x instanceof Square x$1) {
            return x$1.side();
        }
        return ((Circle) x).radius();
    }
    public static boolean big(Shape shape) {
        Nulls.param(shape, "shape");
        return shape instanceof Circle shape$1 && shape$1.radius() > 1.0;
    }
    public static boolean small(Shape shape) {
        Nulls.param(shape, "shape");
        return !(shape instanceof Circle shape$1) || shape$1.radius() < 1.0;
    }
    public static String describe(Shape shape) {
        Nulls.param(shape, "shape");
        if (shape instanceof Circle shape$1 && shape$1.center().x() > 0.0) {
            return "right " + shape$1.radius();
        }
        return "other";
    }
    public static Shape make() {
        return new Circle(2.0, new Point(1.0, 2.0));
    }
    public static double subject() {
        final var s$e1 = make();
        switch (s$e1) {
            case Circle s$2 -> {
                return s$2.radius();
            }
            case Square s$3 -> {
                return s$3.side();
            }
        }
    }
    public static double ifValue(Shape s) {
        Nulls.param(s, "s");
        return (s instanceof Circle s$1 ? s$1.radius() : 0.0);
    }
    public static double local() {
        final var s = make();
        if (s instanceof Circle s$1) {
            return s$1.center().x();
        }
        return 0.0;
    }
    public static List<Double> piped(List<Shape> shapes) {
        Nulls.param(shapes, "shapes");
        return shapes.stream().filter(it -> it instanceof Circle it$1).<Circle>map(Circle.class::cast).map(Nulls.nonNull(it -> it.radius())).toList();
    }
    public static List<Double> pipedNamed(List<Shape> shapes) {
        Nulls.param(shapes, "shapes");
        return shapes.stream().filter(s -> s instanceof Circle s$1).<Circle>map(Circle.class::cast).limit(5).map(Nulls.nonNull(s -> s.center().y())).toList();
    }
    public static List<Double> inLambda(List<Shape> shapes) {
        Nulls.param(shapes, "shapes");
        return shapes.stream().map(Nulls.nonNull(it -> (it instanceof Circle it$1 ? it$1.radius() : 0.0))).toList();
    }
    public static void loop(List<Shape> shapes) {
        Nulls.param(shapes, "shapes");
        for (final var s : shapes) {
            if (s instanceof Square s$1) {
                System.out.println("square " + s$1.side());
            }
        }
    }
    public static double center(Shape shape) {
        Nulls.param(shape, "shape");
        switch (shape) {
            case Circle shape$1 -> {
                return shape$1.center().x() + shape$1.center().y();
            }
            default -> {
                return 0.0;
            }
        }
    }
    public static String label(Object o) {
        Nulls.param(o, "o");
        return (o instanceof Box<?> o$1 ? o$1.label() : "-");
    }
    public static void main(String[] args) {
        final var c = make();
        final var q = new Square(3.0);
        System.out.println(area(c) + area(q));
        System.out.println(radiusIf(c));
        System.out.println(radiusAfter(c) + radiusAfter(q));
        System.out.println(radiusAfterOther(c) + radiusAfterOther(q));
        System.out.println(big(c) && !big(q));
        System.out.println(small(q));
        System.out.println(describe(c) + describe(q));
        System.out.println(subject());
        System.out.println(ifValue(c));
        System.out.println(local());
        System.out.println(piped(List.<Shape>of(c, q)));
        System.out.println(pipedNamed(List.<Shape>of(c, q)));
        System.out.println(inLambda(List.<Shape>of(c, q)));
        loop(List.<Shape>of(c, q));
        System.out.println(center(c));
        System.out.println(label(new Box<String>("x", "box")) + label("y"));
    }
}
