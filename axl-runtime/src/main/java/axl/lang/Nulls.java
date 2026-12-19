package axl.lang;
import java.lang.reflect.Array;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;
import java.util.stream.Stream;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
/**
 * Support for the Java that the Axolotl compiler writes for null safety (the elvis operator, the null checks of
 * parameters, pipes). It is public only because generated code in other packages calls it and is not for direct use:
 * the methods may change or move in any release.
 */
@NullMarked public final class Nulls {
    private Nulls() {}
    // NullAway does not check what a lambda returns for JDK interfaces such as Supplier, so `a ?: b`
    // with a nullable `b` would pass as non-null; a null-marked interface makes it check.
    @FunctionalInterface public interface Fallback<T extends @Nullable Object> { T get(); }
    public static <T extends @Nullable Object> T or(@Nullable T a, Fallback<T> b) { return a != null ? a : b.get(); }
    // `a ?: 0` with a Long, Float or Double `a`: a lambda returning the int 0 would not fit their wrapper.
    public static int or(@Nullable Integer a, int b) { return a != null ? a : b; }
    public static long or(@Nullable Long a, long b) { return a != null ? a : b; }
    public static float or(@Nullable Float a, float b) { return a != null ? a : b; }
    public static double or(@Nullable Double a, double b) { return a != null ? a : b; }
    // `n ?: 0` with a primitive `n`: without these, boxing it would fit both the overloads above and below.
    public static int or(int a, int b) { return a; }
    public static long or(long a, long b) { return a; }
    public static float or(float a, float b) { return a; }
    public static double or(double a, double b) { return a; }
    // `a ?: 0` with a Number or Object `a`, which none of the above takes.
    public static <T extends @Nullable Object> T or(@Nullable T a, T b) { return a != null ? a : b; }
    // `a ?: b!!`: the fallback's `!!`, which NullAway types as not null, unlike requireNonNull there.
    public static <T> T sure(@Nullable T value) { return java.util.Objects.requireNonNull(value); }
    // A non-null parameter of code Java can call: a Java caller's null fails on entry, naming the
    // parameter, instead of deep inside code that trusted the type. It gives the value for `this(...)`
    // and `super(...)` arguments, before which Java 21 allows no statement.
    public static <T> T param(@Nullable T value, String name) {
        if (value == null) {
            throw nullParameter(name);
        }
        return value;
    }
    // A read of a `late var` property, which a framework sets after the object is made: before that it
    // fails here, naming the property, instead of passing the null on.
    public static <T> T late(@Nullable T value, String property, String owner) {
        if (value == null) {
            throw new IllegalStateException("late property " + property + " of " + owner + " has not been set");
        }
        return value;
    }
    // A `vararg` parameter: the body reads the array Java passes as a list, a copy that the caller can no
    // longer change. A null array from Java, as in `f((String[]) null)`, is read as no values, an empty
    // list, as if the caller had passed none; it is not an error and the parameter checks do not report it.
    public static <T extends @Nullable Object> List<T> varargs(T @Nullable [] values) {
        return values == null ? List.of() : Collections.unmodifiableList(Arrays.asList(values.clone()));
    }
    // A `vararg` parameter of a non-null type, checked as a parameter is: a null element from Java fails
    // on entry, naming it. A null array is no values, as above.
    public static <T> List<T> varargs(T @Nullable [] values, String name) {
        if (values == null) {
            return List.of();
        }
        for (int i = 0; i < values.length; i++) {
            if (values[i] == null) {
                throw nullParameter(name + "[" + i + "]");
            }
        }
        return List.of(values);
    }
    public static List<Integer> varargs(int @Nullable [] values) {
        if (values == null) {
            return List.of();
        }
        Integer[] boxed = new Integer[values.length];
        for (int i = 0; i < values.length; i++) {
            boxed[i] = values[i];
        }
        return List.of(boxed);
    }
    public static List<Long> varargs(long @Nullable [] values) {
        if (values == null) {
            return List.of();
        }
        Long[] boxed = new Long[values.length];
        for (int i = 0; i < values.length; i++) {
            boxed[i] = values[i];
        }
        return List.of(boxed);
    }
    public static List<Float> varargs(float @Nullable [] values) {
        if (values == null) {
            return List.of();
        }
        Float[] boxed = new Float[values.length];
        for (int i = 0; i < values.length; i++) {
            boxed[i] = values[i];
        }
        return List.of(boxed);
    }
    public static List<Double> varargs(double @Nullable [] values) {
        if (values == null) {
            return List.of();
        }
        Double[] boxed = new Double[values.length];
        for (int i = 0; i < values.length; i++) {
            boxed[i] = values[i];
        }
        return List.of(boxed);
    }
    public static List<Boolean> varargs(boolean @Nullable [] values) {
        if (values == null) {
            return List.of();
        }
        Boolean[] boxed = new Boolean[values.length];
        for (int i = 0; i < values.length; i++) {
            boxed[i] = values[i];
        }
        return List.of(boxed);
    }
    // `f(*xs)`: the list as the array of a varargs parameter. Called with no values, Java creates `reified`
    // for the element type it infers from the call, so the array has the class the method expects, also
    // for a type variable, whose erasure Java uses.
    @SafeVarargs
    public static <T extends @Nullable Object> T[] spread(Collection<? extends T> items, T... reified) {
        return items.toArray(Arrays.copyOf(reified, 0));
    }
    // `f(*xs)` for a `vararg` parameter of a primitive type: a null element fails as unboxing it would.
    public static int[] intArray(Collection<Integer> items) {
        int[] result = new int[items.size()];
        int i = 0;
        for (int item : items) {
            result[i++] = item;
        }
        return result;
    }
    public static long[] longArray(Collection<Long> items) {
        long[] result = new long[items.size()];
        int i = 0;
        for (long item : items) {
            result[i++] = item;
        }
        return result;
    }
    public static float[] floatArray(Collection<Float> items) {
        float[] result = new float[items.size()];
        int i = 0;
        for (float item : items) {
            result[i++] = item;
        }
        return result;
    }
    public static double[] doubleArray(Collection<Double> items) {
        double[] result = new double[items.size()];
        int i = 0;
        for (double item : items) {
            result[i++] = item;
        }
        return result;
    }
    public static boolean[] booleanArray(Collection<Boolean> items) {
        boolean[] result = new boolean[items.size()];
        int i = 0;
        for (boolean item : items) {
            result[i++] = item;
        }
        return result;
    }
    // A list, set or other collection in a field of a public data class whose elements may not be null:
    // a library that builds the record, as Jackson does from `[null]`, cannot put a null in it unnoticed,
    // which would fail later in code that trusted the type.
    public static void elements(@Nullable Collection<?> values, String name) {
        if (values == null) {
            throw nullParameter(name);
        }
        int i = 0;
        for (Object value : values) {
            if (value == null) {
                throw nullParameter(name + "[" + i + "]");
            }
            i++;
        }
    }
    // The same for a map, whose keys, values or both may not be null.
    public static void entries(@Nullable Map<?, ?> values, String name, boolean keys, boolean items) {
        if (values == null) {
            throw nullParameter(name);
        }
        for (Map.Entry<?, ?> entry : values.entrySet()) {
            if (keys && entry.getKey() == null) {
                throw nullFailure("parameter " + name + " of ", " must not have a null key");
            }
            if (items && entry.getValue() == null) {
                throw nullParameter(name + "[" + entry.getKey() + "]");
            }
        }
    }
    // A nested collection in a public record has a finite shape known at compile time.
    // A leaf checks only the value itself. A collection has items, and a map also has keys.
    public static final class Check {
        private final boolean nullable;
        private final @Nullable Check keys;
        private final @Nullable Check items;
        private Check(boolean nullable, @Nullable Check keys, @Nullable Check items) {
            this.nullable = nullable;
            this.keys = keys;
            this.items = items;
        }
    }
    public static final Check REQUIRED = new Check(false, null, null);
    public static final Check ANY = new Check(true, null, null);
    public static Check collectionOf(Check items) {
        return new Check(false, null, items);
    }
    public static Check mapOf(Check keys, Check items) {
        return new Check(false, keys, items);
    }
    public static Check orNull(Check check) {
        return new Check(true, check.keys, check.items);
    }
    public static void nested(@Nullable Object value, String name, Check check) {
        Violation bad = violation(value, check);
        if (bad == null) {
            return;
        }
        if (bad.key) {
            throw nullFailure("parameter " + name + bad.path + " of ", " must not have a null key");
        }
        throw nullParameter(name + bad.path);
    }
    // Build the path only on failure. In particular, a successful check never formats a map key.
    private record Violation(String path, boolean key) {
        Violation under(String prefix) {
            return new Violation(prefix + path, key);
        }
    }
    private static @Nullable Violation violation(@Nullable Object value, Check check) {
        if (value == null) {
            return check.nullable ? null : new Violation("", false);
        }
        if (check.items == null) {
            return null;
        }
        int i = 0;
        if (check.keys == null) {
            for (Object item : (Collection<?>) value) {
                Violation bad = violation(item, check.items);
                if (bad != null) {
                    return bad.under("[" + i + "]");
                }
                i++;
            }
        } else {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (check.keys != ANY) {
                    Object key = entry.getKey();
                    Violation bad = violation(key, check.keys);
                    if (bad != null) {
                        return key == null ? new Violation("", true) : bad.under(".keys[" + i + "]");
                    }
                }
                if (check.items != ANY) {
                    Violation bad = violation(entry.getValue(), check.items);
                    if (bad != null) {
                        return bad.under("[" + entry.getKey() + "]");
                    }
                }
                i++;
            }
        }
        return null;
    }
    private static NullPointerException nullParameter(String name) {
        return nullFailure("parameter " + name + " of ", " must not be null");
    }
    // The method is read from the stack only when the check fails, which keeps the call short; the
    // trace then starts at that method, as if it had thrown.
    private static NullPointerException nullFailure(String before, String after) {
        StackTraceElement[] trace = new Throwable().getStackTrace();
        int first = 0;
        while (first < trace.length - 1 && trace[first].getClassName().equals(Nulls.class.getName())) {
            first++;
        }
        var e = new NullPointerException(before + methodName(trace[first]) + after);
        e.setStackTrace(Arrays.copyOfRange(trace, first, trace.length));
        return e;
    }
    private static String methodName(StackTraceElement frame) {
        String className = frame.getClassName();
        String simple = className.substring(Math.max(className.lastIndexOf('.'), className.lastIndexOf('$')) + 1);
        String method = frame.getMethodName();
        // javac names the method of a lambda `lambda$main$0` after the method it is written in.
        if (method.startsWith("lambda$") && method.indexOf('$', 7) > 7) {
            String enclosing = method.substring(7, method.indexOf('$', 7));
            return "a lambda in " + (enclosing.equals("new") ? "the " + simple + " constructor"
                    : enclosing.equals("static") ? simple : simple + "." + enclosing);
        }
        return method.equals("<init>") ? "the " + simple + " constructor" : simple + "." + method;
    }
    // `(a ?: f()) == (b ?: g())` whose types the translator does not know: both may be boxed, and `==`
    // compares numbers by value, as Axolotl does for Int, and other objects by reference.
    public static boolean same(@Nullable Object a, @Nullable Object b) {
        if (a instanceof Number x && b instanceof Number y) {
            return isFloating(x) || isFloating(y) ? x.doubleValue() == y.doubleValue() : x.longValue() == y.longValue();
        }
        return a instanceof Boolean || a instanceof Character ? a.equals(b) : a == b;
    }
    // `m.get(k) == 3`: a boxed value that may be null against the same type that cannot be, compared without boxing the
    // other side and calling `equals`. An element of a `List<Int>` is not null for Axolotl and still an `Integer` for Java,
    // so every pairing of the primitive and its box has a method.
    public static boolean equal(@Nullable Integer a, @Nullable Integer b) { return java.util.Objects.equals(a, b); }
    public static boolean equal(@Nullable Integer a, int b) { return a != null && a == b; }
    public static boolean equal(int a, @Nullable Integer b) { return b != null && a == b; }
    public static boolean equal(int a, int b) { return a == b; }
    public static boolean equal(@Nullable Long a, @Nullable Long b) { return java.util.Objects.equals(a, b); }
    public static boolean equal(@Nullable Long a, long b) { return a != null && a == b; }
    public static boolean equal(long a, @Nullable Long b) { return b != null && a == b; }
    public static boolean equal(long a, long b) { return a == b; }
    public static boolean equal(@Nullable Boolean a, @Nullable Boolean b) { return java.util.Objects.equals(a, b); }
    public static boolean equal(@Nullable Boolean a, boolean b) { return a != null && a == b; }
    public static boolean equal(boolean a, @Nullable Boolean b) { return b != null && a == b; }
    public static boolean equal(boolean a, boolean b) { return a == b; }
    public static boolean equal(@Nullable Character a, @Nullable Character b) { return java.util.Objects.equals(a, b); }
    public static boolean equal(@Nullable Character a, char b) { return a != null && a == b; }
    public static boolean equal(char a, @Nullable Character b) { return b != null && a == b; }
    public static boolean equal(char a, char b) { return a == b; }
    // `a === b`: Java's `==` on references, which Error Prone's ReferenceEquality reports in the generated code of the caller.
    public static boolean identical(@Nullable Object a, @Nullable Object b) { return a == b; }
    private static boolean isFloating(Number n) { return n instanceof Double || n instanceof Float; }
    // `c ? a : b` with an Integer `a` and a Long `b` unboxes both; converting `a` first keeps a null.
    @Contract("!null -> !null")
    public static @Nullable Long toLong(@Nullable Number a) { return a == null ? null : a.longValue(); }
    @Contract("!null -> !null")
    public static @Nullable Float toFloat(@Nullable Number a) { return a == null ? null : a.floatValue(); }
    @Contract("!null -> !null")
    public static @Nullable Double toDouble(@Nullable Number a) { return a == null ? null : a.doubleValue(); }
    // `Character(code)`: Java's `(char) code` keeps the low 16 bits of any number, so a code out of range, such as the -1
    // of Reader.read() at the end, would become another character.
    public static char toChar(int code) {
        if (code < Character.MIN_VALUE || code > Character.MAX_VALUE) {
            throw new IllegalArgumentException("not a character code: " + code);
        }
        return (char) code;
    }
    // A bound or step of a counting `for` whose type the translator does not know: javac rejects one
    // that is not an int or a long, such as a double, which would make the variable a double.
    public static int bound(int value) { return value; }
    public static long bound(long value) { return value; }
    // A `when` subject of a type the translator does not know: an int becomes an Integer, which a
    // switch with `case null` takes.
    public static <T extends @Nullable Object> T box(T a) { return a; }
    // Stream.map takes a JDK Function, whose result NullAway does not check either: a pipe's map
    // stage must not put nulls into a List<T>.
    @FunctionalInterface public interface NonNullFunction<T extends @Nullable Object, R> { R apply(T value); }
    public static <T extends @Nullable Object, R> Function<T, R> nonNull(NonNullFunction<T, R> f) { return f::apply; }
    // A `map` whose next stage is `filter { it != null }`, which drops the nulls it produces, or whose
    // list goes to a type written with `?`.
    @FunctionalInterface public interface NullableFunction<T extends @Nullable Object, R> { @Nullable R apply(T value); }
    public static <T extends @Nullable Object, R> Function<T, @Nullable R> nullable(NullableFunction<T, R> f) { return f::apply; }
    // A `map` whose elements nothing requires to be non-null: the javac plugin takes them as nullable
    // only where the lambda gives null, and checks them where they are used.
    public static <T extends @Nullable Object, R> Function<T, @Nullable R> asGiven(NullableFunction<T, R> f) { return f::apply; }
    // findFirst throws on a null element; a pipe's `first` gives null for it as for an empty pipe.
    // It takes the stream's iterator, not the stream: the argument then has its type before Java picks
    // an overload for the call around `first`, such as println(char[]) or println(String).
    public static <T extends @Nullable Object> @Nullable T first(Iterator<T> items) {
        return items.hasNext() ? items.next() : null;
    }
    // A pipe's `flatMap`: the lambda gives each element's collection, whose elements take its place.
    public static <T extends @Nullable Object, R extends @Nullable Object> Function<T, Stream<? extends R>> flat(
            Function<? super T, ? extends Collection<? extends R>> f) {
        return value -> f.apply(value).stream();
    }
    // A pipe's `groupBy`: the elements by the key the lambda gives, in the order of the elements.
    public static <T extends @Nullable Object, K> Map<K, List<T>> groupBy(Stream<T> items, Function<? super T, ? extends K> key) {
        return items.collect(Collectors.groupingBy(key, LinkedHashMap::new, Collectors.toList()));
    }
    // Double addition is not associative. forEachOrdered visits elements one at a time in
    // encounter order even on a parallel stream. The first element keeps the sign of a lone -0.0.
    public static double sum(DoubleStream items) {
        class Total implements DoubleConsumer {
            boolean empty = true;
            double value;
            @Override public void accept(double item) {
                value = empty ? item : value + item;
                empty = false;
            }
        }
        Total total = new Total();
        items.forEachOrdered(total);
        return total.value;
    }
    // A boxed sum may also add Doubles. The receiver fixes the element type before javac
    // selects the overloads of Nulls::plus and sum, as with Stream.reduce.
    public record Ordered<T extends @Nullable Object>(Stream<T> items) {
        public Optional<T> reduce(BinaryOperator<T> add) {
            class Total implements Consumer<T> {
                @Nullable T value;
                @Override public void accept(T item) {
                    value = Objects.requireNonNull(value == null ? item : add.apply(value, item));
                }
            }
            Total total = new Total();
            items.forEachOrdered(total);
            return Optional.ofNullable(total.value);
        }
    }
    public static int plus(int a, int b) { return a + b; }
    public static long plus(long a, long b) { return a + b; }
    public static double plus(double a, double b) { return a + b; }
    public static int sum(Optional<Integer> total, int none) { return total.orElse(none); }
    public static long sum(Optional<Long> total, long none) { return total.orElse(none); }
    public static double sum(Optional<Double> total, double none) { return total.orElse(none); }
    // Wraps the stream of `|> filter { it != null }`: NullAway keeps the `?` of the elements through
    // Stream.filter, so the result could not be stored as a List<String>.
    public static <T> Stream<T> nonNulls(Stream<? extends @Nullable T> items) {
        return items.filter(Objects::nonNull).<T>map(item -> item);
    }
    // As an argument, a Nulls.map call takes its type from the overloads of the method it is passed to,
    // and println(String) and println(char[]) both fit. As the receiver of `.value()` it is typed first.
    public record Typed<T extends @Nullable Object>(@Nullable T value) {}
    public static <T extends @Nullable Object> Typed<T> typed(@Nullable T value) { return new Typed<>(value); }
    // An `if` value with a `?:` branch is typed the same way; it may be null only when a branch may be.
    public record Inferred<T extends @Nullable Object>(T value) {}
    public static <T extends @Nullable Object> Inferred<T> inferred(T value) { return new Inferred<>(value); }
    public record Present<T>(T value) {}
    public static <T> Present<T> present(T value) { return new Present<>(value); }
    // Only a non-null receiver reaches the lambda. NullAway can infer a nullable one in `r.value?.get(0)?.trim() ?: ""`.
    public static <T, R> @Nullable R map(@Nullable T a, Function<? super @NonNull T, ? extends @Nullable R> f) {
        return a == null ? null : f.apply(a);
    }
    // The source of a pipe whose type the translator does not know, such as `bag.items.stream()`:
    // Java picks the overload, so a stream is not streamed again.
    public static <T extends @Nullable Object> Stream<T> stream(Collection<T> items) { return items.stream(); }
    public static <T extends @Nullable Object> Stream<T> stream(Stream<T> items) { return items; }
    // A single enhanced for loop for mapResult keeps T's nullness even when the type is inferred.
    // The caller still owns the stream.
    public static <T extends @Nullable Object> Iterable<T> once(Stream<T> items) { return items::iterator; }
    // A list passed where Java takes an array of a generic class, `Map.ofEntries(entries)`: unlike
    // `entries.toArray(new Map.Entry[0])`, the array gets its type arguments from the list.
    @SuppressWarnings("unchecked")
    public static <T> T[] arrayOf(Collection<? extends T> items, Class<?> element) {
        return items.toArray((T[]) Array.newInstance(element, 0));
    }
}
