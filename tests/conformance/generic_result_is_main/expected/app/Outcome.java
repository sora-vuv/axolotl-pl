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
        public Success {
            Nulls.param(value, "value");
            Nulls.elements(history, "history");
        }
        public Success<T> withValue(T value) {
            return new Success<>(value, history);
        }
        public Success<T> withHistory(List<String> history) {
            return new Success<>(value, history);
        }
    }
    public record GaveUp<T>(String message, List<String> history) implements Outcome<T> {
        public GaveUp {
            Nulls.param(message, "message");
            Nulls.elements(history, "history");
        }
        public GaveUp<T> withMessage(String message) {
            return new GaveUp<>(message, history);
        }
        public GaveUp<T> withHistory(List<String> history) {
            return new GaveUp<>(message, history);
        }
    }
}
