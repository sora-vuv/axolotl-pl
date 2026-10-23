package money;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import axl.lang.Err;
import axl.lang.Ok;
import axl.lang.Result;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What a Java caller writes against the library. */
class JavaCallerTest {
    static String describe(String text) {
        return switch (Money.parse(text)) {
            case Ok<Money, MoneyError>(Money m) -> "ok " + m.amount() + " " + m.code();
            case Err<Money, MoneyError>(MoneyError e) -> switch (e) {
                case MoneyError.BadFormat b -> "bad format";
                case MoneyError.UnknownCurrency u -> "unknown " + u.code();
                case MoneyError.TooManyDecimals t -> "too precise";
                case MoneyError.CurrencyMismatch c -> "mismatch";
                case MoneyError.Overflow o -> "overflow";
            };
        };
    }

    @Test
    void javaSeesRecordsAndResult() {
        assertEquals("ok 12.50 EUR", describe("12.50 EUR"));
        assertEquals("unknown XYZ", describe("1 XYZ"));
        Money price = Money.parseOrThrow("19.99 EUR");
        assertEquals(1999L, price.minor());
        Result<Money, MoneyError> total = price.plus(price.times(new BigDecimal("2")));
        assertEquals(new Ok<>(Money.parseOrThrow("59.97 EUR")), total);
        List<Money> parts = price.split(2);
        assertEquals("10.00 EUR", parts.get(0).format());
        assertThrows(IllegalArgumentException.class, () -> Money.parseOrThrow("12,50"));
        assertThrows(NullPointerException.class, () -> Money.parse(null));
    }
}
