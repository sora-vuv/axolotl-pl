package io.restassured.response;

import org.hamcrest.Matcher;

// Stands in for RestAssured's interface of the same name.
public interface ValidatableResponseOptions<T, R> {
    T statusCode(int expected);

    T body(String path, Matcher<?> matcher, Object... more);

    ExtractableResponse<R> extract();
}
