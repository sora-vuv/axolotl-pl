# Apache Commons CLI, ported to Axolotl

A port of [Apache Commons CLI](https://github.com/apache/commons-cli), the command-line parsing library, made from
commit `03ff1171f35a45721131c4c7ef65973a796f8d6a` (master, 2026-10-21). Apache License 2.0: see `LICENSE.txt` and
`NOTICE.txt`, copied from that commit. Every file here is a modified version of the upstream file of the same name or
new, as listed below.

## Sources

- `src/main/axl`: the 8 central classes in Axolotl: `Option` (with its Builder), `OptionGroup`, `Options`,
  `CommandLine` (with its Builder), `DefaultParser` (with its Builder and `NonOptionAction`), `HelpFormatter` (with its
  Builder and `OptionComparator`), `TypeHandler` and `Util`.
- `src/main/java`: the rest of the library, unchanged, except `PatternOptionBuilder.java`, which writes
  `Converter<?, ?>` where the original has `Converter<?, ? extends Throwable>` (Axolotl has no bounded wildcards).
  New Java for what Axolotl cannot declare: `OptionArrays`, `OptionGroupApi`, `CommandLineApi` and `DefaultParserApi`
  (arrays, varargs and `throws` as default methods of interfaces the Axolotl classes implement) and `JavaArrays`.

Changed for the current compiler, where a string `+` met a value that may be null or strict null mode met an
unannotated Java result: `CommandLine.getOptionObject` writes `String.valueOf(...)` around the option name and the
exception message, which keeps the output of the Java original, and `DefaultParser` writes `names.nextElement()!!`
(the keys of a `Properties` are never null).

## Tests

`src/test/java` and `src/test/resources` are the upstream tests (51 Java files), all included. Two files are adapted,
`upstream-tests.diff` shows how:

- `TypeHandlerTest`: `Converter<?, ? extends Throwable>` becomes `Converter<?, ?>` (no bounded wildcards).
- `OptionTest`: the two nested subclasses of `Option` and the three tests that use them (`testClear`, `testClone`,
  `testSubclass`) are removed, since an Axolotl class cannot be extended.

Excluded in `build.gradle.kts`, with the reason next to each:

- `HelpFormatterTest.testRenderSince` and `testRenderWrappedTextSingleLine`: the Mockito stubs throw an `IOException`
  from methods that cannot declare it.
- `OptionTest.testSerialization`: the converter lambda of an `Option` would have to be `transient`.

Result: 988 tests, 927 pass and 61 are skipped (`@Disabled` upstream).
