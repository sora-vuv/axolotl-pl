package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Collections;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static String location(Result<@Nullable String, String> r) {
        Nulls.param(r, "r");
        switch (r) {
            case Ok(var r$1) -> {
                return Nulls.or(Nulls.map(r$1, $n1 -> $n1.trim()), () -> "missing");
            }
            case Err(var r$2) -> {
                return r$2;
            }
        }
    }
    public static String rejected(Result<String, @Nullable String> r) {
        Nulls.param(r, "r");
        if (r instanceof Err(var r$1)) {
            if (r$1 != null) {
                return r$1.trim();
            }
            return "unknown";
        }
        return Attempts.unwrap(r);
    }
    public static String first(Result<@Nullable List<@Nullable String>, String> r) {
        Nulls.param(r, "r");
        switch (r) {
            case Ok(var r$1) -> {
                final var values = r$1;
                return (values == null ? "empty" : Nulls.or(Nulls.map(values.get(0), $n1 -> $n1.trim()), () -> "empty"));
            }
            case Err(var r$2) -> {
                return r$2;
            }
        }
    }
    public static String nonNull(Result<String, String> r) {
        Nulls.param(r, "r");
        switch (r) {
            case Ok(var r$1) -> {
                return r$1.trim();
            }
            case Err(var r$2) -> {
                return r$2.trim();
            }
        }
    }
    public static void main(String[] args) {
        System.out.println(location(new Ok<>(null)));
        System.out.println(location(new Ok<>(" A ")));
        System.out.println(rejected(new Err<>(null)));
        System.out.println(rejected(new Err<>(" B ")));
        System.out.println(first(new Ok<>(null)));
        System.out.println(first(new Ok<>(Collections.singletonList(null))));
        System.out.println(first(new Ok<>(List.of(" C "))));
        System.out.println(nonNull(new Ok<>(" D ")));
        System.out.println(nonNull(new Err<>(" E ")));
    }
}
