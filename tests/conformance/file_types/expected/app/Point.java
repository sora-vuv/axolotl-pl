package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public record Point(int x, int y) {
    /**
     * Returns a copy with {@code x} set to the given value.
     *
     * @param x the new value
     * @return the copy
     */
    public Point withX(int x) {
        return new Point(x, y);
    }
    /**
     * Returns a copy with {@code y} set to the given value.
     *
     * @param y the new value
     * @return the copy
     */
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
