package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import lib.Convert;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        System.out.println(Convert.convert("ab", (String s) -> Nulls.param(s, "s").length()));
        System.out.println(Convert.convert("abc", (String s) -> {
            Nulls.param(s, "s");
            final var n = s.length();
            return n * 2;
        }));
        System.out.println(Convert.convert("abcd", (@Nullable String s) -> Nulls.or(Nulls.map(s, $n1 -> $n1.length()), () -> -1)));
        System.out.println(Convert.failure((String s) -> Nulls.param(s, "s").length()));
        System.out.println(Convert.failure((String s) -> {
            Nulls.param(s, "s");
            System.out.println("not reached");
            return s.isEmpty();
        }));
        System.out.println(Convert.failure((@Nullable String s) -> Nulls.or(Nulls.map(s, $n2 -> $n2.length()), () -> -1)));
    }
}
