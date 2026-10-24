package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public interface Base {
    default String Wrap(String s) {
        Nulls.param(s, "s");
        return "[" + s + "]";
    }
}
