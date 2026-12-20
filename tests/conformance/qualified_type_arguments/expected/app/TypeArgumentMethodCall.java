package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Optional;

@NullMarked public final class TypeArgumentMethodCall {
    private TypeArgumentMethodCall() {}
    public static String shown(Optional<Object> value) {
        Nulls.param(value, "value");
        return value.<String>map(v -> v.toString()).orElse("none");
    }
}
