package app.other;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.Controller;

@NullMarked public final class Calls {
    private Calls() {}
    public static void direct(Controller controller) {
        Nulls.param(controller, "controller");
        try {
            controller.read("x");
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("failed: " + e.getClass().getSimpleName());
        }
        controller.plain("direct");
    }
}
