package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

@NullMarked public final class Main {
    private Main() {}
    public static final java.util.List<String> empty = Collections.<String>emptyList();
    public static final List<Object> wide = List.<Object>of("text");
    public static final java.util.List<List<@Nullable String>> nested = Collections.<List<@Nullable String>>emptyList();
    public static final java.util.List<Class<? extends @Nullable Object>> tokens = Collections.<Class<? extends @Nullable Object>>emptyList();
    public static final Result<String, String> result = Optional.<String>of("mapped")
            .<Result<String, String>>map(it -> new Ok<>(it)).orElse(new Err<>("bad"));
    public static final class Converter<T extends @Nullable Object> {
        public <R extends @Nullable Object> String map(R value, Function<R, String> action) {
            Nulls.param(action, "action");
            return action.apply(value);
        }
    }
    public static <T extends @Nullable Object> T first(T value) {
        return value;
    }
    @SafeVarargs public static <T extends @Nullable Object> int count(T... items) {
        List<T> items$ = Nulls.varargs(items);
        return items$.size();
    }
    public static String pair(List<Object> values, String value) {
        Nulls.param(values, "values");
        Nulls.param(value, "value");
        return values.getFirst().toString() + value;
    }
    public static Result<String, String> load(boolean fail) {
        final var value = GenericApi.mark("right");
        return (fail ? new Err<>("bad") : new Ok<>(value));
    }
    public static Result<String, String> sequence(boolean fail) {
        final var $t1 = List.<Object>of(GenericApi.mark("left"));
        final var $t2 = load(fail);
        if ($t2.isErr()) return Attempts.propagate($t2);
        return new Ok<>(pair($t1, Attempts.unwrap($t2)));
    }
    public static Result<String, String> lifted() {
        final var $t1 = GenericApi.instance();
        final var $t2 = load(false);
        if ($t2.isErr()) return Attempts.propagate($t2);
        final var value = Nulls.or(Nulls.map($t1.<String>maybeIdentity(Attempts.unwrap($t2)), $n1 -> $n1.trim()), () -> "none");
        return new Ok<>(value);
    }
    public static void main(String[] args) {
        System.out.println(empty.size());
        System.out.println(wide.getFirst().getClass().getSimpleName());
        System.out.println(nested.size() + tokens.size());
        System.out.println(List.<Integer>of(1, 2).getFirst() + java.util.Objects.requireNonNull(Map.<String, Integer>of("n", 3).get("n")));
        System.out.println(java.util.Collections.<String>singletonList(" chain ").getFirst().trim());
        System.out.println(new Converter<Integer>().<String>map("test", it -> it.toUpperCase()));
        System.out.println(Main.<String>first("label"));
        System.out.println(Main.<String>count(Nulls.spread(List.of("a", "b"))));
        System.out.println(result);
        GenericApi.reset();
        System.out.println(Nulls.present(Nulls.or(Nulls.map(GenericApi.receiver(false), $n1 -> $n1.<String>id(GenericApi.argument())), () -> "none")).value());
        System.out.println(Nulls.present(Nulls.or(Nulls.map(GenericApi.receiver(true), $n2 -> Nulls.map($n2.<String>id(GenericApi.argument()), $n3 -> $n3.trim())), () -> "none")).value());
        System.out.println(GenericApi.counts());
        GenericApi.reset();
        System.out.println(sequence(true).isErr());
        System.out.println(GenericApi.events());
        GenericApi.reset();
        System.out.println(lifted());
        System.out.println(GenericApi.events());
    }
}
