package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Exact {
    private Exact() {}
    public static String mark(String tag, java.lang.Appendable... items) {
        Nulls.param(tag, "tag");
        java.util.List<java.lang.Appendable> items$ = Nulls.varargs(items, "items");
        return tag + " appendable " + items$.size();
    }
}
