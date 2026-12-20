package org.jboss.resteasy.reactive;

import java.net.URI;

// Stands in for Quarkus REST's class of the same name.
public abstract class RestResponse<T> {
    public static <T> RestResponse<T> ok(T entity) {
        throw new UnsupportedOperationException();
    }

    public static <T> RestResponse<T> noContent() {
        throw new UnsupportedOperationException();
    }

    public abstract T getEntity();

    public abstract static class ResponseBuilder<T> {
        public static <T> ResponseBuilder<T> created(URI location) {
            throw new UnsupportedOperationException();
        }

        public abstract ResponseBuilder<T> entity(T entity);

        public abstract RestResponse<T> build();
    }
}
