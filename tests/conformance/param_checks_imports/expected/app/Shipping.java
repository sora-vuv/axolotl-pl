package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import static app.Checks.check;
import static app.Checks.equals;
import static app.ZipCodes.check;
import static app.Checks.accepts;
import static app.ZipCodes.accepts;
import static java.util.Objects.requireNonNull;
import static app.ZipCodes.requireNonNull;
import static app.Validation.verify;
import static app.ZipCodes.verify;

@NullMarked public final class Shipping {
    private Shipping() {}
    public static boolean valid(String zip) {
        Nulls.param(zip, "zip");
        return check(zip);
    }
    public static boolean throughField(String zip) {
        Nulls.param(zip, "zip");
        return accepts(zip);
    }
    public static boolean mixed(String zip) {
        Nulls.param(zip, "zip");
        return verify(zip);
    }
    public static boolean hidden(String zip) {
        Nulls.param(zip, "zip");
        return requireNonNull(zip);
    }
    public static String qualified(String zip) {
        return java.util.Objects.requireNonNull(zip, "explicit");
    }
    public static final class Parcel {
        public final boolean valid;
        public Parcel(String zip) {
            Nulls.param(zip, "zip");
            this.valid = check(zip);
        }
        public boolean same(String text) {
            Nulls.param(text, "text");
            return equals(text);
        }
    }
}
