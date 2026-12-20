package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Counts.first;
import static app.Rows.first;
import java.io.StringReader;

@NullMarked public final class ThroughField {
    private ThroughField() {}
    private static String letter(StringReader input, int row) throws java.io.IOException {
        return Character.toString(input.read());
    }
    public static String read() {
        return first("file", ThroughField::letter);
    }
}
