package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import core.Stock;
import core.Stock.Entry;

@NullMarked public final class Main {
    private Main() {}
    public static String show(Result<Stock<@Nullable String, String>, String> r) {
        Nulls.param(r, "r");
        switch (r) {
            case Ok(var r$1) -> {
                final var stock$e2 = r$1;
                switch (stock$e2) {
                    case Entry(var stock$3, var stock$4, var stock$5) -> {
                        final var label = Nulls.or(Nulls.map(stock$4, $n1 -> $n1.trim()), () -> "missing");
                        final var note = (stock$5 != null ? stock$5.trim() : "-");
                        return stock$3.trim() + " " + label + " " + note;
                    }
                }
            }
            case Err(var r$6) -> {
                return r$6;
            }
        }
    }
    public static void main(String[] args) {
        System.out.println(show(new Ok<>(new Entry<String, @Nullable String>(" A ", null, null))));
        System.out.println(show(new Ok<>(new Entry<String, @Nullable String>(" B ", " rice ", " sale "))));
        System.out.println(show(new Err<>("no stock")));
    }
}
