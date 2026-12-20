package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.stream.Stream;

@NullMarked public final class Bags {
    private Bags() {}
    public static void check(@Nullable String name) {
        System.out.println(Bag.of(name).size());
        System.out.println(Stream.of(name).map(Bag::of).toList().size());
        System.out.println(Bag.of(name).contains(name));
    }
}
