package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.ArrayList;
import java.util.function.Function;

@NullMarked public final class Main {
    private Main() {}
    public static String take(Function<@Nullable String, String> callback) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.apply(null));
    }
    public static String takeNonNull(Function<String, String> callback) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.apply(" strict "));
    }
    public static String takeNested(Function<List<@Nullable String>, String> callback, List<@Nullable String> values) {
        Nulls.param(callback, "callback");
        Nulls.param(values, "values");
        return java.util.Objects.requireNonNull(callback.apply(values));
    }
    public static <T extends @Nullable Object> Function<@Nullable String, T> make(T value) {
        return ignored -> value;
    }
    public static void main(String[] args) {
        final var callback = java.util.Objects.requireNonNull(CallbackApi.nullable("kept"));
        final var alias = callback;
        System.out.println(take((true ? alias : (item -> "other"))));
        final @Nullable String dummy = null;
        final var strict = java.util.Objects.requireNonNull(CallbackApi.strict(dummy));
        System.out.println(takeNonNull((true ? strict : (item -> "other"))));
        final var nested = java.util.Objects.requireNonNull(CallbackApi.nested("nested"));
        final var values = new ArrayList<@Nullable String>();
        values.add(null);
        System.out.println(takeNested((true ? nested : (items -> "other")), values));
        @Nullable String item = "captured";
        final var captured = make(item);
        item = null;
        System.out.println(take(captured));
        System.out.println(item == null);
        final var trimmed = List.of(" pipe ").stream().map(Nulls.asGiven(it -> it.trim())).toList();
        System.out.println(trimmed.getFirst());
    }
}
