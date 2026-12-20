package tools.jackson.databind.node;

import tools.jackson.databind.JsonNode;

public class ObjectNode extends JsonNode {

    @Override
    public JsonNode get(String propertyName) {
        return null;
    }

    @Override
    public JsonNode path(String propertyName) {
        return this;
    }

    @Override
    public String asString() {
        return "";
    }
}
