package com.eclipsesource.json;

/** Port support: the {@code float} methods of {@link JsonArray}, which Axolotl cannot declare. */
public interface JsonArrayFloats {

  JsonArray add(JsonValue value);

  JsonArray set(int index, JsonValue value);

  default JsonArray add(float value) {
    return add(Json.value(value));
  }

  default JsonArray set(int index, float value) {
    return set(index, Json.value(value));
  }
}
