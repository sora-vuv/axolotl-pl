package custom;

import org.jspecify.annotations.Nullable;

public final class Optional {
    public static String of(@Nullable String s) {
        return s == null ? "absent" : s;
    }
}
