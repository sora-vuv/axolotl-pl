package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Optional;
import java.util.stream.Stream;

@NullMarked public final class Main {
    private Main() {}
    public static void printSizes(@Nullable String name) {
        final var $t1 = Nulls.map(Box.ofNullable(name).get(), $n1 -> $n1.length());
        System.out.println(Nulls.or($t1, -1));
        System.out.println(Box.ofNullable("abc").get().length());
        System.out.println(Optional.<String>ofNullable(name).orElse("unknown").length());
        System.out.println(Stream.<String>ofNullable(name).map(it -> it.length()).toList());
    }
    public static void main(String[] args) {
        printSizes(null);
        printSizes("Ada");
    }
}
