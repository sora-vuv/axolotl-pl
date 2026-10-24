package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var values = new HashMap<String, @Nullable Object>();
        values.put("a", 1);
        values.put("b", null);
        System.out.println(Wild.size(values));
        System.out.println(Wild.describe(values));
        final var names = new HashMap<String, String>();
        names.put("k", "v");
        System.out.println(Wild.describe(names));
        final var maybe = new ArrayList<@Nullable String>();
        maybe.add(null);
        System.out.println(Wild.count(maybe));
        System.out.println(Wild.count(List.of(1, 2)));
        System.out.println(Wild.kinds(String.class));
        System.out.println(Wild.closedValue(new Closed<String>("c")));
    }
}
