package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public interface Tagged {
        String tag(List<String> names);
        default String tag(String... names) {
            List<String> names$ = Nulls.varargs(names, "names");
            return "vararg " + tag(List.of(Nulls.spread(names$)));
        }
    }
    public static final class Plain implements Tagged {
        @Override public String tag(List<String> names) {
            Nulls.param(names, "names");
            return "list " + names.size();
        }
    }
    public static final class Both implements Tagged {
        @Override public String tag(List<String> names) {
            Nulls.param(names, "names");
            return "both list " + names.size();
        }
        @Override public String tag(String... names) {
            List<String> names$ = Nulls.varargs(names, "names");
            return "both vararg " + names$.size();
        }
    }
    public static void main(String[] args) {
        System.out.println(new Plain().tag(List.of("a", "b")));
        System.out.println(new Plain().tag("a", "b", "c"));
        System.out.println(new Both().tag(List.of("a")));
        System.out.println(new Both().tag("a", "b"));
    }
}
