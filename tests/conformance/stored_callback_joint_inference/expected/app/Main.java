package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.function.Function;

@NullMarked public final class Main {
    private Main() {}
    public static final class Flipped<A extends @Nullable Object, B extends @Nullable Object> extends HashMap<B, A> {
    }
    public static <T extends @Nullable Object, R extends @Nullable Object> R apply(Function<T, R> callback, T value) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.apply(value));
    }
    public static <T extends @Nullable Object> T echo(Function<T, T> callback, T value) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.apply(value));
    }
    public static @Nullable String selected(boolean flag, Function<String, String> callback, String value) {
        Nulls.param(callback, "callback");
        Nulls.param(value, "value");
        return echo(Nulls.<Function<String, String>>box((flag ? callback : callback)), value);
    }
    public static int projected(boolean flag, Function<Map<Integer, @Nullable String>, Integer> callback, Flipped<@Nullable String, Integer> values) {
        Nulls.param(callback, "callback");
        Nulls.param(values, "values");
        return apply(Nulls.<Function<Map<Integer, @Nullable String>, Integer>>box((flag ? callback : callback)), values);
    }
    public static void main(String[] args) {
        final Function<String, String> identity = text -> text;
        System.out.println(selected(true, identity, "kept"));
        final var values = new Flipped<@Nullable String, Integer>();
        values.put(1, null);
        final Function<Map<Integer, @Nullable String>, Integer> size = entries -> entries.size();
        System.out.println(projected(false, size, values));
        final var items = new ArrayList<@Nullable String>();
        items.add(null);
        final Function<List<@Nullable String>, List<@Nullable String>> same = entries -> entries;
        System.out.println(echo(same, items).getFirst());
        System.out.println(items.size());
    }
}
