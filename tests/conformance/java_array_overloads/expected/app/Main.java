package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static String strings(Claims claims, List<String> names) {
        Nulls.param(claims, "claims");
        Nulls.param(names, "names");
        return claims.claim("s", names.toArray(new String[0]));
    }
    public static void main(String[] args) {
        final var claims = new Claims();
        System.out.println(claims.claim("a", List.of("x", "y").toArray(new String[0])));
        System.out.println(claims.claim("b", List.of(1, 2, 3).toArray(new Integer[0])));
        System.out.println(claims.claim("c", List.of(1L).toArray(new Long[0])));
        final List<Long> ids = List.of(4L, 5L);
        System.out.println(claims.claim("d", ids.toArray(new Long[0])));
        final var numbers = new ArrayList<Integer>();
        numbers.add(7);
        System.out.println(claims.claim("e", numbers.toArray(new Integer[0])));
        System.out.println(strings(claims, List.of("p")));
        System.out.println(Claims.of(List.of(1.5, 2.5).toArray(new Double[0])));
        System.out.println(Claims.of(List.of(true).toArray(new Boolean[0])));
    }
}
