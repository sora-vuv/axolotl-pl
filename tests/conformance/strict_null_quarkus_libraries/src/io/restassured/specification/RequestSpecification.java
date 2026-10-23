package io.restassured.specification;

// Stands in for RestAssured's interface of the same name.
public interface RequestSpecification extends RequestSender {
    RequestSpecification contentType(String contentType);

    RequestSpecification body(Object body);

    RequestSpecification when();
}
