package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var callback = java.util.Objects.requireNonNull(CallbackApi.nullable("direct"));
        final var alias = callback;
        System.out.println(CallbackApi.take(alias));
        final var instance = new CallbackApi(Nulls.sure(CallbackApi.nullable("member")));
        System.out.println(instance.member());
        System.out.println(new CallbackApi.Child().member());
        System.out.println(CallbackApi.spread(Nulls.sure(CallbackApi.nullable("spread"))));
        final @Nullable String input = null;
        System.out.println(CallbackApi.generic(Nulls.sure(CallbackApi.nullable(input))) == null);
        System.out.println(CallbackApi.nn("nonnull"));
        System.out.println(CallbackApi.MethodApi.take(alias));
    }
}
