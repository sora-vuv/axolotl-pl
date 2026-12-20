package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Places {
    private Places() {}
    public record Point(String name) {
        /** Creates the record, checking the values of its fields. */
        public Point {
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Point withName(String name) {
            return new Point(name);
        }
    }
}
