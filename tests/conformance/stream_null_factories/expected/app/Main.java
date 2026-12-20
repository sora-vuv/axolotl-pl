package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

@NullMarked public final class Main {
    private Main() {}
    public static void names(@Nullable String name) {
        System.out.println(Stream.of(name).map(Optional::ofNullable).toList());
        System.out.println(Stream.ofNullable(name).map(Optional::of).toList());
        System.out.println(Stream.ofNullable(name).map(List::of).toList());
        System.out.println(Stream.ofNullable(name).map(Set::of).toList());
        System.out.println(Stream.of(name).map(custom.Optional::of).toList());
        System.out.println(Optional.of("nickname").map(key -> name).isEmpty());
    }
    public static void main(String[] args) {
        names(null);
        names("Axolotl");
        Batch.sample();
        Bags.check(null);
    }
}
