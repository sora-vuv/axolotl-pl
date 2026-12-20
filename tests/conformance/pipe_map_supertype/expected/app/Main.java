package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Shape {}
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
    public record Box(int w) implements Shape {
        /**
         * Returns a copy with {@code w} set to the given value.
         *
         * @param w the new value
         * @return the copy
         */
        public Box withW(int w) {
            return new Box(w);
        }
    }
    public record Group(List<Shape> shapes) {
        /** Creates the record, checking the values of its fields. */
        public Group {
            Nulls.elements(shapes, "shapes");
        }
        /**
         * Returns a copy with {@code shapes} set to the given value.
         *
         * @param shapes the new value
         * @return the copy
         */
        public Group withShapes(List<Shape> shapes) {
            return new Group(shapes);
        }
    }
    public static List<Shape> dots(List<Integer> xs) {
        Nulls.param(xs, "xs");
        return xs.stream().<Shape>map(Nulls.nonNull(it -> new Dot(it))).toList();
    }
    public static List<Shape> boxes(List<Integer> xs) {
        Nulls.param(xs, "xs");
        return xs.stream().<Shape>map(Nulls.nonNull(it -> new Box(it))).distinct().limit(2).toList();
    }
    public static void main(String[] args) {
        final List<Shape> typed = List.of(1, 2).stream().<Shape>map(Nulls.nonNull(it -> new Dot(it))).toList();
        final List<Dot> positive = List.of(-1, 3).stream().map(Nulls.nonNull(it -> new Dot(it))).filter(it -> it.x() > 0).toList();
        final List<Shape> boxed = List.of(4).stream().<Shape>map(Nulls.nonNull(it -> new Box(it))).toList();
        final var group = new Group(boxed);
        System.out.println(typed);
        System.out.println(positive);
        System.out.println(dots(List.of(5)));
        System.out.println(boxes(List.of(6, 6, 7, 8)));
        System.out.println(group.shapes().size());
    }
}
