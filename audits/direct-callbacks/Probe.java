package foreign;

import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.jspecify.annotations.NullMarked;

/** Synthetic declarations isolate generic-bound metadata; exercised instantiations use Function. */
@NullMarked
@SuppressWarnings({"unchecked", "rawtypes"})
public final class Probe {
    private Probe() {}

    public static String takeArrayCallback(Function<String @Nullable [], String> callback) {
        return callback.apply(null);
    }

    public static String takeStringCallback(Function<@Nullable String, String> callback) {
        return callback.apply(null);
    }

    public static <T extends @Nullable Object, F extends Function<T @NonNull [], String>> List<F> arrayStrict(T value) {
        return (List) List.of((Function<T[], String>) values -> Integer.toString(values.length));
    }

    public static <F extends Function<String @NonNull [], String>> List<F> closedArrayStrict() {
        return (List) List.of((Function<String[], String>) values -> Integer.toString(values.length));
    }

    public static <T extends @Nullable Object, F extends Function<@NonNull T, String>> List<F> stringStrict(T value) {
        return (List) List.of((Function<T, String>) input -> input.toString());
    }

    public static <F extends Function<String, String>> List<F> closedStringStrict() {
        return (List) List.of((Function<String, String>) String::trim);
    }

    public static <T extends @Nullable Object, F extends Function<T @Nullable [], String>> List<F> arrayNullable(T value) {
        return (List) List.of((Function<T[], String>) values -> "safe");
    }

    public static <F extends Function<String @Nullable [], String>> List<F> closedArrayNullable() {
        return (List) List.of((Function<String[], String>) values -> "safe");
    }

    public static <T extends @Nullable Object, F extends Function<@Nullable T, String>> List<F> stringNullable(T value) {
        return (List) List.of((Function<T, String>) input -> "safe");
    }
}
