package com.fasterxml.jackson.databind;

public abstract class JsonNode {

    public abstract JsonNode path(String propertyName);

    public String asText(String defaultValue) {
        return defaultValue;
    }

    public String asString(String defaultValue) {
        return defaultValue;
    }
}
