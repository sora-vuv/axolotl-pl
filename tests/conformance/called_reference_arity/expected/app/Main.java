package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Rows.first;
import java.io.StringReader;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    private static String read(StringReader input, int row) throws java.io.IOException {
        return Character.toString(input.read());
    }
    private static String map(StringReader input, int row) throws java.io.IOException {
        return Character.toString(input.read());
    }
    public static final class Local {
        private String read(StringReader input, int... rows) throws java.io.IOException {
            List<Integer> rows$ = Nulls.varargs(rows);
            return Character.toString(input.read());
        }
        public String apply() {
            return first("beta", this::read);
        }
    }
    @SuppressWarnings("EffectivelyPrivate") private record Title(String name) {
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Title withName(String name) {
            return new Title(name);
        }
    }
    public static void main(String[] args) {
        System.out.println(first("alpha", Main::read));
        System.out.println(new Local().apply());
        System.out.println(first("gamma", Main::map));
        System.out.println(first("delta", Callbacks::read));
        System.out.println(first("echo", Callbacks::annotated));
        System.out.println(Nulls.first(List.of("x").stream().map(Nulls.asGiven(it -> it.repeat(2))).iterator()));
        System.out.println(new Title("old").withName("new").name());
    }
}
