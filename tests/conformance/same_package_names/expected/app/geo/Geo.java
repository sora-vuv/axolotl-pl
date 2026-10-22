package app.geo;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Geo {
    private Geo() {}
    public record Point(int x, int y) {}
}
