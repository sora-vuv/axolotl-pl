package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.ArrayList;
import java.util.function.Function;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.BiFunction;

@NullMarked public final class Main {
    private Main() {}
    public static <T extends @Nullable Object, R extends @Nullable Object> Function<T, R> choose(Function<T, R> callback) {
        Nulls.param(callback, "callback");
        return callback;
    }
    public static Function<List<@Nullable String>, Integer> selected(boolean flag, Function<List<@Nullable String>, Integer> a, Function<List<@Nullable String>, Integer> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return choose(Nulls.<Function<List<@Nullable String>, Integer>>box((flag ? a : b)));
    }
    public static Consumer<List<@Nullable String>> consume(boolean flag, Consumer<List<@Nullable String>> a, Consumer<List<@Nullable String>> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return (flag ? a : b);
    }
    public static Predicate<List<@Nullable String>> test(boolean flag, Predicate<List<@Nullable String>> a, Predicate<List<@Nullable String>> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return (flag ? a : b);
    }
    public static Function<@Nullable String, Integer> scalar(boolean flag, Function<@Nullable String, Integer> a, Function<@Nullable String, Integer> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return (flag ? a : b);
    }
    public static BiFunction<Integer, List<@Nullable String>, Integer> combine(boolean flag, BiFunction<Integer, List<@Nullable String>, Integer> a, BiFunction<Integer, List<@Nullable String>, Integer> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return (flag ? a : b);
    }
    public static <T extends @Nullable Object> ArrayList<Function<T, Integer>> wrap(Function<T, Integer> callback) {
        Nulls.param(callback, "callback");
        final var callbacks = new ArrayList<Function<T, Integer>>();
        callbacks.add(callback);
        return callbacks;
    }
    public static List<Function<@Nullable String, Integer>> wrapped(boolean flag, Function<@Nullable String, Integer> a, Function<@Nullable String, Integer> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return wrap(Nulls.<Function<@Nullable String, Integer>>box((flag ? a : b)));
    }
    public static void main(String[] args) {
        final var values = new ArrayList<@Nullable String>();
        values.add(null);
        values.add("two");
        final Function<List<@Nullable String>, Integer> size = xs -> xs.size();
        final Function<List<@Nullable String>, Integer> first = xs -> Nulls.or(Nulls.map(xs.getFirst(), $n1 -> $n1.length()), () -> 0);
        System.out.println(Nulls.sure(selected(true, size, first).apply(values)));
        System.out.println(Nulls.sure(selected(false, size, first).apply(values)));
        final Consumer<List<@Nullable String>> append = xs -> xs.add(null);
        consume(true, append, append).accept(values);
        System.out.println(values.size());
        final Predicate<List<@Nullable String>> nonempty = xs -> !xs.isEmpty();
        System.out.println(test(false, nonempty, nonempty).test(values));
        final Function<@Nullable String, Integer> length = text -> Nulls.or(Nulls.map(text, $n2 -> $n2.length()), () -> -1);
        System.out.println(Nulls.sure(scalar(true, length, length).apply(null)));
        final BiFunction<Integer, List<@Nullable String>, Integer> plus = (base, xs) -> base + xs.size();
        System.out.println(Nulls.sure(combine(false, plus, plus).apply(4, values)));
        System.out.println(Nulls.sure(java.util.Objects.requireNonNull(wrapped(false, length, length).getFirst()).apply("four")));
    }
}
