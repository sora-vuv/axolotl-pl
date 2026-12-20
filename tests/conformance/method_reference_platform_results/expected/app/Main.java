package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import foreign.Foreign;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

@NullMarked public final class Main {
    private Main() {}
    public static Supplier<@Nullable String> text() {
        return Foreign::text;
    }
    public static Supplier<@Nullable List<@Nullable String>> items() {
        return Foreign::items;
    }
    public static Supplier<@Nullable String> bound(Foreign receiver) {
        Nulls.param(receiver, "receiver");
        return receiver::read;
    }
    public static Function<Foreign, @Nullable String> unbound() {
        return Foreign::read;
    }
    public static IntSupplier count() {
        return Foreign::count;
    }
    public static Supplier<String> safe() {
        return () -> Nulls.or(Foreign.text(), () -> "checked");
    }
    public static <T extends @Nullable Object> List<T> from(Supplier<@Nullable List<T>> callback) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.get());
    }
    public static Supplier<List<@Nullable String>> viaFactory() {
        return () -> from(Foreign::items);
    }
    public static void main(String[] args) {
        System.out.println(Nulls.<String>or(text().get(), () -> "absent"));
        final var values = items().get();
        if (values == null) {
            throw new IllegalStateException("missing container");
        }
        final var $t1 = Nulls.map(values.getFirst(), $n1 -> $n1.length());
        System.out.println(Nulls.or($t1, 0));
        final var $t2 = Nulls.map(values.getLast(), $n2 -> $n2.length());
        System.out.println(Nulls.or($t2, 0));
        final var receiver = new Foreign();
        System.out.println(Nulls.<String>or(bound(receiver).get(), () -> "bound"));
        System.out.println(Nulls.<String>or(unbound().apply(receiver), () -> "unbound"));
        System.out.println(count().getAsInt());
        System.out.println(safe().get());
        System.out.println(java.util.Objects.requireNonNull(viaFactory().get()).size());
    }
}
