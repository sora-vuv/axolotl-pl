package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public record Input(@Nullable String title) {
        /**
         * Returns a copy with {@code title} set to the given value.
         *
         * @param title the new value
         * @return the copy
         */
        public Input withTitle(@Nullable String title) {
            return new Input(title);
        }
    }
    public static Result<String, String> title(Input i) {
        Nulls.param(i, "i");
        return (i.title() == null ? new Err<>("no title") : new Ok<>(i.title()));
    }
    public static void main(String[] args) {
        System.out.println(title(new Input("a")));
        System.out.println(title(new Input(null)));
    }
}
