package app;

import java.lang.reflect.Method;

/** The parameter names of the generated methods. */
final class Names {
    static String of() {
        try {
            Method delay = Backoff.class.getMethod("delayMillis", int.class);
            Method pick = Main.class.getMethod("pick", int.class, int.class);
            return delay.getParameters()[0].getName() + " " + pick.getParameters()[0].getName() + " " + pick.getParameters()[1].getName();
        } catch (NoSuchMethodException e) {
            return e.toString();
        }
    }

    private Names() {
    }
}
