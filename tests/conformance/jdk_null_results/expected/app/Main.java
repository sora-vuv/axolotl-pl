package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.BufferedReader;
import java.io.StringReader;
import java.nio.file.Path;

@NullMarked public final class Main {
    private Main() {}
    public static String setting(String name) {
        Nulls.param(name, "name");
        return Nulls.<String>or(System.getenv(name), () -> "unset");
    }
    public static int lines(String text) {
        Nulls.param(text, "text");
        final var r = new BufferedReader(new StringReader(text));
        var count = 0;
        while (true) {
            final var line = Attempts.orThrow(() -> r.readLine(), e -> new IllegalStateException(e));
            if (line == null) {
                break;
            }
            count += line.length();
        }
        return count;
    }
    public static Result<Integer, String> parse(String s) {
        Nulls.param(s, "s");
        return Attempts.attempt(() -> Integer.parseInt(s), e -> Nulls.or(e.getMessage(), () -> e.toString()));
    }
    public static void main(String[] args) {
        System.out.println(setting("AXL_SURELY_NOT_SET"));
        System.out.println(lines("ab\ncde"));
        System.out.println(parse("x"));
        System.out.println(Nulls.present(Nulls.or(Nulls.map(Path.of("/").getFileName(), $n1 -> $n1.toString()), () -> "root")).value());
        System.out.println(Nulls.or(new RuntimeException().getMessage(), () -> "no message"));
    }
}
