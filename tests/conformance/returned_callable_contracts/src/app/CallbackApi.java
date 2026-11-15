package app;

import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.*;

@NullMarked public class CallbackApi {
    public static Function<@Nullable String,Function<@Nullable String,String>> safe() { return ignored -> value -> "ok"; }
    public static Function<@Nullable String,Function<String,String>> strict() { return ignored -> String::trim; }
    public static Function<@Nullable String,String> text() { return ignored -> "seed"; }
    public static Function<@Nullable String,List<Function<String,String>>> list() { return ignored -> List.of(String::trim); }
    public static String nested(Function<@Nullable String,? extends Function<? super @Nullable String,String>> factory) { return factory.apply(null).apply(null); }
    public static String strictConsumer(Function<@Nullable String,? extends Function<? super String,String>> factory) { return factory.apply(null).apply("ok"); }
    public static int compareSafe(Function<@Nullable String,? extends Comparable<? super String>> factory) { return factory.apply(null).compareTo("seed"); }
    public static String listConsumer(Function<@Nullable String,? extends List<? extends Function<? super String,String>>> factory) { return factory.apply(null).get(0).apply("ok"); }
}
