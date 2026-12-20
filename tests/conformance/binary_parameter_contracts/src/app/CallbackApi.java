package app;

import java.util.function.Function;
import org.jspecify.annotations.*;

@NullMarked public class CallbackApi {
    private final Function<@Nullable String,String> callback;
    public CallbackApi(Function<@Nullable String,String> callback) { this.callback = callback; }
    public static <T extends @Nullable Object> Function<@Nullable String,T> nullable(T value) { return ignored -> value; }
    public static String take(Function<@Nullable String,String> callback) { return callback.apply(null); }
    public String member() { return callback.apply(null); }
    @SafeVarargs public static String spread(Function<@Nullable String,String>... callbacks) { return callbacks[0].apply(null); }
    public static <T extends @Nullable Object> T generic(Function<@Nullable String,T> callback) { return callback.apply(null); }
    public static <T extends @Nullable Object> @NonNull T nn(@NonNull T value) { return value; }
    public static class Child extends CallbackApi { public Child() { super(ignored -> "child"); } }
    @NullUnmarked public static class MethodApi {
        @NullMarked public static String take(Function<@Nullable String,String> callback) { return callback.apply(null); }
    }
}
