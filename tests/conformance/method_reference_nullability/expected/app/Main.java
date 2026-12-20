package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.function.ToIntBiFunction;

@NullMarked public final class Main {
    private Main() {}
    public static final class Holder<T extends @Nullable Object> {
        public final List<T> values;
        public Holder(List<T> values) {
            Nulls.param(values, "values");
            this.values = values;
        }
        public List<T> read() {
            return values;
        }
    }
    public static <T extends @Nullable Object> List<T> from(Supplier<List<T>> callback) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.get());
    }
    public static <T extends @Nullable Object> T identity(T value) {
        return value;
    }
    public static <U extends @Nullable Object> Function<U, U> polymorphic() {
        return Main::identity;
    }
    public static <T extends @Nullable Object> int count(List<T> values) {
        Nulls.param(values, "values");
        return values.size();
    }
    public static int countArgs(@Nullable String... values) {
        List<@Nullable String> values$ = Nulls.varargs(values);
        return values$.size();
    }
    public static Supplier<List<@Nullable String>> fresh() {
        return ArrayList::new;
    }
    public static Supplier<List<List<@Nullable String>>> empty() {
        return Collections::emptyList;
    }
    public static Function<String, List<@Nullable String>> mapped() {
        return Collections::singletonList;
    }
    public static Supplier<List<@Nullable String>> viaFactory() {
        return () -> from(Collections::emptyList);
    }
    public static Supplier<List<@Nullable String>> read(Holder<@Nullable String> holder) {
        Nulls.param(holder, "holder");
        return holder::read;
    }
    public static Function<Holder<@Nullable String>, List<@Nullable String>> readUnbound() {
        return Holder::read;
    }
    public static ToIntFunction<List<@Nullable String>> countNullable() {
        return Main::count;
    }
    public static ToIntBiFunction<@Nullable String, @Nullable String> countNullableArgs() {
        return Main::countArgs;
    }
    public static void main(String[] args) {
        final var values = java.util.Objects.requireNonNull(fresh().get());
        values.add(null);
        values.add("kept");
        final var holder = new Holder<@Nullable String>(values);
        System.out.println(java.util.Objects.requireNonNull(read(holder).get()).size());
        System.out.println(java.util.Objects.requireNonNull(readUnbound().apply(holder)).size());
        System.out.println(countNullable().applyAsInt(values));
        System.out.println(countNullableArgs().applyAsInt(null, "text"));
        System.out.println(java.util.Objects.requireNonNull(empty().get()).size());
        final var $t1 = Nulls.map(java.util.Objects.requireNonNull(mapped().apply("text")).getFirst(), $n1 -> $n1.length());
        System.out.println(Nulls.or($t1, 0));
        System.out.println(java.util.Objects.requireNonNull(viaFactory().get()).size());
        final Function<@Nullable String, @Nullable String> echo = polymorphic();
        System.out.println(Nulls.<String>or(echo.apply(null), () -> "absent"));
    }
}
