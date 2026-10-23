package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Places {
    private Places() {}
    public record Point(String name) {
        public Point {
            Nulls.param(name, "name");
        }
        public Point withName(String name) {
            return new Point(name);
        }
    }
}
