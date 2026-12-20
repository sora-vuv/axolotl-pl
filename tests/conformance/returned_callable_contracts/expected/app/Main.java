package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var callback = CallbackApi.safe();
        final var alias = callback;
        System.out.println(CallbackApi.nested(alias));
        System.out.println(CallbackApi.strictConsumer(CallbackApi.strict()));
        System.out.println(CallbackApi.compareSafe(CallbackApi.text()));
        System.out.println(CallbackApi.listConsumer(CallbackApi.list()));
    }
}
