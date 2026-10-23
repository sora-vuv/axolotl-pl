# minimal-json, ported to Axolotl

A port of [minimal-json](https://github.com/ralfstx/minimal-json), a small JSON parser and writer, made from the
`com.eclipsesource.json` module at commit `c091e6985620da04d5abcd902aafb6c9583c48ea` (master, 0.9.6-SNAPSHOT,
2021-10-28; the project is no longer maintained). MIT License: see `LICENSE`, copied from that commit. Every file here
is a modified version of the upstream file of the same name or new, as listed below.

## Sources

- `src/main/axl` (13 files): `Json`, `JsonObject` (with `Member` and its hash index), `JsonArray`, `JsonString`,
  `JsonNumber`, `JsonLiteral`, `JsonParser`, `JsonWriter` (which also does the work of PrettyPrint's private writer),
  `PrettyPrint`, `WriterConfig`, `WritingBuffer`, `Location` and `ParseException`.
- `src/main/java`: `JsonValue` and `JsonHandler`, unchanged: abstract classes with default behaviour that Java code
  extends, which Axolotl cannot declare. New Java: `Checked` (rethrows an `IOException` without declaring it),
  `NumberValue` (`float asFloat()`), `JsonStatics` (`Json.value(float)` and the varargs `Json.array(...)`), and
  `JsonArrayFloats` and `JsonObjectFloats` (the `float` overloads, as default methods).

## Tests

`src/test/java` is the upstream test tree (14 Java files), all included; Mockito is 5.20.0 instead of 1.10.19, which
fails on Java 21. Four files are adapted, `upstream-tests.diff` shows how: the five assertions that create an anonymous
subclass of a library class (`new JsonArray(array) {}`) are commented out, since an Axolotl class cannot be extended.

Excluded in `build.gradle.kts`: `JsonArray_Test.set_json_failsWithNull` and `add_json_failsWithNull`, and
`JsonObject_Test.add_failsWithNullName`. They check the library's own message ("value is null"), but the parameter
checks that the compiler generates come first and say "parameter value of JsonArray.set must not be null".

Result: 454 tests, all pass.
