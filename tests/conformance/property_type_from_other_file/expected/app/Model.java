package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Model {
    private Model() {}
    public sealed interface Option<T extends @Nullable Object> {}
    public record Some<T extends @Nullable Object>(T value) implements Option<T> {
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Some<T> withValue(T value) {
            return new Some<>(value);
        }
    }
    public record Missing<T extends @Nullable Object>(String reason) implements Option<T> {
        /** Creates the record, checking the values of its fields. */
        public Missing {
            Nulls.param(reason, "reason");
        }
        /**
         * Returns a copy with {@code reason} set to the given value.
         *
         * @param reason the new value
         * @return the copy
         */
        public Missing<T> withReason(String reason) {
            return new Missing<>(reason);
        }
    }
}
