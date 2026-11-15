package app;

import org.jspecify.annotations.*;

@NullMarked public class GenericApi {
    private static int receivers;
    private static int arguments;
    private static String events = "";
    public static @Nullable GenericApi receiver(boolean present) { receivers++; return present ? new GenericApi() : null; }
    public static GenericApi instance() { return new GenericApi(); }
    public static String argument() { arguments++; return " arg "; }
    public static String counts() { return receivers + ":" + arguments; }
    public static String mark(String value) { events += value + ";"; return value; }
    public static String events() { return events; }
    public static void reset() { receivers = arguments = 0; events = ""; }
    public <R extends @Nullable Object> R id(R value) { return value; }
    public <R> @Nullable R maybeIdentity(R value) { return value; }
}
