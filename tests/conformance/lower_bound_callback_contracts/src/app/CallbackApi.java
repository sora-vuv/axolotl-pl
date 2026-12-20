package app;

import java.util.*;
import java.util.function.*;
import org.jspecify.annotations.*;

public class CallbackApi {
    @NullMarked public static String nullable(Function<? super @Nullable String,String> callback) { return callback.apply(null); }
    @NullMarked public static @Nullable String nullableResult(Function<? super @Nullable String,@Nullable String> callback) { return callback.apply(null); }
    @NullMarked public static String subtype(Function<? super ArrayList<@Nullable String>,String> callback) {
        return callback.apply(new ArrayList<>(Arrays.asList((String)null)));
    }
    @NullMarked public static List<@Nullable String> identityNested(Function<? super List<@Nullable String>,List<@Nullable String>> callback) {
        return callback.apply(Arrays.asList((String)null));
    }
    @NullMarked @SafeVarargs public static String variable(Function<? super @Nullable String,String>... callbacks) { return callbacks[0].apply(null); }
    @NullMarked public static int comparator(Comparator<? super @Nullable String> callback) { return callback.compare(null, "x"); }
    @NullMarked public static boolean predicate(Predicate<? super @Nullable String> callback) { return callback.test(null); }
    @NullMarked public static Function<@Nullable Object,String> objectNullable() { return ignored -> "object"; }
    @NullMarked public static Function<Iterable<@Nullable String>,String> iterableNullable() { return ignored -> "nested"; }
    @NullMarked public static <T extends @Nullable Object> Function<@Nullable String,T> nullableCallback(T value) { return ignored -> value; }
}
