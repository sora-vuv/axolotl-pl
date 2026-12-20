package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

@NullMarked public final class Main {
    private Main() {}
    public static Supplier<@Nullable List<@Nullable String>> source() {
        return () -> new ArrayList<@Nullable String>();
    }
    public static Supplier<@Nullable List<@Nullable String>> absent() {
        return () -> null;
    }
    public static Supplier<@Nullable List<@Nullable List<@Nullable String>>> nested() {
        return () -> new ArrayList<@Nullable List<@Nullable String>>();
    }
    public static void main(String[] args) {
        final var values = java.util.Objects.requireNonNull(source().get());
        values.add(null);
        values.add("kept");
        System.out.println(values.size());
        final var $t1 = Nulls.map(values.getFirst(), $n1 -> $n1.length());
        System.out.println(Nulls.or($t1, 0));
        final var $t2 = Nulls.map(values.getLast(), $n2 -> $n2.length());
        System.out.println(Nulls.or($t2, 0));
        System.out.println(java.util.Objects.requireNonNull(source().get()).add(null));
        final var outer = java.util.Objects.requireNonNull(nested().get());
        outer.add(values);
        outer.add(null);
        final var $t3 = Nulls.map(java.util.Objects.requireNonNull(outer.getFirst()).getLast(), $n3 -> $n3.length());
        System.out.println(Nulls.or($t3, 0));
        final var $t4 = Nulls.map(outer.getLast(), $n4 -> $n4.size());
        System.out.println(Nulls.or($t4, -1));
        final var failed = Attempts.attempt(() -> java.util.Objects.requireNonNull(absent().get()), $ex1 -> "missing");
        System.out.println(failed instanceof Err(var failed$1));
    }
}
