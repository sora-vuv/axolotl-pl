package app;

import java.lang.annotation.*;
import java.util.function.Function;
import org.jspecify.annotations.*;

public class CallbackApi {
    @Target(ElementType.TYPE_USE) @Retention(RetentionPolicy.RUNTIME) public @interface Tag {}
    @NullMarked public static @Tag @NonNull Function<@Nullable String,@NonNull String> safe() { return ignored -> "safe"; }
    @NullMarked public static @Tag @Nullable Function<@Nullable String,@Nullable String> maybe() { return ignored -> null; }
    @NullMarked public static @Tag @NonNull Function<@Nullable String,@Nullable String> nullResult() { return ignored -> null; }
    @NullMarked public static String take(Function<? super @Nullable String,String> callback) { return callback.apply(null); }
    @NullMarked public static @Nullable String takeNullable(Function<? super @Nullable String,@Nullable String> callback) { return callback.apply(null); }
}
