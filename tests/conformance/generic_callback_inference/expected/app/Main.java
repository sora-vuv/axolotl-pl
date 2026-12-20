package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

@NullMarked public final class Main {
    private Main() {}
    public static final class Flipped<A extends @Nullable Object, B extends @Nullable Object> extends HashMap<B, A> {
    }
    public static final class Factory<T extends @Nullable Object> {
        public final T values;
        public Factory(T values) {
            this.values = values;
        }
        public <R extends @Nullable Object> List<R> make(Function<T, R> callback) {
            Nulls.param(callback, "callback");
            return Collections.singletonList(Nulls.sure(callback.apply(values)));
        }
    }
    public static <T extends @Nullable Object> List<T> from(Supplier<List<T>> callback) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.get());
    }
    public static <T extends @Nullable Object> List<T> fromString(Function<String, List<T>> callback) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.apply("input"));
    }
    public static <T extends @Nullable Object> List<T> fromNested(Supplier<Supplier<List<T>>> callback) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(java.util.Objects.requireNonNull(callback.get()).get());
    }
    public static <T extends @Nullable Object> List<T> echo(Function<List<T>, List<T>> callback, List<T> values) {
        Nulls.param(callback, "callback");
        Nulls.param(values, "values");
        return java.util.Objects.requireNonNull(callback.apply(values));
    }
    public static <T extends Map<Integer, @Nullable String>> List<T> empty() {
        return Collections.emptyList();
    }
    public static Supplier<List<@Nullable String>> mutable() {
        return () -> echo(values -> values, new ArrayList<>());
    }
    public static Supplier<List<@Nullable String>> direct() {
        return () -> from(() -> Collections.singletonList("text"));
    }
    public static Supplier<List<@Nullable String>> function() {
        return () -> fromString($unused25_61 -> Collections.singletonList("function"));
    }
    public static Supplier<List<@Nullable String>> nested() {
        return () -> fromNested(() -> () -> Collections.singletonList("nested"));
    }
    public static Supplier<List<List<@Nullable String>>> emptyNested() {
        return () -> Collections.emptyList();
    }
    public static Supplier<List<Flipped<@Nullable String, Integer>>> bounded() {
        return () -> empty();
    }
    public static Supplier<List<List<@Nullable String>>> withReceiver(List<String> values) {
        Nulls.param(values, "values");
        final var factory = new Factory<List<String>>(values);
        return () -> factory.make($unused32_31 -> new ArrayList<>());
    }
    public static int first(List<@Nullable String> values) {
        Nulls.param(values, "values");
        final var $t1 = Nulls.map(values.getFirst(), $n1 -> $n1.length());
        return Nulls.or($t1, 0);
    }
    public static void main(String[] args) {
        final var created = java.util.Objects.requireNonNull(mutable().get());
        created.add(null);
        created.add("okay");
        System.out.println(created.size());
        System.out.println(first(created));
        System.out.println(first(Nulls.sure(direct().get())));
        System.out.println(first(Nulls.sure(function().get())));
        System.out.println(first(Nulls.sure(nested().get())));
        System.out.println(java.util.Objects.requireNonNull(emptyNested().get()).size());
        System.out.println(java.util.Objects.requireNonNull(bounded().get()).size());
        final var original = new ArrayList<String>();
        original.add("kept");
        final var outer = java.util.Objects.requireNonNull(withReceiver(original).get());
        final var inner = java.util.Objects.requireNonNull(outer.getFirst());
        inner.add(null);
        System.out.println(original.size());
        System.out.println(inner.size());
        System.out.println(first(inner));
    }
}
