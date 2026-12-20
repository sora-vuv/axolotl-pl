package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Broad.select;
import static app.Exact.select;
import static app.Foreign.select;
import static app.Broad.mark;
import static app.Exact.mark;
import static app.Foreign.mark;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final List<String> tags = List.of("one", "two");
        System.out.println(select("fn", Nulls.<java.lang.Object>spread(tags)));
        System.out.println(mark(mark, Nulls.<java.lang.Object>spread(tags)));
    }
}
