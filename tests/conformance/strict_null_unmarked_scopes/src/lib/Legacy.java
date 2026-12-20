package lib;

import org.jspecify.annotations.NullUnmarked;

/** In a @NullMarked package; one method is left out of it with @NullUnmarked. */
public class Legacy {
    @NullUnmarked
    public static String name(boolean present) {
        return present ? "x" : null;
    }

    public static String marked() {
        return "x";
    }
}
