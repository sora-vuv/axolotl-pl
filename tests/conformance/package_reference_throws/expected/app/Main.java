package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Rows.local;
import static app.Rows.nearby;
import java.io.StringReader;

@NullMarked public final class Main {
    private Main() {}
    private static String letter(StringReader input) throws java.io.IOException {
        return Character.toString(input.read());
    }
    public static void main(String[] args) {
        System.out.println(local("alpha", Main::letter));
        System.out.println(nearby("beta", Main::letter));
        System.out.println(other.Client.text("delta"));
    }
}
