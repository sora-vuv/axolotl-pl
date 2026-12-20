package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.StringReader;

@NullMarked public final class Callbacks {
    private Callbacks() {}
    public static String read(StringReader input, int row) throws java.io.IOException {
        Nulls.param(input, "input");
        return Character.toString(input.read());
    }
    @Throws(java.io.FileNotFoundException.class) public static String annotated(
            StringReader input, int row) throws java.io.FileNotFoundException, java.io.IOException {
        Nulls.param(input, "input");
        return Character.toString(input.read());
    }
}
