package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Shape {
        String name();
    }
    public record Circle(String name, double radius) implements Shape {
        /** Creates the record, checking the values of its fields. */
        public Circle {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Circle withName(String name) {
            return new Circle(name, radius);
        }
        /**
         * Returns a copy with {@code radius} set to the given value.
         *
         * @param radius the new value
         * @return the copy
         */
        public Circle withRadius(double radius) {
            return new Circle(name, radius);
        }
    }
    public record Square(String name, double side) implements Shape {
        /** Creates the record, checking the values of its fields. */
        public Square {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Square withName(String name) {
            return new Square(name, side);
        }
        /**
         * Returns a copy with {@code side} set to the given value.
         *
         * @param side the new value
         * @return the copy
         */
        public Square withSide(double side) {
            return new Square(name, side);
        }
    }
    public record Member(String name, @Nullable String email) {
        /** Creates the record, checking the values of its fields. */
        public Member {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Member withName(String name) {
            return new Member(name, email);
        }
        /**
         * Returns a copy with {@code email} set to the given value.
         *
         * @param email the new value
         * @return the copy
         */
        public Member withEmail(@Nullable String email) {
            return new Member(name, email);
        }
    }
    public static List<Circle> circles(List<Shape> shapes) {
        Nulls.param(shapes, "shapes");
        return shapes.stream().filter(it -> it instanceof Circle it$1).<Circle>map(Circle.class::cast).toList();
    }
    public static List<Double> radii(List<Shape> shapes) {
        Nulls.param(shapes, "shapes");
        return shapes.stream().filter(it -> it instanceof Circle it$1).<Circle>map(Circle.class::cast).map(Nulls.nonNull(it -> it.radius())).toList();
    }
    public static List<String> emails(List<Member> members) {
        Nulls.param(members, "members");
        return Nulls.nonNulls(members.stream().map(Nulls.nullable(it -> it.email())).filter(it -> it != null)).toList();
    }
    public static void main(String[] args) {
        final List<Shape> shapes = List.<Shape>of(new Circle("a", 1.5), new Square("b", 2.0), new Circle("c", 2.5));
        System.out.println(circles(shapes).size());
        System.out.println(radii(shapes));
        final var members = List.of(new Member("x", "x@e.org"), new Member("y", null), new Member("z", "z@e.org"));
        System.out.println(emails(members));
    }
}
