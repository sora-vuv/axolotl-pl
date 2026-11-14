package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.math.BigDecimal;

@NullMarked public final class NarrowingOr {
    private NarrowingOr() {}
    public static boolean negative(Result<BigDecimal, String> price) {
        Nulls.param(price, "price");
        if (price instanceof Err(var price$1) || Attempts.unwrap(price).signum() < 0) {
            return true;
        }
        return false;
    }
}
