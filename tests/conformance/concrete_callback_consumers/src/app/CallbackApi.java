package app;

import java.util.function.Function;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked public final class CallbackApi {
    public static <T extends @Nullable Object> Function<@Nullable String,T> nullable(T value) {
        return ignored -> value;
    }
}
