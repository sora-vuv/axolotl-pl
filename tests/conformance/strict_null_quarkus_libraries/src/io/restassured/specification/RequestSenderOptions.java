package io.restassured.specification;

// Stands in for RestAssured's interface of the same name.
public interface RequestSenderOptions<R> {
    R get(String path, Object... pathParams);

    R post(String path, Object... pathParams);
}
