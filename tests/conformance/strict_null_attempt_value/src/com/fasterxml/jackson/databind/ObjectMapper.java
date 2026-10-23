package com.fasterxml.jackson.databind;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import java.io.IOException;

public class ObjectMapper {

    public <T> T readValue(String content, Class<T> type) throws JsonProcessingException {
        return null;
    }

    public JsonNode readTree(String content) throws JsonProcessingException {
        return null;
    }

    public JsonParser createParser(String content) throws IOException {
        return null;
    }
}
