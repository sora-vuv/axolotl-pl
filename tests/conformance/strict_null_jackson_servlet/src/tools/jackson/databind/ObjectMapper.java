package tools.jackson.databind;

import tools.jackson.databind.type.TypeFactory;

public class ObjectMapper {

    public TypeFactory getTypeFactory() {
        return new TypeFactory();
    }

    public String writeValueAsString(Object value) {
        return "";
    }

    public <T> T readValue(String content, Class<T> valueType) {
        return null;
    }

    public JsonNode readTree(String content) {
        return null;
    }
}
