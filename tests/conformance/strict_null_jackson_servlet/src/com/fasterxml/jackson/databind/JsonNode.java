package com.fasterxml.jackson.databind;

public abstract class JsonNode {

    public JsonNode get(String fieldName) {
        return null;
    }

    public abstract JsonNode path(String fieldName);

    public abstract String asText();
}
