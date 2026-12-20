package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public record Box<T extends @Nullable Object>(T value) {
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Box<T> withValue(T value) {
            return new Box<>(value);
        }
    }
    public static String greet(@Nullable String name) {
        return "Hello, " + Nulls.<String>or(name, () -> "stranger");
    }
    public static String shown(@Nullable String name) {
        return "name=" + String.valueOf(name);
    }
    public static <T extends @Nullable Object> String describe(Box<T> box) {
        Nulls.param(box, "box");
        return "Box(" + box.value() + ")";
    }
    public static String checked(@Nullable String name) {
        if (name == null) {
            return "none";
        }
        return "got " + name;
    }
    public static void main(String[] args) {
        System.out.println(greet(null));
        System.out.println(greet("Ann"));
        System.out.println(shown(null));
        System.out.println(describe(new Box<@Nullable String>(null)));
        System.out.println(checked(null) + " " + checked("x"));
        final @Nullable String missing = null;
        System.out.println(missing);
    }
}
