package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

@NullMarked public final class Main {
    private Main() {}
    public static Supplier<List<@Nullable String>> copy(List<String> values) {
        Nulls.param(values, "values");
        return () -> new ArrayList<>(values);
    }
    public static Supplier<List<@Nullable String>> fresh() {
        return () -> new ArrayList<>();
    }
    public static Supplier<@Nullable List<@Nullable String>> same(List<@Nullable String> values) {
        Nulls.param(values, "values");
        return () -> values;
    }
    public static <T extends @Nullable Object> T identity(T value) {
        return value;
    }
    public static Supplier<List<@Nullable String>> inferred() {
        return () -> identity(Collections.singletonList("value"));
    }
    public static Supplier<@Nullable List<@Nullable String>> empty() {
        return () -> null;
    }
    public static int take(Supplier<List<@Nullable String>> callback) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.get()).size();
    }
    public static Supplier<List<@Nullable String>> choice(boolean first) {
        return () ->
                (first ? Collections.singletonList("one") : Collections.singletonList(null));
    }
    public static void main(String[] args) {
        final var original = new ArrayList<String>();
        original.add("kept");
        final var copied = java.util.Objects.requireNonNull(copy(original).get());
        copied.add(null);
        System.out.println(original.size());
        System.out.println(copied.size());
        final var $t1 = Nulls.map(copied.getLast(), $n1 -> $n1.length());
        System.out.println(Nulls.or($t1, 0));
        final var created = java.util.Objects.requireNonNull(fresh().get());
        created.add(null);
        created.add("next");
        System.out.println(created.size());
        final var nullable = new ArrayList<@Nullable String>();
        nullable.add(null);
        final var alias = same(nullable).get();
        if (alias == null) {
            throw new IllegalStateException("missing nullable list");
        }
        alias.add("okay");
        final var $t2 = Nulls.map(nullable.getLast(), $n2 -> $n2.length());
        System.out.println(Nulls.or($t2, 0));
        final var $t3 = Nulls.map(java.util.Objects.requireNonNull(inferred().get()).getFirst(), $n3 -> $n3.length());
        System.out.println(Nulls.or($t3, 0));
        System.out.println(empty().get() == null);
        System.out.println(take(() -> Collections.singletonList(null)));
        final var $t4 = Nulls.map(java.util.Objects.requireNonNull(choice(true).get()).getFirst(), $n4 -> $n4.length());
        System.out.println(Nulls.or($t4, 0));
        final var $t5 = Nulls.map(java.util.Objects.requireNonNull(choice(false).get()).getFirst(), $n5 -> $n5.length());
        System.out.println(Nulls.or($t5, 0));
    }
}
