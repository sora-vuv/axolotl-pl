package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static java.util.Objects.requireNonNull;

@NullMarked public final class Gate extends Base {
    public final boolean accepted;
    public Gate(String zip) {
        Nulls.param(zip, "zip");
        this.accepted = requireNonNull(zip);
    }
    public boolean valid(String text) {
        Nulls.param(text, "text");
        return requireNonNull(text);
    }
}
