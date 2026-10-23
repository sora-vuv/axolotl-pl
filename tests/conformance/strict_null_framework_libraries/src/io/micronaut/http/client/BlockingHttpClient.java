package io.micronaut.http.client;

import io.micronaut.http.HttpResponse;

public interface BlockingHttpClient {

    <O> HttpResponse<O> exchange(String uri, Class<O> bodyType);

    <O> O retrieve(String uri, Class<O> bodyType);
}
