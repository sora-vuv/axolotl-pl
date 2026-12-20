package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Counter {
    public String count(Object... items) {
        List<Object> items$ = Nulls.varargs(items, "items");
        return "objects " + items$.size();
    }
    private String count(int... items) {
        List<Integer> items$ = Nulls.varargs(items);
        return "ints " + items$.size();
    }
    public String local() {
        return count(Nulls.intArray(List.of(1, 2)));
    }
}
