package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public interface Claims {
        String claim(String name, @Nullable String... items);
        String claim(String name, @Nullable Integer... items);
        String claim(String name, @Nullable Long... items);
    }
    public static final class Plain implements Claims {
        @Override public String claim(String name, @Nullable String... items) {
            Nulls.param(name, "name");
            java.util.List<@Nullable String> items$ = Nulls.varargs(Nulls.param(items, "items"));
            return name + " strings " + items$.size();
        }
        @Override public String claim(String name, @Nullable Integer... items) {
            Nulls.param(name, "name");
            java.util.List<@Nullable Integer> items$ = Nulls.varargs(Nulls.param(items, "items"));
            return name + " ints " + items$.size();
        }
        @Override public String claim(String name, @Nullable Long... items) {
            Nulls.param(name, "name");
            java.util.List<@Nullable Long> items$ = Nulls.varargs(Nulls.param(items, "items"));
            return name + " longs " + items$.size();
        }
    }
    public static void main(String[] args) {
        final Claims claims = new Plain();
        System.out.println(claims.claim("a", "x", "y"));
        System.out.println(claims.claim("b", 1, 2, 3));
        System.out.println(claims.claim("c", 1L));
    }
}
