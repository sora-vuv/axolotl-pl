package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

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
            List<@Nullable String> items$ = Nulls.varargs(items);
            return name + " strings " + items$.size();
        }
        @Override public String claim(String name, @Nullable Integer... items) {
            Nulls.param(name, "name");
            List<@Nullable Integer> items$ = Nulls.varargs(items);
            return name + " ints " + items$.size();
        }
        @Override public String claim(String name, @Nullable Long... items) {
            Nulls.param(name, "name");
            List<@Nullable Long> items$ = Nulls.varargs(items);
            return name + " longs " + items$.size();
        }
    }
    public static String describe(int... items) {
        List<Integer> items$ = Nulls.varargs(items);
        return "ints " + items$;
    }
    public static String describe(@Nullable Integer... items) {
        List<@Nullable Integer> items$ = Nulls.varargs(items);
        return "boxed " + items$;
    }
    public static void check(@Nullable Integer x) {
        final var items = Collections.singletonList(x);
        System.out.println(describe(Nulls.<java.lang.Integer>spread(Collections.singletonList(x))));
        System.out.println(describe(Nulls.<java.lang.Integer>spread(items)));
    }
    public static String show(String... items) {
        List<String> items$ = Nulls.varargs(items, "items");
        return "strings " + items$;
    }
    public static String show(@Nullable Object... items) {
        List<@Nullable Object> items$ = Nulls.varargs(items);
        return "objects " + items$;
    }
    @SuppressWarnings("TypeNameShadowing") public static <UUID extends @Nullable Object> List<UUID> wrap(
            UUID value) {
        return List.of(value);
    }
    public static String kind(Object... items) {
        List<Object> items$ = Nulls.varargs(items, "items");
        return "objects " + items$;
    }
    public static String kind(UUID... items) {
        List<UUID> items$ = Nulls.varargs(items, "items");
        return "ids " + items$.size();
    }
    public static final List<UUID> wrapped = List.of();
    public static <T extends @Nullable Object> T identity(T value) {
        return value;
    }
    public static final UUID item = new UUID(0L, 1L);
    public static final List<UUID> ids = List.of(item);
    public static void checkNames(String item) {
        Nulls.param(item, "item");
        System.out.println(kind(Nulls.<java.lang.Object>spread(List.of(item))));
        System.out.println(kind(Nulls.<java.util.UUID>spread(ids)));
    }
    public static void main(String[] args) {
        final Claims claims = new Plain();
        System.out.println(claims.claim("a", "x", "y"));
        System.out.println(claims.claim("b", 1, 2, 3));
        System.out.println(claims.claim("c", 1L));
        final List<@Nullable Integer> flags = List.of(1, 2, 3);
        System.out.println(claims.claim("d", Nulls.<java.lang.Integer>spread(flags)));
        System.out.println(claims.claim("e", Nulls.<java.lang.Long>spread(List.of(1L))));
        final List<@Nullable Long> empty = List.of();
        System.out.println(claims.claim("f", Nulls.<java.lang.Long>spread(empty)));
        System.out.println(describe(Nulls.intArray(List.of(1, 2))));
        check(null);
        final List<@Nullable String> names = Collections.singletonList(null);
        System.out.println(show(Nulls.<java.lang.Object>spread(names)));
        final var counter = new Counter();
        System.out.println(counter.count(Nulls.<java.lang.Object>spread(List.of(1, 2))));
        System.out.println(counter.local());
        final var wrapped = wrap("a");
        System.out.println(kind(Nulls.<java.lang.Object>spread(wrap("b"))));
        System.out.println(kind(Nulls.<java.lang.Object>spread(wrapped)));
        final var item = identity("abc");
        final var items = List.of(item);
        System.out.println(kind(Nulls.<java.lang.Object>spread(List.of(item))));
        System.out.println(kind(Nulls.<java.lang.Object>spread(items)));
        checkNames("local");
    }
}
