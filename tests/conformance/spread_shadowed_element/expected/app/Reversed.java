package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.Main.Appendable;
import static app.Exact.mark;
import static app.Broad.mark;
import java.util.List;

@NullMarked public final class Reversed {
    private Reversed() {}
    public static void check(List<Appendable> items, List<StringBuilder> builders) {
        Nulls.param(items, "items");
        Nulls.param(builders, "builders");
        System.out.println(mark("reversed", Nulls.<java.lang.Object>spread(items)));
        System.out.println(mark("reversed", Nulls.<java.lang.Appendable>spread(builders)));
    }
}
