package app.geo;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Geo {
    private Geo() {}
    public record Point(int x, int y) {
        public Point withX(int x) {
            return new Point(x, y);
        }
        public Point withY(int y) {
            return new Point(x, y);
        }
    }
}
