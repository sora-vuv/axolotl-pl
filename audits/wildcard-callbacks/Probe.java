package foreign;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.jspecify.annotations.NullMarked;

/** Synthetic unchecked factories distinguish wildcard bounds from misplaced annotations. */
@NullMarked
@SuppressWarnings({"unchecked", "rawtypes"})
public final class Probe {
    private Probe() {}

    public static <T extends @Nullable Object, G extends Supplier<String>,
            F extends Function<@Nullable T, ? extends @Nullable List<G>>> F upperSafe(T seed) {
        return (F) (Function<T, List<G>>) value -> List.of();
    }

    public static <T extends @Nullable Object, G extends Supplier<String>,
            F extends Function<@Nullable T, @Nullable ? extends @NonNull List<G>>> F misplacedSafe(T seed) {
        return (F) (Function<T, List<G>>) value -> List.of();
    }

    public static <T extends @Nullable Object, G extends Supplier<String>,
            F extends Function<@Nullable T, @Nullable ? extends @NonNull List<G>>> F misplacedNull(T seed) {
        return (F) (Function<T, @Nullable List<G>>) value -> null;
    }

    public static <T extends @Nullable Object, G extends Supplier<String>,
            F extends Function<@Nullable T, ? extends @Nullable List<G>>> F upperNull(T seed) {
        return (F) (Function<T, @Nullable List<G>>) value -> null;
    }

    public static <T extends @Nullable Object, G extends Supplier<String>,
            F extends Function<@Nullable T, @Nullable List<G>>> F recognizedNull(T seed) {
        return (F) (Function<T, @Nullable List<G>>) value -> null;
    }

    public static <F extends Function<@Nullable String, ? extends @Nullable List<Supplier<String>>>> F preserve(F callback) {
        return callback;
    }

    public static Function<@Nullable String, List<Supplier<String>>> narrow() {
        return value -> List.of();
    }

    public static String take(Function<@Nullable String, List<Supplier<String>>> callback) {
        return "size=" + callback.apply(null).size();
    }

    public static String takeNullable(Function<@Nullable String, @Nullable List<Supplier<String>>> callback) {
        return callback.apply(null) == null ? "null" : "non-null";
    }
}
