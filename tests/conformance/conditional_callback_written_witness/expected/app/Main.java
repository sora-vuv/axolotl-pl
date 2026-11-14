package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.ArrayList;
import java.util.function.Function;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.concurrent.atomic.AtomicInteger;

@NullMarked public final class Main {
    private Main() {}
    public static <T extends @Nullable Object, R extends @Nullable Object> R apply(Function<T, R> callback, T value) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.apply(value));
    }
    public static <T extends @Nullable Object> void accept(Consumer<T> callback, T value) {
        Nulls.param(callback, "callback");
        callback.accept(value);
    }
    public static String selected(boolean flag, Function<@Nullable String, String> a, Function<@Nullable String, String> b, String input) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        Nulls.param(input, "input");
        return apply(Nulls.<Function<@Nullable String, String>>box((flag ? a : b)), input);
    }
    public static String mixed(boolean flag, Function<@Nullable String, String> callback, String input) {
        Nulls.param(callback, "callback");
        Nulls.param(input, "input");
        return apply(Nulls.<Function<@Nullable String, String>>box((flag ? callback : (item -> Nulls.or(item, () -> "empty")))), input);
    }
    public static Object choose(Function<String, String> callback) {
        Nulls.param(callback, "callback");
        return callback;
    }
    public static <T extends @Nullable Object, R extends @Nullable Object> Object generic(Function<T, R> callback, T value) {
        Nulls.param(callback, "callback");
        return callback;
    }
    public static boolean inherited(boolean flag, UnaryOperator<String> callback) {
        Nulls.param(callback, "callback");
        return choose((flag ? callback : (text -> "safe"))) instanceof UnaryOperator;
    }
    public static boolean inheritedGeneric(boolean flag, UnaryOperator<String> callback) {
        Nulls.param(callback, "callback");
        return generic((flag ? callback : (text -> "safe")), "x") instanceof UnaryOperator;
    }
    public static void main(String[] args) {
        final Function<@Nullable String, String> echo = text -> Nulls.or(text, () -> "null");
        final Function<@Nullable String, String> other = text -> "other";
        System.out.println(selected(true, echo, other, "kept"));
        System.out.println(selected(false, echo, other, "kept"));
        System.out.println(mixed(false, echo, "safe"));
        final var calls = new AtomicInteger();
        System.out.println(apply(Nulls.<Function<@Nullable String, String>>box((calls.incrementAndGet() == 1 ? echo : (text -> "wrong"))), "once"));
        System.out.println(calls.get());
        final var values = new ArrayList<@Nullable String>();
        values.add(null);
        final Function<List<@Nullable String>, Integer> size = entries -> entries.size();
        System.out.println(apply(Nulls.<Function<List<@Nullable String>, Integer>>box((true ? size : (entries -> entries.size() + 10))), values));
        final Consumer<List<@Nullable String>> append = entries -> entries.add(null);
        accept(Nulls.<Consumer<List<@Nullable String>>>box((true ? append : (entries -> entries.clear()))), values);
        System.out.println(values.size());
        final UnaryOperator<String> unary = text -> text;
        System.out.println(inherited(true, unary));
        System.out.println(inherited(false, unary));
        System.out.println(inheritedGeneric(false, unary));
    }
}
