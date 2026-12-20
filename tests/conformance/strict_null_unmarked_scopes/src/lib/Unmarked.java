package lib;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.NullUnmarked;

/** A class left out of its package's @NullMarked, with a method and a nested class marked again. */
@NullUnmarked
public class Unmarked {
    public static String name(boolean present) {
        return present ? "x" : null;
    }

    @NullMarked
    public static String markedAgain() {
        return "x";
    }

    @NullMarked
    public static final class Inner {
        public static String name() {
            return "x";
        }
    }
}
