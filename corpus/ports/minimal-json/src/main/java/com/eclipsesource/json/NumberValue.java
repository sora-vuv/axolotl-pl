package com.eclipsesource.json;

/**
 * Port support: Axolotl has no {@code float}, so the Axolotl class JsonNumber cannot override
 * {@code float asFloat()}. It extends this class instead.
 */
@SuppressWarnings("serial")
abstract class NumberValue extends JsonValue {

  NumberValue() {
  }

  @Override
  public float asFloat() {
    return Float.parseFloat(toString());
  }
}
