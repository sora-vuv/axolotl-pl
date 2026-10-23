package com.fasterxml.jackson.databind;

public class ObjectMapper {

    public ObjectReader readerFor(Class<?> type) {
        return new ObjectReader();
    }
}
