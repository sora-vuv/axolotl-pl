package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Words.select;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final List<String> words = List.of("one", "two");
        System.out.println(select(Nulls.<java.lang.String>spread(words)));
        System.out.println(select("one", "two"));
        System.out.println(Words.select(Nulls.<java.lang.String>spread(words)));
    }
}
