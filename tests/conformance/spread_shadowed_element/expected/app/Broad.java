package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Broad {
    private Broad() {}
    public static String mark(String tag, Object... items) {
        Nulls.param(tag, "tag");
        java.util.List<Object> items$ = Nulls.varargs(items, "items");
        return tag + " objects " + items$.size();
    }
}
