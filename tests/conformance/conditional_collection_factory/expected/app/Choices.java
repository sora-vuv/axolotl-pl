package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Choices {
    private Choices() {}
    public static final class Prices {
        public final List<Integer> a;
        public Prices(List<Integer> a) {
            Nulls.param(a, "a");
            this.a = a;
        }
        public int size(boolean flag, List<String> b, int id) {
            Nulls.param(b, "b");
            final var count = switch (id) {
                case 1 -> {
                    final List<String> a = List.of("x");
                    yield a.size();
                }
                default -> 0;
            };
            final var items = (flag ? a : b);
            final var chosen = (flag ? items : List.of());
            return count + chosen.size();
        }
    }
    public static void check() {
        System.out.println(new Prices(List.of(2, 3)).size(true, List.of("a"), 1));
    }
}
