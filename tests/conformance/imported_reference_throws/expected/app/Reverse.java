package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Rows.first;
import static app.Counts.first;
import java.io.StringReader;

@NullMarked public final class Reverse {
    private Reverse() {}
    private static String letter(StringReader input, int row) throws java.io.IOException {
        return Character.toString(input.read());
    }
    public static String reverse() {
        return first("xyz", Reverse::letter);
    }
}
