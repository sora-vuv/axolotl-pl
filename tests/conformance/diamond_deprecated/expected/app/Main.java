package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;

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
    public static void main(String[] args) {
        final List<String> xs = new ArrayList<>();
        xs.add("a");
        System.out.println(xs);
        System.out.println(new Box<>(1));
        System.out.println(new Box<String>("typed"));
    }
}
