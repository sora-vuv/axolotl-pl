package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Validation {
    private Validation() {}
    public static <T> T verify(@Nullable T value) {
        return Nulls.or(value, () -> { throw new IllegalArgumentException("missing"); });
    }
}
