package lib.web;

/** Java code without nullness annotations that calls the functions it is given. */
public class App {
    public App on(String path, Handler handler) {
        return this;
    }

    public App listen(Listener listener) {
        listener.heard(null);
        return this;
    }

    public App notify(lib.marked.Callback callback) {
        callback.call("x");
        return this;
    }

    public App each(java.util.function.Consumer<String> action) {
        action.accept(null);
        return this;
    }
}
