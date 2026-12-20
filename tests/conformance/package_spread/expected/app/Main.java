package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Broad.select;
import static app.Exact.select;
import static app.Foreign.select;
import static app.Broad.mark;
import static app.Exact.mark;
import static app.Foreign.mark;
import static app.Broad.pick;
import static app.Exact.pick;
import static app.Foreign.pick;
import static app.Broad.store;
import static app.Exact.store;
import static app.Foreign.store;
import static app.Broad.count;
import static app.Exact.count;
import static app.Foreign.count;
import static app.Broad.label;
import static app.Foreign.label;
import java.util.Collections;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final List<String> tags = List.of("one", "two");
        System.out.println(select("fn", Nulls.<java.lang.Object>spread(tags)));
        System.out.println(mark(mark, Nulls.<java.lang.Object>spread(tags)));
        System.out.println(pick("same", Nulls.<java.lang.Object>spread(tags)));
        System.out.println(store("array", Nulls.<java.lang.Object>spread(tags)));
        final List<@Nullable Integer> values = Collections.singletonList(null);
        System.out.println(count(Nulls.<java.lang.Integer>spread(values)));
        System.out.println(label("same file", Nulls.<java.lang.Integer>spread(values)));
    }
}
