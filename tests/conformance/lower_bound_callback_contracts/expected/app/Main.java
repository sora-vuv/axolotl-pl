package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Comparator;
import java.util.function.Function;
import java.util.function.Predicate;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        final var callback = CallbackApi.objectNullable();
        System.out.println(CallbackApi.nullable(callback));
        System.out.println(CallbackApi.subtype(CallbackApi.iterableNullable()));
        System.out.println(CallbackApi.identityNested(Function.identity()).getFirst() == null);
        final Function<@Nullable String, @Nullable String> identity = Function.identity();
        System.out.println(Nulls.or(CallbackApi.nullableResult(identity), () -> "identity"));
        System.out.println(CallbackApi.comparator(Comparator.nullsFirst(Comparator.naturalOrder())));
        System.out.println(CallbackApi.predicate(Predicate.isEqual("x")));
        System.out.println(CallbackApi.variable(Nulls.sure(CallbackApi.nullableCallback("spread"))));
    }
}
