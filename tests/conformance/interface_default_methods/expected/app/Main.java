package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static final class Collector implements Handler<List<String>> {
        public final ArrayList<String> items = new ArrayList<String>();
        @Override public void value(String text) {
            Nulls.param(text, "text");
            items.add(text);
        }
    }
    public interface Named {
        String name();
        List<String> tags();
        default String greeting() {
            return "hello, " + name() + describe();
        }
        default String describe() {
            return (tags().isEmpty() ? "" : " " + tags());
        }
        default String shout() {
            return loud(this.greeting());
        }
        private String loud(String text) {
            return text.toUpperCase();
        }
    }
    public record Person(String name, List<String> tags) implements Named {
        /** Creates the record, checking the values of its fields. */
        public Person {
            Nulls.param(name, "name");
            Nulls.elements(tags, "tags");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Person withName(String name) {
            return new Person(name, tags);
        }
        /**
         * Returns a copy with {@code tags} set to the given value.
         *
         * @param tags the new value
         * @return the copy
         */
        public Person withTags(List<String> tags) {
            return new Person(name, tags);
        }
    }
    public static final class Robot implements Named {
        public final String name;
        public final List<String> tags;
        public Robot(String name) {
            Nulls.param(name, "name");
            this.name = name;
            this.tags = List.of("metal");
        }
        @Override public String describe() {
            return " beep" + Named.super.describe();
        }
        @Override public String name() { return name; }
        @Override public List<String> tags() { return tags; }
    }
    public interface Coded {
        int code();
        String label();
    }
    public interface Labeled extends Coded {
        @Override default String label() {
            return "#" + code();
        }
    }
    public enum Planet implements Labeled {
        EARTH(3), MARS(4);
        public final int code;
        Planet(int code) {
            this.code = code;
        }
        @Override public int code() { return code; }
    }
    public sealed interface Shape {
        double area();
        default boolean big() {
            return area() > 10.0;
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
        @Override public double area() {
            return side * side;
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
        @Override public double area() {
            return 0.0;
        }
    }
    public static String kind(Shape shape) {
        Nulls.param(shape, "shape");
        switch (shape) {
            case Square shape$1 -> {
                return "square " + shape$1.big();
            }
            case Dot shape$2 -> {
                return "dot " + shape$2.big();
            }
        }
    }
    public static void main(String[] args) {
        final var collector = new Collector();
        Handler.parse(List.of("a", "b"), collector);
        collector.endArray(collector.startArray());
        System.out.println(collector.items);
        Handler.parse(List.of("c"), JavaUse.silent());
        System.out.println(new Person("ann", List.of()).greeting());
        System.out.println(new Person("bob", List.of("x")).shout());
        System.out.println(new Robot("r2").greeting());
        System.out.println(Planet.EARTH.label() + " " + Planet.MARS.label());
        System.out.println(kind(new Square(4.0)) + ", " + kind(new Dot(1)));
        System.out.println(JavaUse.run());
    }
}
