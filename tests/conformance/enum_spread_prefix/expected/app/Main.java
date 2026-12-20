package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Broad.size;
import static lib.Exact.size;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final List<Integer> ids = List.of(1, 2);
        System.out.println(size(new StringBuilder("out"), Nulls.<java.lang.Object>spread(ids)));
    }
}
