package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public static final @Nullable ArrayList<String> absent = null;
    public static final List<String> field = Nulls.<List<String>>or(absent, () -> List.of());
    private static List<String> returned(@Nullable ArrayList<String> values) {
        return Nulls.<List<String>>or(values, () -> List.of());
    }
    private static List<@Nullable String> nullable(@Nullable ArrayList<@Nullable String> values) {
        return Nulls.<List<@Nullable String>>or(values, () -> List.of());
    }
    private static @Nullable List<String> nullableResult(@Nullable ArrayList<String> values) {
        return Nulls.<List<String>>or(values, () -> List.of());
    }
    private static @Nullable ArrayList<String> fetch(List<Integer> ignored) {
        return null;
    }
    private static List<String> fallback(@Nullable ArrayList<String> values) {
        return Nulls.<List<String>>or(values, () -> Factories.emptyAfter(List.of(1).stream().map(Nulls.nonNull(it -> it + 1)).toList()));
    }
    public static void main(String[] args) {
        final var values = new ArrayList<String>();
        values.add("kept");
        final List<String> local = Nulls.<List<String>>or(values, () -> List.of());
        final List<String> empty = Nulls.<List<String>>or(absent, () -> List.of());
        final var map = new HashMap<Integer, ArrayList<String>>();
        map.put(1, values);
        final List<String> fromMap = Nulls.<List<String>>or(map.get(1), () -> List.of());
        final List<String> fromMissing = Nulls.<List<String>>or(map.get(2), () -> List.of());
        final Object wide = Nulls.<Object>or(absent, () -> List.of());
        System.out.println(field);
        System.out.println(returned(values));
        System.out.println(returned(null));
        System.out.println(local);
        System.out.println(empty);
        System.out.println(fromMap);
        System.out.println(fromMissing);
        final var nulls = new ArrayList<@Nullable String>();
        nulls.add(null);
        System.out.println(nullable(nulls));
        System.out.println(nullable(null));
        System.out.println(nullableResult(null));
        System.out.println(wide);
        final List<String> throughLeft = Nulls.<List<String>>or(fetch(List.of(1).stream().map(Nulls.nonNull(it -> it + 1)).toList()), () -> List.of());
        System.out.println(fallback(values));
        System.out.println(Factories.calls());
        System.out.println(fallback(null));
        System.out.println(Factories.calls());
        System.out.println(throughLeft);
    }
}
