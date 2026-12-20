package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Counts.first;
import static app.Rows.first;
import static app.Rows.many;
import java.io.StringReader;

@NullMarked public final class Main {
    private Main() {}
    private static String letter(StringReader input, int row) throws java.io.IOException {
        return Character.toString(input.read());
    }
    private static String initial(StringReader input, int row) throws java.io.IOException {
        return Character.toString(input.read());
    }
    public static void main(String[] args) {
        System.out.println(first(("abc"), Main::letter));
        final String plain = first(12, (input, row) -> "no checked exception");
        System.out.println(plain);
        System.out.println(Reverse.reverse());
        System.out.println(ThroughField.read());
        System.out.println(many("yes", Main::initial, Main::initial));
    }
}
