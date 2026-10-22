package lib.trusted;

/** Without annotations, but trusted by the build. */
public class Router {
    public static void route(java.util.function.Consumer<String> action) {
        action.accept("x");
    }
}
