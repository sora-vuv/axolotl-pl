package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Tags {
    public final List<String> names;
    public Tags(List<String> names) {
        Nulls.param(names, "names");
        this.names = names;
    }
    public Tags(String... names) {
        this(Nulls.varargs(names, "names"));
    }
    public int size() {
        return names.size();
    }
}
