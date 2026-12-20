package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public interface Sentence extends Joiner {
        default String words(String first, List<String> rest) {
            Nulls.param(first, "first");
            Nulls.param(rest, "rest");
            return prefixed(first, Nulls.<java.lang.String>spread(rest));
        }
        default String twice(List<String> parts) {
            Nulls.param(parts, "parts");
            return this.join(Nulls.<java.lang.String>spread(parts)) + "|" + join(Nulls.<java.lang.String>spread(parts));
        }
    }
    public static final class Dashes implements Sentence {
        public String join(String... parts) {
            List<String> parts$ = Nulls.varargs(parts, "parts");
            return String.join("-", parts$);
        }
        public String prefixed(String prefix, String... parts) {
            Nulls.param(prefix, "prefix");
            List<String> parts$ = Nulls.varargs(parts, "parts");
            return prefix + ":" + join(Nulls.<java.lang.String>spread(parts$));
        }
        public String all(List<String> parts) {
            Nulls.param(parts, "parts");
            return join(Nulls.<java.lang.String>spread(parts));
        }
        public String viaThis(String prefix, List<String> parts) {
            Nulls.param(prefix, "prefix");
            Nulls.param(parts, "parts");
            return this.prefixed(prefix, Nulls.<java.lang.String>spread(parts));
        }
    }
    public static void main(String[] args) {
        final var dashes = new Dashes();
        System.out.println(dashes.words("a", List.of("b", "c")));
        System.out.println(dashes.twice(List.of("x", "y")));
        System.out.println(dashes.all(List.of("p", "q", "r")));
        System.out.println(dashes.viaThis("k", List.of()));
    }
}
