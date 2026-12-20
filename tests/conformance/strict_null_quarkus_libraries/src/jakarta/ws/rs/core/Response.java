package jakarta.ws.rs.core;

// Stands in for JAX-RS's class of the same name.
public abstract class Response {
    public static ResponseBuilder status(int status) {
        throw new UnsupportedOperationException();
    }

    public static ResponseBuilder ok(Object entity) {
        throw new UnsupportedOperationException();
    }

    public abstract Object getEntity();

    public abstract static class ResponseBuilder {
        public abstract Response build();

        public abstract ResponseBuilder entity(Object entity);
    }
}
