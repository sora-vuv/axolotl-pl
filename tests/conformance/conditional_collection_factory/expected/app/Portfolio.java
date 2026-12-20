package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Collections;
import java.util.stream.Stream;

@NullMarked public final class Portfolio {
    private Portfolio() {}
    public static Set<String> keys(boolean show, boolean split, Set<String> a, Set<String> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var selected = (split ? a : b);
        final Set<String> chosen = (show ? selected : Set.of());
        return chosen;
    }
    public static Map<String, Integer> costs(boolean show, boolean split, Map<String, Integer> a, Map<String, Integer> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var selected = (split ? a : b);
        final Map<String, Integer> chosen = (show ? selected : Map.of());
        return chosen;
    }
    public static Stream<String> rows(boolean show, boolean split, Stream<String> a, Stream<String> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var selected = (split ? a : b);
        final Stream<String> chosen = (show ? selected : Stream.of());
        return chosen;
    }
    public static Stream<String> delayed(boolean show, boolean split, Stream<String> a, Stream<String> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var selected = (split ? a : b);
        final Stream<String> chosen = (show ? selected : Stream.empty());
        return chosen;
    }
    public static List<String> names(boolean show, boolean split, List<String> a, List<String> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var selected = (split ? a : b);
        final List<String> chosen = (show ? selected : Collections.emptyList());
        return chosen;
    }
    public static void check() {
        System.out.println(keys(true, true, Set.of("EU"), Set.of("UK")));
        System.out.println(costs(true, false, Map.of("EU", 20), Map.of("UK", 10)));
        System.out.println(rows(false, true, Stream.of("EU"), Stream.of("UK")).toList());
        System.out.println(delayed(false, true, Stream.of("EU"), Stream.of("UK")).toList());
        System.out.println(names(true, true, List.of("EU"), List.of("UK")));
    }
}
