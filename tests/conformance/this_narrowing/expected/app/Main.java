package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Shape {
        default String name() {
            switch (this) {
                case Circle this$1 -> {
                    return "circle " + this$1.radius();
                }
                case Square this$2 -> {
                    return "square " + this$2.side() + " " + this$2.describe();
                }
                case Label this$3 -> {
                    return "label " + this$3.text + " " + this$3.text.length();
                }
            }
        }
        default double area() {
            if (this instanceof Circle this$1) {
                return this$1.radius() * this$1.radius() + this$1.radius();
            }
            return 0.0;
        }
        default boolean isUnit() {
            if (!(this instanceof Circle this$1)) {
                return false;
            }
            return this$1.radius() == 1.0;
        }
        default boolean named(String other) {
            Nulls.param(other, "other");
            return this instanceof Label this$1 && this$1.text.equals(other);
        }
        default double scaled(double factor) {
            switch (this) {
                case Circle this$1 -> {
                    return this$1.radius() * factor;
                }
                default -> {
                    return 0.0;
                }
            }
        }
    }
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
        public String describe() {
            return "square";
        }
    }
    public static final class Label implements Shape {
        public final String text;
        public Label(String text) {
            Nulls.param(text, "text");
            this.text = text;
        }
    }
    public static void main(String[] args) {
        System.out.println(new Circle(2.0).name());
        System.out.println(new Square(3.0).name());
        System.out.println(new Label("ab").name());
        System.out.println(new Circle(2.0).area());
        System.out.println(new Square(1.0).area());
        System.out.println(new Circle(1.0).isUnit());
        System.out.println(new Square(1.0).isUnit());
        System.out.println(new Label("x").named("x"));
        System.out.println(new Circle(2.0).scaled(1.5));
    }
}
