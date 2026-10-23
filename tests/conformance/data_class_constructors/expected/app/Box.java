package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public record Box<T>(T value, int count) {
    public Box {
        Nulls.param(value, "value");
    }
    public Box(T value) {
        this(Nulls.param(value, "value"), 1);
    }
    @SafeVarargs public Box(T... values$) {
        this(Nulls.varargs(values$, "values").get(0), Nulls.varargs(values$, "values").size());
    }
    public Box<T> withValue(T value) {
        return new Box<>(value, count);
    }
    public Box<T> withCount(int count) {
        return new Box<>(value, count);
    }
}
