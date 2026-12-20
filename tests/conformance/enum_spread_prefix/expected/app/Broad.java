package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Broad {
    private Broad() {}
    public static String size(Appendable target, Object... items) {
        Nulls.param(target, "target");
        java.util.List<Object> items$ = Nulls.varargs(items, "items");
        return target.toString() + " objects " + items$.size();
    }
}
