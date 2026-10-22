package app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

// Builds the records with nulls inside, as a deserializer may.
public final class Requests {
    private Requests() {}

    public static List<String> attempts() {
        List<String> withNull = Arrays.asList("a", null);
        Map<String, Integer> nullScore = new HashMap<>();
        nullScore.put("x", null);
        Set<Long> nullId = new HashSet<>();
        nullId.add(null);
        List<String> lines = new ArrayList<>();
        lines.add(attempt(() -> new Main.Request("t", List.of("a"), Map.of("x", 1), withNull, Set.of(1L))));
        lines.add(attempt(() -> new Main.Request("t", withNull, Map.of(), List.of(), Set.of())));
        lines.add(attempt(() -> new Main.Request("t", List.of(), nullScore, List.of(), Set.of())));
        lines.add(attempt(() -> new Main.Request("t", List.of(), Map.of(), List.of(), nullId)));
        lines.add(attempt(() -> new Main.Request("t", null, Map.of(), List.of(), Set.of())));
        lines.add(attempt(() -> new Main.Box<>(withNull)));
        lines.add(attempt(() -> new Main.Strict<>(withNull)));
        Map<String, String> nullLabel = new HashMap<>();
        nullLabel.put("k", null);
        lines.add(attempt(() -> new Main.Optional(null, null, null)));
        lines.add(attempt(() -> new Main.Optional(List.of("a"), Map.of("k", "v"), withNull)));
        lines.add(attempt(() -> new Main.Optional(withNull, null, null)));
        lines.add(attempt(() -> new Main.Optional(null, nullLabel, null)));
        return lines;
    }

    private static String attempt(Supplier<Object> create) {
        try {
            return "created " + create.get();
        } catch (NullPointerException e) {
            return e.getMessage();
        }
    }
}
