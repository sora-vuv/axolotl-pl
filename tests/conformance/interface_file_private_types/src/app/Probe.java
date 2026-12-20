package app;

import java.lang.reflect.Modifier;

/** The private types of an interface's file are not public API: no member class, and a package-private holder. */
final class Probe {
    static String describe() {
        try {
            Class<?> holder = Class.forName("app.Config$Private");
            return Config.class.getClasses().length + " " + Shape.class.getClasses().length + " " + Modifier.isPublic(holder.getModifiers());
        } catch (ClassNotFoundException e) {
            return e.toString();
        }
    }

    private Probe() {
    }
}
