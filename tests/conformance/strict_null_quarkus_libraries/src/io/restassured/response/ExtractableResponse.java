package io.restassured.response;

// Stands in for RestAssured's interface of the same name: `path` gives null for a missing field.
public interface ExtractableResponse<R> {
    <T> T path(String path, String... arguments);
}
