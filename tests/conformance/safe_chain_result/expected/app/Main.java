package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Collections;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static String first(Result<@Nullable List<@Nullable String>, String> r) {
        Nulls.param(r, "r");
        switch (r) {
            case Ok(var r$1) -> {
                return Nulls.or(Nulls.map(r$1, $n1 -> Nulls.map($n1.get(0), $n2 -> $n2.trim())), () -> "empty");
            }
            case Err(var r$2) -> {
                return r$2;
            }
        }
    }
    public static void main(String[] args) {
        System.out.println(first(new Ok<>(null)));
        System.out.println(first(new Ok<>(Collections.singletonList(null))));
        System.out.println(first(new Ok<>(List.of(" A "))));
        System.out.println(first(new Err<>("failed")));
    }
}
