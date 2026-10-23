package com.eclipsesource.json;

/** Port support: the {@code float} methods of {@link JsonObject}, which Axolotl cannot declare. */
public interface JsonObjectFloats {

  JsonObject add(String name, JsonValue value);

  JsonObject set(String name, JsonValue value);

  JsonValue get(String name);

  default JsonObject add(String name, float value) {
    return add(name, Json.value(value));
  }

  default JsonObject set(String name, float value) {
    return set(name, Json.value(value));
  }

  default float getFloat(String name, float defaultValue) {
    JsonValue value = get(name);
    return value != null ? value.asFloat() : defaultValue;
  }
}
