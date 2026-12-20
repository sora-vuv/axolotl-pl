package lib;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Exact {
    private Exact() {}
    public enum Appendable { ENTRY }
    public static String size(Appendable target, int... items) {
        Nulls.param(target, "target");
        java.util.List<Integer> items$ = Nulls.varargs(items);
        return target.toString() + " ints " + items$.size();
    }
}
