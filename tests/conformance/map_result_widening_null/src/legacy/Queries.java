package legacy;

import axl.lang.Ok;
import axl.lang.Result;
import java.util.ArrayList;
import java.util.HashMap;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.NullUnmarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public final class Queries {
    public static final class Aliases extends ArrayList<@Nullable String> {}
    public static final class Reverse<V extends @Nullable Object, K extends @Nullable Object> extends HashMap<K, V> {}

    public static Result<Aliases, String> aliases(String key) {
        var names = new Aliases();
        names.add(null);
        return new Ok<>(names);
    }

    public static Result<Reverse<@Nullable String, String>, String> reversed(String key) {
        var names = new Reverse<@Nullable String, String>();
        names.put(key, null);
        return new Ok<>(names);
    }

    public static class Outer<T extends @Nullable Object> {
        public class Inner extends ArrayList<T> {}
        public class Table<U extends @Nullable Object> extends HashMap<U, T> {}
    }

    public static Result<Outer<@Nullable String>.Inner, String> inside(String key) {
        var names = new Outer<@Nullable String>().new Inner();
        names.add(null);
        return new Ok<>(names);
    }

    public static Result<Outer<@Nullable String>.Table<String>, String> table(String key) {
        var names = new Outer<@Nullable String>().new Table<String>();
        names.put(key, null);
        return new Ok<>(names);
    }

    public static Result<? extends Aliases, String> extended(String key) {
        return aliases(key);
    }

    @NullUnmarked public static class LegacyNames extends ArrayList<String> {}
    @NullUnmarked public static class KnownNames extends ArrayList<@NonNull String> {}
    @NullUnmarked public static class TypedNames<T extends @Nullable Object> extends ArrayList<T> {}

    public static Result<LegacyNames, String> old(String key) {
        var names = new LegacyNames();
        names.add(null);
        return new Ok<>(names);
    }

    public static Result<KnownNames, String> known(String key) {
        return new Ok<>(new KnownNames());
    }

    public static Result<TypedNames<String>, String> typed(String key) {
        return new Ok<>(new TypedNames<>());
    }
}
