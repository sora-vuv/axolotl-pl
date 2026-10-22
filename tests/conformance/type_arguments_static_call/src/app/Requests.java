package app;

// A library class with static factories named in capitals, as Micronaut's HttpRequest.GET is.
public class Requests<B> {
    private final String uri;

    private Requests(String uri) {
        this.uri = uri;
    }

    public static <T> Requests<T> GET(String uri) {
        return new Requests<>(uri);
    }

    public static <T> String PATH(String uri) {
        return uri;
    }

    public String uri() {
        return uri;
    }

    // A nested generic class, which `Requests.Builder<String>("/")` creates.
    public static class Builder<T> {
        public Builder(String uri) {}
    }
}
