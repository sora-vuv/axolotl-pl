package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Comparator;
import java.util.List;
import java.util.ArrayList;
import java.util.function.Function;
import java.util.function.UnaryOperator;

@NullMarked public final class Main {
    private Main() {}
    public static String take(Function<@Nullable String, String> callback) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.apply(null));
    }
    public static String identityNullable(Function<@Nullable String, @Nullable String> callback) {
        Nulls.param(callback, "callback");
        return Nulls.<String>or(callback.apply(null), () -> "identity");
    }
    public static String unaryNullable(UnaryOperator<@Nullable String> callback) {
        Nulls.param(callback, "callback");
        return Nulls.<String>or(callback.apply(null), () -> "unary");
    }
    public static int compare(Comparator<@Nullable String> callback) {
        Nulls.param(callback, "callback");
        return callback.compare(null, "x");
    }
    public static boolean nested(Function<List<@Nullable String>, List<@Nullable String>> callback, List<@Nullable String> values) {
        Nulls.param(callback, "callback");
        Nulls.param(values, "values");
        return java.util.Objects.requireNonNull(callback.apply(values)).getFirst() == null;
    }
    public static void main(String[] args) {
        final var callback = java.util.Objects.requireNonNull(CallbackApi.nullable("kept"));
        final var alias = callback;
        System.out.println(take(alias));
        System.out.println(identityNullable(Function.identity()));
        System.out.println(unaryNullable(UnaryOperator.identity()));
        System.out.println(compare(Comparator.nullsFirst(Comparator.naturalOrder())));
        System.out.println(compare(Comparator.nullsLast(Comparator.naturalOrder())));
        final var values = new ArrayList<@Nullable String>();
        values.add(null);
        System.out.println(nested(Function.identity(), values));
    }
}
