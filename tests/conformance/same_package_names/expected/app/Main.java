package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.geo.Geo.Point;
import java.util.List;
import static app.Labels.label;
import static app.Squares.label;
import static app.Made.made;
import app.Shapes.Shape;
import app.Shapes.Circle;
import app.Shapes.Square;
import app.Shapes.Level;
import static app.Shapes.unit;
import static app.Shapes.area;

@NullMarked public final class Main {
    private Main() {}
    public static int twice(int n) {
        return n + n + 1;
    }
    public static void main(String[] args) {
        final List<Shape> shapes = List.<Shape>of(new Circle(1.0), new Square(2.0));
        for (final var s : shapes) {
            System.out.println(area(s));
        }
        System.out.println(label(new Circle(1.5)) + ", " + label(new Square(2.5)));
        System.out.println(Level.HIGH);
        System.out.println(unit);
        System.out.println(twice(3));
        System.out.println(new Point(1, 2));
        System.out.println(made);
    }
}
