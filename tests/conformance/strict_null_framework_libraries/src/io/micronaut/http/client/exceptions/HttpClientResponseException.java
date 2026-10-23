package io.micronaut.http.client.exceptions;

import io.micronaut.http.HttpResponse;

public class HttpClientResponseException extends RuntimeException {

    public HttpResponse<?> getResponse() {
        return null;
    }
}
