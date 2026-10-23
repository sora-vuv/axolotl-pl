package app;

import java.util.Map;

/** As protoc generates a message with `map<string, string> tags`. */
public final class Book implements com.google.protobuf.MessageOrBuilder {
    private final Map<String, String> tags = Map.of("award", "Hugo");

    public String getTagsOrDefault(String key, /* nullable */ String defaultValue) {
        return tags.getOrDefault(key, defaultValue);
    }

    public String getTagsOrThrow(String key) {
        return tags.get(key);
    }
}
