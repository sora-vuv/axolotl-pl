package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static String joined(String... parts) {
        List<String> parts$ = Nulls.varargs(parts, "parts");
        return joiner().append(Nulls.<java.lang.String>spread(parts$));
    }
    public static Joiner joiner() {
        return new Joiner("-");
    }
    public static final class Joiner {
        public final String separator;
        public Joiner(String separator) {
            Nulls.param(separator, "separator");
            this.separator = separator;
        }
        public String append(String... parts) {
            List<String> parts$ = Nulls.varargs(parts, "parts");
            return String.join(separator, parts$);
        }
        public Joiner spaced() {
            return new Joiner(" ");
        }
    }
    public static void main(String[] args) {
        final var parts = List.of("a", "b");
        System.out.println(joined(Nulls.<java.lang.String>spread(parts)));
        System.out.println(new Joiner("+").spaced().append(Nulls.<java.lang.String>spread(parts)));
        System.out.println(new StringBuilder("%s").append("+%s").toString().formatted(Nulls.<java.lang.Object>spread(parts)));
    }
}
