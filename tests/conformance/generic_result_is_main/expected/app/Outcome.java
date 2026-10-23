package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public sealed interface Outcome<T> {
    List<String> history();
    default int attempts() {
        return history().size();
    }
    public record Success<T>(T value, List<String> history) implements Outcome<T> {
        /** Creates the record, checking the values of its fields. */
        public Success {
            Nulls.param(value, "value");
            Nulls.elements(history, "history");
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Success<T> withValue(T value) {
            return new Success<>(value, history);
        }
        /**
         * Returns a copy with {@code history} set to the given value.
         *
         * @param history the new value
         * @return the copy
         */
        public Success<T> withHistory(List<String> history) {
            return new Success<>(value, history);
        }
    }
    public record GaveUp<T>(String message, List<String> history) implements Outcome<T> {
        /** Creates the record, checking the values of its fields. */
        public GaveUp {
            Nulls.param(message, "message");
            Nulls.elements(history, "history");
        }
        /**
         * Returns a copy with {@code message} set to the given value.
         *
         * @param message the new value
         * @return the copy
         */
        public GaveUp<T> withMessage(String message) {
            return new GaveUp<>(message, history);
        }
        /**
         * Returns a copy with {@code history} set to the given value.
         *
         * @param history the new value
         * @return the copy
         */
        public GaveUp<T> withHistory(List<String> history) {
            return new GaveUp<>(message, history);
        }
    }
}
