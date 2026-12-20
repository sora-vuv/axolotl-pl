package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Exact {
    private Exact() {}
    public static String select(Object key, String... tags) {
        Nulls.param(key, "key");
        java.util.List<String> tags$ = Nulls.varargs(tags, "tags");
        return key + " exact " + tags$.size();
    }
    public static String mark(Object key, String... tags) {
        Nulls.param(key, "key");
        java.util.List<String> tags$ = Nulls.varargs(tags, "tags");
        return key + " exact " + tags$.size();
    }
    public static String pick(Object key, String... tags) {
        Nulls.param(key, "key");
        java.util.List<String> tags$ = Nulls.varargs(tags, "tags");
        return key + " exact " + tags$.size();
    }
    public static String store(Object key, String... tags) {
        Nulls.param(key, "key");
        java.util.List<String> tags$ = Nulls.varargs(tags, "tags");
        return key + " exact " + tags$.size();
    }
    public static String count(@Nullable Integer... xs) {
        java.util.List<@Nullable Integer> xs$ = Nulls.varargs(xs);
        return "boxed " + xs$;
    }
}
