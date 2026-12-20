package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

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
    public static final class Flipped<A extends @Nullable Object, B extends @Nullable Object> extends HashMap<B, A> {
    }
    public static <T extends @Nullable Object, R extends @Nullable Object> R transform(Function<T, R> callback, T value) {
        Nulls.param(callback, "callback");
        return java.util.Objects.requireNonNull(callback.apply(value));
    }
    public static Supplier<List<@Nullable String>> read(Holder<@Nullable String> holder) {
        Nulls.param(holder, "holder");
        return () -> transform((true ? (item -> item.read()) : Holder::read), holder);
    }
    public static Supplier<List<List<@Nullable String>>> nested(Holder<List<@Nullable String>> holder) {
        Nulls.param(holder, "holder");
        return () -> transform((true ? (item -> item.read()) : Holder::read), holder);
    }
    public static Supplier<List<String>> nonnull(Holder<String> holder) {
        Nulls.param(holder, "holder");
        return () -> transform((true ? (item -> item.read()) : Holder::read), holder);
    }
    public static Supplier<Collection<@Nullable String>> mapped(Flipped<@Nullable String, Integer> values) {
        Nulls.param(values, "values");
        return () -> transform((false ? Map::values : (item -> item.values())), values);
    }
    public static <T extends @Nullable Object> T supply(Supplier<T> callback) {
        Nulls.param(callback, "callback");
        return callback.get();
    }
    public static Supplier<List<@Nullable String>> empty(boolean flag) {
        return () -> supply((flag ? (() -> Collections.emptyList()) : Collections::emptyList));
    }
    public static Supplier<List<@Nullable String>> bound(boolean flag, Holder<@Nullable String> holder) {
        Nulls.param(holder, "holder");
        return () -> supply((flag ? (() -> holder.read()) : holder::read));
    }
    public static Supplier<List<@Nullable String>> stored(boolean flag, Holder<@Nullable String> holder, Function<Holder<@Nullable String>, List<@Nullable String>> callback) {
        Nulls.param(holder, "holder");
        Nulls.param(callback, "callback");
        return () -> transform(Nulls.<Function<Holder<@Nullable String>, List<@Nullable String>>>box((flag ? callback : (item -> item.read()))), holder);
    }
    public static void main(String[] args) {
        final var values = new ArrayList<@Nullable String>();
        values.add("text");
        values.add(null);
        final var holder = new Holder<@Nullable String>(values);
        java.util.Objects.requireNonNull(read(holder).get()).add(null);
        System.out.println(values.size());
        final var $t1 = Nulls.map(java.util.Objects.requireNonNull(read(holder).get()).getLast(), $n1 -> $n1.length());
        System.out.println(Nulls.or($t1, -1));
        final var lists = new ArrayList<List<@Nullable String>>();
        lists.add(values);
        final var nestedHolder = new Holder<List<@Nullable String>>(lists);
        System.out.println(java.util.Objects.requireNonNull(java.util.Objects.requireNonNull(nested(nestedHolder).get()).getFirst()).size());
        final var texts = new ArrayList<String>();
        texts.add("safe");
        final var nonnullHolder = new Holder<String>(texts);
        System.out.println(java.util.Objects.requireNonNull(nonnull(nonnullHolder).get()).getFirst().length());
        final var entries = new Flipped<@Nullable String, Integer>();
        entries.put(1, null);
        final var $t2 = Nulls.map(java.util.Objects.requireNonNull(mapped(entries).get()).iterator().next(), $n2 -> $n2.length());
        System.out.println(Nulls.or($t2, -2));
        System.out.println(java.util.Objects.requireNonNull(empty(true).get()).size());
        System.out.println(java.util.Objects.requireNonNull(bound(false, holder).get()).size());
        final Function<Holder<@Nullable String>, List<@Nullable String>> callback = Holder::read;
        System.out.println(java.util.Objects.requireNonNull(stored(true, holder, callback).get()).size());
    }
}
