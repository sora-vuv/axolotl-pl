package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Exact.label;
import static app.Broad.label;
import static app.Exact.price;
import static app.Broad.price;
import java.util.List;

@NullMarked public final class Reverse {
    private Reverse() {}
    public static void check(List<String> tags) {
        Nulls.param(tags, "tags");
        final int amount = 16_777_217;
        final List<Object> objects = List.of("one");
        System.out.println(label("reverse", Nulls.<java.lang.String>spread(tags)));
        System.out.println(label("reverse", Nulls.<java.lang.Object>spread(objects)));
        System.out.println(price(amount, Nulls.<java.lang.String>spread(tags)));
        System.out.println(price(amount, Nulls.<java.lang.Object>spread(objects)));
    }
}
