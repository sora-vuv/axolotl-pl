package io.javalin;

import io.javalin.config.EventConfig;
import io.javalin.config.JavalinConfig;
import io.javalin.router.JavalinDefaultRoutingApi;
import java.util.function.Consumer;

public class Javalin implements JavalinDefaultRoutingApi<Javalin> {

    public static Javalin create(Consumer<JavalinConfig> config) {
        config.accept(new JavalinConfig());
        return new Javalin();
    }

    public Javalin events(Consumer<EventConfig> listener) {
        listener.accept(new EventConfig());
        return this;
    }
}
