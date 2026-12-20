package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Broad.mark;
import static app.Exact.mark;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public enum Appendable { ENTRY }
    public static void main(String[] args) {
        final List<Appendable> items = List.of(Appendable.ENTRY);
        System.out.println(mark("entry", Nulls.<java.lang.Object>spread(items)));
        final List<java.lang.Appendable> text = List.of(new StringBuilder());
        System.out.println(mark("text", Nulls.<java.lang.Appendable>spread(text)));
        final List<StringBuilder> builders = List.of(new StringBuilder());
        System.out.println(mark("builder", Nulls.<java.lang.Appendable>spread(builders)));
        Reversed.check(items, builders);
    }
}
