package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Collections;

@NullMarked public final class Orders {
    private Orders() {}
    public static String suffix(boolean flag, boolean hide, List<@Nullable String> left, List<@Nullable String> right) {
        Nulls.param(left, "left");
        Nulls.param(right, "right");
        final var names = (flag ? left : right);
        final List<@Nullable String> picks = (hide ? List.of() : names);
        return Nulls.<String>or(picks.getFirst(), () -> "empty");
    }
    public static int update(boolean flag, List<String> left, List<String> right) {
        Nulls.param(left, "left");
        Nulls.param(right, "right");
        final var names = (flag ? left : right);
        List<? extends @Nullable Object> chosen = (flag ? names : List.of());
        if (chosen.isEmpty()) {
            chosen = List.of(5);
        }
        return chosen.size();
    }
    public static int explicit(boolean flag, List<String> left, List<String> right) {
        Nulls.param(left, "left");
        Nulls.param(right, "right");
        final var names = (flag ? left : right);
        final var chosen = (flag ? names : List.<Integer>of());
        return chosen.size();
    }
    public static Set<String> sets(boolean flag, Set<String> left, Set<String> right) {
        Nulls.param(left, "left");
        Nulls.param(right, "right");
        final var names = (flag ? left : right);
        final Set<String> chosen = (flag ? names : Collections.emptySet());
        return chosen;
    }
    public static Map<String, Integer> maps(boolean flag, Map<String, Integer> left, Map<String, Integer> right) {
        Nulls.param(left, "left");
        Nulls.param(right, "right");
        final var names = (flag ? left : right);
        final Map<String, Integer> chosen = (flag ? Collections.emptyMap() : names);
        return chosen;
    }
    public static void check() {
        System.out.println(suffix(true, false, java.util.Arrays.asList(null, "a"), List.of("b")));
        System.out.println(update(true, List.of("a"), List.of("b")));
        System.out.println(explicit(false, List.of("a"), List.of("b")));
        System.out.println(sets(false, Set.of("a"), Set.of("b")));
        System.out.println(maps(true, Map.of("a", 1), Map.of("b", 2)));
    }
}
