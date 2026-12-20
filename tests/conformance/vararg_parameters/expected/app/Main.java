package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.Strings.Box;
import app.Strings.Level;
import app.Strings.Prefix;
import app.Strings.Shout;
import app.Strings.Tags;
import java.util.List;
import java.util.stream.IntStream;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        System.out.println(Strings.join("-", "a", "b", "c"));
        System.out.println(Strings.join("-"));
        System.out.println(Strings.sum(1, 2, 3) + Strings.sum());
        System.out.println(Strings.listOf("x", "y"));
        System.out.println(Strings.count("a", null, "b"));
        System.out.println(Strings.widths(1L, null, 3L) + " " + Strings.widened());
        System.out.println(Strings.describe("a") + ", " + Strings.describe("a", "b") + ", " + Strings.describe());
        final var names = List.of("p", "q");
        System.out.println(Strings.size(names) + ", " + Strings.size("p") + ", " + Strings.size(Nulls.<java.lang.String>spread(names)));
        System.out.println(Strings.join("+", Nulls.<java.lang.String>spread(names)));
        System.out.println(Strings.sum(Nulls.intArray(List.of(4, 5))));
        System.out.println(Strings.listOf(Nulls.spread(names)).size());
        System.out.println(Strings.shown("a", "b"));
        System.out.println(new Tags("a").with("b", "c").names);
        System.out.println(new Tags(Nulls.<java.lang.String>spread(names)).names);
        System.out.println(new Box<String>("x").plus("y", "z"));
        final Shout shout = new Prefix("> ");
        System.out.println(shout.twice("hi", "there"));
        System.out.println(Level.HIGH.shout("a", "b"));
        final java.util.function.Supplier<String> joined = () -> Strings.join(",", Nulls.<java.lang.String>spread(names));
        System.out.println(joined.get());
        System.out.println(String.format("%s-%s", Nulls.<java.lang.Object>spread(names)) + " " + IntStream.of(Nulls.intArray(List.of(1, 2, 3))).sum());
        System.out.println(Strings.objects(Nulls.<java.lang.Object>spread(names)));
    }
}
