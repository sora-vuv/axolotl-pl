package io.restassured.response;

// Stands in for RestAssured's interface of the same name.
public interface Validatable<T, R> {
    T then();
}
