package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Optional;

@NullMarked public final class Main {
    private Main() {}
    public static @Nullable String nickname(String name) {
        Nulls.param(name, "name");
        return (name.isEmpty() ? null : name.trim());
    }
    public static int label(String name) {
        Nulls.param(name, "name");
        return Optional.of(name).map(it -> nickname(it)).orElse("anonymous").length();
    }
    public static String chained(@Nullable String name) {
        final var selected = Optional.ofNullable(name).map(Main::nickname);
        return selected.map(it -> it.toUpperCase()).orElse("nobody");
    }
    public static @Nullable List<@Nullable String> entries(String name) {
        Nulls.param(name, "name");
        return (name.isEmpty() ? null : List.of(name));
    }
    public static int count(String name) {
        Nulls.param(name, "name");
        return Optional.of(name).map(it -> entries(it)).orElse(List.of()).size();
    }
    public static void main(String[] args) {
        System.out.println(label(""));
        System.out.println(label(" Ana "));
        System.out.println(chained(null));
        System.out.println(chained(""));
        System.out.println(chained(" Ana "));
        System.out.println(count(""));
        System.out.println(count("Ana"));
    }
}
