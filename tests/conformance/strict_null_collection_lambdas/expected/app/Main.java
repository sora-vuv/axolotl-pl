package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var counts = new TreeMap<String, Integer>();
        counts.put("a", 1);
        counts.computeIfAbsent("bb", key -> key.length());
        counts.merge("a", 2, (old, given) -> old + given);
        counts.computeIfPresent("bb", (key, value) -> value * 10);
        final var copy = new TreeMap<String, Integer>();
        counts.forEach((key, value) -> copy.put(key, value + 1));
        copy.replaceAll((key, value) -> value + key.length());
        final var names = new ArrayList<String>(List.of("x", "", "yz"));
        names.removeIf(name -> name.isEmpty());
        names.replaceAll(name -> name.toUpperCase());
        names.forEach(name -> System.out.println(name + " " + name.length()));
        System.out.println(counts.toString() + " " + copy);
    }
}
