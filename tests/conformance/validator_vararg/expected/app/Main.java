package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static <T> T checkNotNull(@Nullable T value, String message) {
        Nulls.param(message, "message");
        if (value == null) {
            throw new NullPointerException(message);
        }
        return value;
    }
    public static <T> T checkNotNullWith(@Nullable T value, String message, @Nullable Object... args) {
        Nulls.param(message, "message");
        java.util.List<@Nullable Object> args$ = Nulls.varargs(Nulls.param(args, "args"));
        if (value == null) {
            throw new NullPointerException(String.format(message, Nulls.<Object>spread(args$)));
        }
        return value;
    }
    public static final class Names {
        public int plain(String name) {
            checkNotNull(name, "name == null");
            return name.length();
        }
        public int withVararg(String name) {
            checkNotNullWith(name, "%s == null", "name");
            return name.length();
        }
        public int withoutValues(String name) {
            checkNotNullWith(name, "name == null");
            return name.length();
        }
    }
}
