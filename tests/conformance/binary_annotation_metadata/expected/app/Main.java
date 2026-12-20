package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.function.Function;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var callback = CallbackApi.safe();
        final var alias = callback;
        System.out.println(CallbackApi.take(alias));
        System.out.println(Nulls.or(CallbackApi.takeNullable(Nulls.sure(CallbackApi.maybe())), () -> "fallback"));
        System.out.println(CallbackApi.take(CallbackApi.safe()));
        final Function<@Nullable String, @Nullable String> nullable = CallbackApi.nullResult();
        System.out.println(CallbackApi.takeNullable(nullable) == null);
    }
}
