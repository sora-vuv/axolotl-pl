package other;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Rows.start;
import java.io.StringReader;

@NullMarked public final class Client {
    private Client() {}
    private static String initial(StringReader input) throws java.io.IOException {
        return Character.toString(input.read());
    }
    public static String text(String line) {
        Nulls.param(line, "line");
        return start(line, Client::initial);
    }
}
