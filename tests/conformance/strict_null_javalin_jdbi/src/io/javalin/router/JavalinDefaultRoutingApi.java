package io.javalin.router;

import io.javalin.http.sse.SseClient;
import io.javalin.websocket.WsConfig;
import java.util.function.Consumer;

// Kotlin compiles the interface's methods to default methods; a result of the type variable carries no annotation.
public interface JavalinDefaultRoutingApi<API extends JavalinDefaultRoutingApi<API>> {

    default API sse(String path, Consumer<SseClient> client) {
        client.accept(new SseClient());
        return null;
    }

    default API ws(String path, Consumer<WsConfig> ws) {
        ws.accept(new WsConfig());
        return null;
    }
}
