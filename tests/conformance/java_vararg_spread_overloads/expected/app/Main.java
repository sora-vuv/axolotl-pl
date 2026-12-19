package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Collections;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static void check(List<String> names) {
        Nulls.param(names, "names");
        System.out.println(Over.objectFirst(Nulls.<String>spread(names)));
        System.out.println(Over.stringFirst(Nulls.<String>spread(names)));
    }
    public static void checkNullable(@Nullable Integer x) {
        final var values = Collections.singletonList(x);
        System.out.println(Over.boxedFirst(Nulls.<Integer>spread(Collections.singletonList(x))));
        System.out.println(Over.boxedFirst(Nulls.<Integer>spread(values)));
        System.out.println(Over.numbers("direct", Nulls.<Integer>spread(Collections.singletonList(x))));
        System.out.println(Over.numbers("local", Nulls.<Integer>spread(values)));
    }
    public static List<Integer> values() {
        return List.of(7);
    }
    public static final class Scope {
        public List<@Nullable Integer> values() {
            return Collections.singletonList(null);
        }
        public void check() {
            final var local = values();
            System.out.println(Over.boxedFirst(Nulls.<Integer>spread(values())));
            System.out.println(Over.boxedFirst(Nulls.<Integer>spread(local)));
        }
    }
    public interface Inventory {
        default List<@Nullable Integer> values(String... labels) {
            List<String> labels$ = Nulls.varargs(labels, "labels");
            return Collections.singletonList((labels$.isEmpty() ? null : labels$.size()));
        }
    }
    public static final class Stock implements Inventory {
        public String first() {
            return Over.boxedFirst(Nulls.<Integer>spread(values()));
        }
    }
    public static final class Derived extends Source {
        public List<Integer> quantities(long n) {
            return List.of((n == 0L ? 0 : 7));
        }
        public void check() {
            final var local = values();
            System.out.println(Over.boxedFirst(Nulls.<Integer>spread(values())));
            System.out.println(Over.boxedFirst(Nulls.<Integer>spread(local)));
            final var mixed = quantities(1);
            System.out.println(Over.boxedFirst(Nulls.<Integer>spread(quantities(1))));
            System.out.println(Over.boxedFirst(Nulls.<Integer>spread(mixed)));
        }
    }
    public static void main(String[] args) {
        check(List.of("a", "b"));
        check(List.of());
        final var inferred = List.of("c");
        System.out.println(Over.objectFirst(Nulls.<String>spread(inferred)));
        final Over receiver = new Over();
        System.out.println(Over.staticFirst(Nulls.<Object>spread(inferred)));
        System.out.println(receiver.staticFirst(Nulls.<String>spread(inferred)));
        System.out.println(receiver.instanceFirst(Nulls.<String>spread(inferred)));
        System.out.println(Over.instanceFirst(Nulls.<Object>spread(inferred)));
        final List<Object> objects = List.of("s");
        System.out.println(Over.stringFirst(Nulls.<Object>spread(objects)));
        System.out.println(Over.stringFirst(Nulls.<Object>spread(List.of(1))));
        System.out.println(Over.store(Nulls.<CharSequence>spread(inferred)));
        System.out.println(Over.prefixed("id", Nulls.<Object>spread(inferred)));
        System.out.println(Over.erasedPrefix(inferred, Nulls.<Object>spread(inferred)));
        final List<List<String>> nested = List.of(inferred);
        System.out.println(Over.erasedElement(Nulls.<Object>spread(nested)));
        System.out.println(Over.numbers("int", Nulls.intArray(List.of(1, 2))));
        final List<Long> longs = List.of();
        System.out.println(Over.numbers("long", Nulls.longArray(longs)));
        final List<@Nullable Integer> boxed = Collections.singletonList(null);
        System.out.println(Over.numbers("boxed", Nulls.<Integer>spread(boxed)));
        checkNullable(null);
        new Scope().check();
        new Derived().check();
        System.out.println(new Stock().first());
        System.out.println(Over.boxedFirst(Nulls.intArray(values())));
    }
}
