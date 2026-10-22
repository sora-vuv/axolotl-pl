package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.Shapes.Shape;
import app.Shapes.Circle;
import app.Shapes.Square;

@NullMarked public final class Labels {
    private Labels() {}
    public static String label(Circle c) {
        Nulls.param(c, "c");
        return "circle " + c.r();
    }
    public static Shape makeShape() {
        return new Square(3.0);
    }
}
