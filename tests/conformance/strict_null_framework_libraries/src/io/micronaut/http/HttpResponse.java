package io.micronaut.http;

public interface HttpResponse<B> {

    static <T> MutableHttpResponse<T> ok(T body) {
        return new MutableHttpResponse<>();
    }

    static <T> MutableHttpResponse<T> created(T body) {
        return new MutableHttpResponse<>();
    }

    static <T> MutableHttpResponse<T> status(int status, String reason) {
        return new MutableHttpResponse<>();
    }

    B body();

    String header(String name);
}
