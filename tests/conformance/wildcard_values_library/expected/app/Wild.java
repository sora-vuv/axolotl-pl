package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@NullMarked public final class Wild {
    private Wild() {}
    public static int size(Map<String, ? extends @Nullable Object> map) {
        Nulls.param(map, "map");
        return map.size();
    }
    public static String describe(Map<String, ? extends @Nullable Object> map) {
        Nulls.param(map, "map");
        final var parts = new ArrayList<String>();
        for (final var entry : map.entrySet()) {
            final var value = entry.getValue();
            parts.add(entry.getKey() + "=" + ((value == null ? "none" : value.toString())));
        }
        return String.join(",", parts);
    }
    public static int count(List<? extends @Nullable Object> items) {
        Nulls.param(items, "items");
        return items.size();
    }
    public static String kinds(Class<? extends @Nullable Object> type) {
        Nulls.param(type, "type");
        return type.getSimpleName();
    }
    public static String closedValue(Closed<?> c) {
        Nulls.param(c, "c");
        return c.value().toString();
    }
}
