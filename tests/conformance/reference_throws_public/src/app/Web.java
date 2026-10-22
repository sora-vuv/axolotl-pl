package app;

import java.util.LinkedHashMap;
import java.util.Map;

/** Routes to handlers whose method may throw, as Javalin's `Handler` does. */
public final class Web {

    public interface Handler {
        void handle(String ctx) throws Exception;
    }

    private final Map<String, Handler> routes = new LinkedHashMap<>();

    public void get(String path, Handler handler) {
        routes.put(path, handler);
    }

    /** A handler called on its own, as Javalin's `ApiBuilder` functions take one. */
    public static String once(String path, Handler handler) {
        Web web = new Web();
        web.get(path, handler);
        return web.call(path);
    }

    public String call(String path) {
        try {
            routes.get(path).handle(path);
            return "ok " + path;
        } catch (Exception e) {
            return e.getClass().getSimpleName() + " " + path;
        }
    }
}
