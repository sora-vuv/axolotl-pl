package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public record Point(int x, int y) {
    public Point withX(int x) {
        return new Point(x, y);
    }
    public Point withY(int y) {
        return new Point(x, y);
    }
    public static final Point origin = new Point(0, 0);
    public static Point add(Point a, Point b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        return new Point(a.x() + b.x(), a.y() + b.y());
    }
}
