package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Currency;
import java.util.Locale;
import java.util.function.Function;

@NullMarked public final class Main {
    private Main() {}
    public static Currency byCode(String code) {
        Nulls.param(code, "code");
        return Currency.getInstance(code);
    }
    public static Function<String, Currency> lookup() {
        return Currency::getInstance;
    }
    public static String byCountry(Locale locale) {
        Nulls.param(locale, "locale");
        final var currency = Currency.getInstance(locale);
        return Nulls.or(Nulls.map(currency, $n1 -> $n1.getCurrencyCode()), () -> "none");
    }
    public static String fromNumber(NumberFormat format) {
        Nulls.param(format, "format");
        return Nulls.or(Nulls.map(format.getCurrency(), $n1 -> $n1.getCurrencyCode()), () -> "none");
    }
    public static void main(String[] args) {
        System.out.println(byCode("USD").getCurrencyCode());
        System.out.println(Nulls.present(Nulls.or(Nulls.map(lookup().apply("EUR"), $n1 -> $n1.getCurrencyCode()), () -> "none")).value());
        System.out.println(byCountry(Locale.US));
        System.out.println(byCountry(Locale.of("", "AQ")));
        final var symbols = new DecimalFormatSymbols(Locale.US);
        symbols.setInternationalCurrencySymbol("ZZZ");
        System.out.println(Nulls.present(Nulls.or(Nulls.map(symbols.getCurrency(), $n2 -> $n2.getCurrencyCode()), () -> "none")).value());
        final var format = new DecimalFormat("0.00", symbols);
        System.out.println(Nulls.present(Nulls.or(Nulls.map(format.getCurrency(), $n3 -> $n3.getCurrencyCode()), () -> "none")).value());
        System.out.println(fromNumber(format));
        format.setCurrency(byCode("JPY"));
        System.out.println(fromNumber(format));
        System.out.println(new Fixed().getCurrency().getCurrencyCode());
    }
}
