package tools.jackson.databind;

import java.util.Collection;
import java.util.List;

public abstract class JsonNode {

    public JsonNode get(String propertyName) {
        return null;
    }

    public abstract JsonNode path(String propertyName);

    public abstract String asString();

    public String asText() {
        return asString();
    }

    public String stringValue() {
        return null;
    }

    public Collection<JsonNode> values() {
        return List.of();
    }
}
