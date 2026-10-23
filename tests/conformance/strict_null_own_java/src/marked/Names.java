package marked;

import org.jspecify.annotations.Nullable;

/** Java of the build in a @NullMarked scope: its annotations count as those of a library. */
public final class Names {
    private Names() {}

    public static String first(String text) {
        return text.split(" ")[0];
    }

    public static @Nullable String nickname(String name) {
        return name.length() > 3 ? name.substring(0, 3) : null;
    }
}
