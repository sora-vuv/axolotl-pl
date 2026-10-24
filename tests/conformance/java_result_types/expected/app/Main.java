package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

@NullMarked public final class Main {
    private Main() {}
    public static final Map<String, Integer> defaults = Map.of("a", 1000, "b", 1000, "c", 5);
    public static void main(String[] args) {
        final var scores = new TreeMap<String, Integer>();
        scores.put("ann", 1000);
        scores.put("bob", 1000);
        scores.put("cid", 5);
        var pairs = 0;
        for (final var e : scores.entrySet()) {
            for (final var f : scores.entrySet()) {
                if (!java.util.Objects.equals(e.getKey(), f.getKey()) && java.util.Objects.equals(e.getValue(), f.getValue())) {
                    pairs += 1;
                }
            }
        }
        System.out.println(pairs);
        final var ranked = new ArrayList<Map.Entry<String, Integer>>(scores.entrySet());
        ranked.sort((a, b) -> (java.util.Objects.equals(a.getValue(), b.getValue()) ? b.getKey().compareTo(a.getKey()) : b.getValue() - a.getValue()));
        System.out.println(ranked.stream().map(Nulls.asGiven(it -> it.getKey())).map(Object::toString).collect(java.util.stream.Collectors.joining(",")));
        final var written = scores.entrySet().stream().sorted((Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) -> {
            Nulls.param(a, "a");
            Nulls.param(b, "b");
            return (!java.util.Objects.equals(a.getValue(), b.getValue()) ? a.getValue() - b.getValue() : a.getKey().compareTo(b.getKey()));
        }).toList();
        System.out.println(written.stream().map(Nulls.asGiven(it -> it.getKey())).map(Object::toString).collect(java.util.stream.Collectors.joining(",")));
        final var pipe = scores.entrySet().stream().sorted((a, b) -> (java.util.Objects.equals(a.getValue(), b.getValue()) ? a.getKey().compareTo(b.getKey()) : b.getValue() - a.getValue())).toList();
        System.out.println(pipe.stream().map(Nulls.asGiven(it -> it.getKey())).map(Object::toString).collect(java.util.stream.Collectors.joining(",")));
        final var limit = 1000;
        System.out.println(java.util.Objects.equals(Optional.of(1000).get(), Optional.of(limit + 0).get()));
        System.out.println(java.util.Objects.equals(Optional.of(1000).get(), Optional.of(limit + 1).get()));
        final var list = Collections.singletonList(1000);
        System.out.println(java.util.Objects.equals(list.iterator().next(), list.get(0)));
        final Map<String, Integer> part = Map.ofEntries(Nulls.arrayOf(Collections.singletonList(Map.entry("c", 3)), java.util.Map.Entry.class));
        System.out.println(part);
        System.out.println(java.util.Objects.equals(defaults.get("a"), defaults.get("b")));
        System.out.println(defaults.entrySet().stream().filter(it -> java.util.Objects.equals(it.getValue(), 1000)).map(Nulls.asGiven(it -> it.getKey())).sorted(java.util.Comparator.naturalOrder()).map(Object::toString).collect(java.util.stream.Collectors.joining(",")));
    }
}
