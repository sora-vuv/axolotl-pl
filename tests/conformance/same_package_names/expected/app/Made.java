package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Labels.makeShape;

@NullMarked public final class Made {
    private Made() {}
    public static final app.Shapes.Shape made = makeShape();
}
