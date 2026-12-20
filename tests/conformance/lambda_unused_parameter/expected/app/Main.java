package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

@NullMarked public final class Main {
    private Main() {}
    public static int second(BiFunction<String, Integer, Integer> f) {
        Nulls.param(f, "f");
        return f.apply("a", 7);
    }
    public static void main(String[] args) {
        final var groups = new HashMap<String, List<Integer>>();
        groups.computeIfAbsent("a", $unused13_34 -> new ArrayList<Integer>()).add(1);
        groups.forEach(($unused14_21, v) -> System.out.println(v));
        System.out.println(second(($unused15_21, b) -> b));
        System.out.println(second(($unused16_21, $unused16_24) -> 3));
        final Function<String, Integer> constant = $unused17_44 -> 1;
        System.out.println(constant.apply("x"));
        final BiFunction<String, Integer, Integer> typed = (String $unused19_48, Integer n) -> Nulls.param(n, "n") + 1;
        System.out.println(typed.apply("x", 1));
        System.out.println(List.of(1, 2, 3).stream().map(Nulls.nonNull($unused21_38 -> "x")).toList());
        System.out.println(second((x, $unused22_24) -> x.length()));
    }
}
