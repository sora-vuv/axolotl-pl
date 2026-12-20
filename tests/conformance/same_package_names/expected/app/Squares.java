package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.Shapes.Square;

@NullMarked public final class Squares {
    private Squares() {}
    public static String label(Square s) {
        Nulls.param(s, "s");
        return "square " + s.side();
    }
}
