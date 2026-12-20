package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static java.util.Objects.requireNonNull;

@NullMarked public final class Local {
    private Local() {}
    public static boolean requireNonNull(@Nullable String zip) {
        return zip != null;
    }
    public static boolean valid(String zip) {
        Nulls.param(zip, "zip");
        return requireNonNull(zip);
    }
}
