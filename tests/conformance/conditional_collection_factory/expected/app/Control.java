package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Collections;

@NullMarked public final class Control {
    private Control() {}
    public static int mixed(boolean show, boolean ready, List<String> a, List<Integer> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var items = (ready ? a : b);
        final var chosen = (show ? List.of() : items);
        return chosen.size();
    }
    public static int different(boolean show, boolean ready, List<String> a, List<String> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var items = (ready ? a : b);
        final var chosen = (show ? items : Collections.singletonList(1));
        return chosen.size();
    }
    public static <T extends @Nullable Object> List<T> wrap(List<T> items) {
        Nulls.param(items, "items");
        return items;
    }
    public static int generic(boolean show, boolean ready, List<String> a, List<String> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var items = (ready ? wrap(a) : wrap(b));
        final var chosen = (show ? items : List.of());
        return chosen.size();
    }
    public static final class OtherFactory {
        public List<Integer> of() {
            return List.of(1);
        }
    }
    public static int shadowed(boolean show, boolean ready, List<String> a, List<String> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var List = new OtherFactory();
        final var items = (ready ? a : b);
        final var chosen = (show ? items : List.of());
        return chosen.size();
    }
    public static int nullable(boolean show, boolean ready, List<@Nullable String> a, List<String> b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        final var items = (ready ? a : b);
        final var chosen = (show ? items : List.of());
        return chosen.size();
    }
    public static void controls() {
        final var a = List.of("a");
        final var b = List.of("b");
        System.out.println(mixed(false, false, a, List.of(1)));
        System.out.println(different(false, true, a, b));
        System.out.println(generic(true, false, a, b));
        System.out.println(shadowed(false, false, a, b));
        System.out.println(nullable(true, false, List.of(), b));
    }
}
