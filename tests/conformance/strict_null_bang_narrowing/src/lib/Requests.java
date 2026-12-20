package lib;

import java.util.function.Consumer;

/** Java code without nullness annotations that calls the functions it is given. */
public class Requests {
    public static void send(Consumer<String> response) {
        response.accept("ok");
    }

    public static String header(String name) {
        return name;
    }
}
