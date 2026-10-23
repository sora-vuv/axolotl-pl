package io.restassured;

import io.restassured.specification.RequestSender;
import io.restassured.specification.RequestSpecification;

// Stands in for RestAssured's class of the same name.
public class RestAssured {
    public static RequestSpecification given() {
        throw new UnsupportedOperationException();
    }

    public static RequestSender when() {
        throw new UnsupportedOperationException();
    }
}
