package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Tally {
    public int count(String... values) {
        java.util.List<String> values$ = Nulls.varargs(values, "values");
        return values$.size();
    }
    public int countNullable(@Nullable String... values) {
        java.util.List<@Nullable String> values$ = Nulls.varargs(values);
        return values$.size();
    }
    public int sum(int... values) {
        java.util.List<Integer> values$ = Nulls.varargs(values);
        return Nulls.sum(values$.stream().reduce(Nulls::plus), 0);
    }
    public String join(String... values) {
        java.util.List<String> values$ = Nulls.varargs(values, "values");
        return String.join(",", values$);
    }
}
