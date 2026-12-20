package foreign;

import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.*;

@NullUnmarked
public class Probe<T extends @Nullable Object> {
    public static @NonNull String plainNN = "safe";
    public static @Nullable String plainNull = null;
    public static String unknown = "safe";
    public static @Nullable @NonNull String conflict = null;
    public @NonNull T item;

    public Probe(T value) { item = java.util.Objects.requireNonNull(value); }

    @NullMarked
    public static class Marked<T extends @Nullable Object> {
        public @NonNull T item;
        public Marked(T value) { item = java.util.Objects.requireNonNull(value); }
    }

    public static int @NonNull [] primitiveArray = new int[]{1};
    public static @Nullable String @NonNull [] arrayNN = new String[]{null};
    public static @NonNull String @Nullable [] arrayNull = null;
    public static @NonNull List<@Nullable String> nullableList = java.util.Arrays.asList((String)null);
    public static @NonNull Function<@Nullable String,@NonNull String> callback = new Function<>() {
        public @NonNull String apply(@Nullable String value) { return "safe"; }
        public @NonNull String toString() { return "safe"; }
    };
    public static @NonNull Function<@Nullable String,@Nullable String> nullableResult = value -> null;

    // A nongeneric owner can still expose a generic producer through inheritance.
    public static class PlainList extends java.util.ArrayList<String> {
        public PlainList() { add(null); }
    }
    public static @NonNull PlainList plainSubclass = new PlainList();

    public static class Value implements Comparable<Value> {
        public @NonNull String text() { return "safe"; }
        public int compareTo(Value other) { return 0; }
    }
    public static @NonNull Value scalar = new Value();
}
