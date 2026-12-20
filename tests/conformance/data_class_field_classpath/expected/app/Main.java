package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Optional;
import lib.Records.View;
import static lib.Records.view;
import static lib.Records.views;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final View a = view("1");
        System.out.println(a.tags());
        final var b = view("2");
        System.out.println(b.id());
        System.out.println(Nulls.stream(views()).map(Nulls.nonNull(it -> it.id())).toList());
        Optional.of("3").map(t -> view(t)).ifPresent(v -> System.out.println(v.tags()));
    }
}
