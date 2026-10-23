package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public sealed interface Shape {}
    public record Known(int v) implements Shape {
        public Known withV(int v) {
            return new Known(v);
        }
    }
    public record Named(String name) implements Shape {
        public Named {
            Nulls.param(name, "name");
        }
        public Named withName(String name) {
            return new Named(name);
        }
    }
    public static Result<Integer, String> look(Map<String, Integer> m, Shape s) {
        Nulls.param(m, "m");
        Nulls.param(s, "s");
        switch (s) {
            case Known s$1 -> {
                return new Ok<>(s$1.v());
            }
            case Named s$2 -> {
                final var v = m.get(s$2.name());
                if (v == null) {
                    return new Err<>("unknown " + s$2.name());
                } else {
                    return new Ok<>(v);
                }
            }
        }
    }
}
