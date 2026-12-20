package app;

import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

@NullMarked
public final class CallbackApi {
    public static <T extends @Nullable Object> Function<@Nullable String, T> nullable(T value) {
        return ignored -> value;
    }
    public static <T extends @Nullable Object> Function<@NonNull T, String> strict(T ignored) {
        return value -> value.toString().trim();
    }
    public static <T extends @Nullable Object> Function<List<@Nullable String>, T> nested(T value) {
        return ignored -> value;
    }
}
