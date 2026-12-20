package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Broad {
    private Broad() {}
    public static String select(Object key, Object... tags) {
        Nulls.param(key, "key");
        java.util.List<Object> tags$ = Nulls.varargs(tags, "tags");
        return key + " broad " + tags$.size();
    }
    public static String mark(Object key, Object... tags) {
        Nulls.param(key, "key");
        java.util.List<Object> tags$ = Nulls.varargs(tags, "tags");
        return key + " broad " + tags$.size();
    }
    public static String pick(Object key, Object... tags) {
        Nulls.param(key, "key");
        java.util.List<Object> tags$ = Nulls.varargs(tags, "tags");
        return key + " broad " + tags$.size();
    }
    public static String store(Object key, Object... tags) {
        Nulls.param(key, "key");
        java.util.List<Object> tags$ = Nulls.varargs(tags, "tags");
        return key + " broad " + tags$.size();
    }
    public static String count(int... xs) {
        java.util.List<Integer> xs$ = Nulls.varargs(xs);
        return "primitive " + xs$;
    }
    public static String label(String key, int... xs) {
        Nulls.param(key, "key");
        java.util.List<Integer> xs$ = Nulls.varargs(xs);
        return key + " primitive " + xs$;
    }
    public static String label(String key, @Nullable Integer... xs) {
        Nulls.param(key, "key");
        java.util.List<@Nullable Integer> xs$ = Nulls.varargs(xs);
        return key + " boxed " + xs$;
    }
}
