package com.fasterxml.jackson.databind;

import java.io.File;

public class ObjectReader {

    public <T> MappingIterator<T> readValues(File source) {
        return new MappingIterator<>();
    }

    public <T> T readValue(File source) {
        return null;
    }
}
