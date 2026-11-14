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
    public static <T extends @Nullable Object> T identity(T value) {
        return value;
    }
    public static <T extends @Nullable Object> T echo(Function<T, T> callback, T value) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.apply(value));
    }
    public static <T extends @Nullable Object, R extends @Nullable Object> R transform(Function<T, R> callback, T value) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.apply(value));
    }
    public static <T extends List<@Nullable String>> T bounded(Function<T, T> callback, T value) {
        Nulls.param(callback, "callback");
        Nulls.param(value, "value");
        return java.util.Objects.requireNonNull(callback.apply(value));
    }
    public static Supplier<List<@Nullable String>> fresh() {
        return () -> echo(Main::identity, new ArrayList<>());
    }
    public static Supplier<List<@Nullable String>> conditional(boolean first) {
        return () -> echo((first ? Main::identity : Main::identity), new ArrayList<>());
    }
    public static Supplier<List<List<@Nullable String>>> nested(List<@Nullable String> values) {
        Nulls.param(values, "values");
        return () -> transform(Collections::singletonList, values);
    }
    public static Supplier<List<@Nullable String>> copied(List<String> values) {
        Nulls.param(values, "values");
        return () -> transform(ArrayList::new, values);
    }
    public static Supplier<Map<Integer, @Nullable String>> freshMap() {
        return () -> echo(Main::identity, new HashMap<>());
    }
    public static Supplier<Map<Integer, @Nullable String>> reordered() {
        return () -> echo(Main::identity, new Flipped<>());
    }
    public static Supplier<List<@Nullable String>> scalar(@Nullable String input) {
        return () -> transform(value -> Collections.singletonList(value), input);
    }
    public static void main(String[] args) {
        final var created = java.util.Objects.requireNonNull(fresh().get());
        created.add(null);
        created.add("kept");
        System.out.println(created.size());
        final var $t1 = Nulls.map(created.getFirst(), $n1 -> $n1.length());
        System.out.println(Nulls.or($t1, 0));
        System.out.println(java.util.Objects.requireNonNull(conditional(true).get()).add(null));
        final var original = new ArrayList<String>();
        original.add("original");
        final var copy = java.util.Objects.requireNonNull(copied(original).get());
        copy.add(null);
        System.out.println(copy.size());
        System.out.println(original.size());
        java.util.Objects.requireNonNull(java.util.Objects.requireNonNull(nested(created).get()).getFirst()).add(null);
        System.out.println(bounded(Main::identity, created).size());
        final var map = java.util.Objects.requireNonNull(freshMap().get());
        map.put(1, null);
        final var $t2 = Nulls.map(map.get(1), $n2 -> $n2.length());
        System.out.println(Nulls.or($t2, 0));
        final var flipped = java.util.Objects.requireNonNull(reordered().get());
        flipped.put(2, "map");
        final var $t3 = Nulls.map(flipped.get(2), $n3 -> $n3.length());
        System.out.println(Nulls.or($t3, 0));
        final var $t4 = Nulls.map(java.util.Objects.requireNonNull(scalar(null).get()).getFirst(), $n4 -> $n4.length());
        System.out.println(Nulls.or($t4, -1));
    }
}
