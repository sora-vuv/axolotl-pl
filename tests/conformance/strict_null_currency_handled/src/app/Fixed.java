package app;

import java.text.DecimalFormat;
import java.util.Currency;
import org.jspecify.annotations.NonNull;

public final class Fixed extends DecimalFormat {
    @Override
    public @NonNull Currency getCurrency() {
        return Currency.getInstance("GBP");
    }
}
