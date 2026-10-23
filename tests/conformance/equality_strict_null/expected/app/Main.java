package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.nio.file.Path;
import java.util.Optional;

@NullMarked public final class Main {
    private Main() {}
    public static boolean names(Path p, Path q) {
        Nulls.param(p, "p");
        Nulls.param(q, "q");
        return java.util.Objects.equals(p.getFileName(), q.getFileName());
    }
    public static boolean environment(String s) {
        Nulls.param(s, "s");
        return java.util.Objects.equals(System.getenv("AXL_UNSET_VARIABLE"), s);
    }
    public static boolean trimmed(String s) {
        Nulls.param(s, "s");
        return s.trim().equals(s);
    }
    public static boolean optional(Optional<String> o, String s) {
        Nulls.param(o, "o");
        Nulls.param(s, "s");
        return java.util.Objects.equals(o.get(), s) && s.equals(o.get()) && java.util.Objects.equals(o.orElse(null), s);
    }
    public static void main(String[] args) {
        System.out.println(names(Path.of("a/b"), Path.of("c/b")));
        System.out.println(environment("x"));
        System.out.println(trimmed(" x"));
        System.out.println(optional(Optional.of("x"), "x"));
    }
}
