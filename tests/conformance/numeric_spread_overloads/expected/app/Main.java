package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static String price(float amount, Object... tags) {
        List<Object> tags$ = Nulls.varargs(tags, "tags");
        return "float " + Math.round(amount) + " " + tags$.size();
    }
    public static String price(int amount, String... tags) {
        List<String> tags$ = Nulls.varargs(tags, "tags");
        return "int " + amount + " " + tags$.size();
    }
    public static String reverse(int amount, String... tags) {
        List<String> tags$ = Nulls.varargs(tags, "tags");
        return "int " + amount + " " + tags$.size();
    }
    public static String reverse(float amount, Object... tags) {
        List<Object> tags$ = Nulls.varargs(tags, "tags");
        return "float " + Math.round(amount) + " " + tags$.size();
    }
    public static void main(String[] args) {
        final List<String> names = List.of("invoice");
        final List<String> none = List.of();
        final List<Object> objects = List.of("invoice");
        final int n = 16_777_217;
        System.out.println(price(n, "invoice"));
        System.out.println(price(n, Nulls.<String>spread(names)));
        System.out.println(price(-16_777_217, Nulls.<String>spread(none)));
        System.out.println(reverse(n, Nulls.<String>spread(names)));
        System.out.println(reverse(n, Nulls.<Object>spread(objects)));
        System.out.println(Prices.write(16_777_217, Nulls.<CharSequence>spread(names)));
        System.out.println(Prices.write(n, Nulls.<CharSequence>spread(List.of("invoice"))));
        System.out.println(Prices.write(16_777_217L, Nulls.<Object>spread(names)));
        System.out.println(Prices.reverse(16_777_217L, Nulls.<Object>spread(names)));
        System.out.println(Prices.reverse(16_777_217, Nulls.<Object>spread(objects)));
        System.out.println(Prices.boxed(16_777_217, Nulls.<Object>spread(names)));
        System.out.println(Prices.wide("id", 9_007_199_254_740_993L, Nulls.<String>spread(names)));
    }
}
