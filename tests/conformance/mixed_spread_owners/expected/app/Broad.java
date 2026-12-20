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
}
