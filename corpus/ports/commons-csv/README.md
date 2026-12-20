# Apache Commons CSV, ported to Axolotl

A port of [Apache Commons CSV](https://github.com/apache/commons-csv), the CSV reader and writer, made from commit
`b217f58fac4bdf26507cde121ffb9cd50fd335e7` (master, 1.15.0-SNAPSHOT, 2026-10-21). Apache License 2.0: see
`LICENSE.txt` and `NOTICE.txt`, copied from that commit. Every file here is a modified version of the upstream file of
the same name or new, as listed below.

## Sources

- `src/main/axl` (12 files): `Lexer`, `Token`, `ExtendedBufferedReader`, `CSVParser` (with its Builder),
  `CSVRecord`, `CSVPrinter`, `CSVFormat` (with its Builder, the predefined formats and the `Predefined` enum),
  `QuoteMode`, `DuplicateHeaderMode`, `Constants`, `CSVException`, and `Locked`, a helper that stands in for
  `synchronized` and `finally`.
- `src/main/java`: `package-info.java`, unchanged, and new Java: `Checked` (rethrows a checked exception without
  declaring it), `Transient` (a value that is not serialized), and `CSVFormatApi`, `CSVFormatBuilderBase`,
  `CSVRecordApi` and `CSVPrinterApi`, which give Java callers what Axolotl cannot declare (arrays, varargs, `char`
  overloads, `throws` and the static `CSVFormat.Builder.create()`).

Changed for the current compiler:

- Where a string `+` met a value that may be null, `CSVFormat` and `CSVRecord.toString` write `String.valueOf(...)`,
  which keeps the output of the Java original, and the two messages of `CSVFormat.validate` about the comment marker
  write `(commentMarker ?: "")`.
- `CSVParser.Builder.get` passes `reader!!`: commons-io's `getReader()` has no nullness annotations.
- `CSVParser.parse` for a file, an input stream, a path and a URL, and `parseOpened`, declare `format: CSVFormat?`, and
  `CSVFormat.withDelimiter` declares `delimiter: Character?`: the Java original accepts null there, which the
  parameter checks of the compiler rejected.

## Tests

`src/test/java` and `src/test/resources` are the upstream tests, except what is listed below. Three files are adapted,
`upstream-tests.diff` shows how: `CSVFormat.Predefined.getFormat()` becomes the field `format`, because an Axolotl enum
has no methods of its own (CSVFormatTest, CSVFormatPredefinedTest and CSVParserTest).

Not kept:

- `CSVBenchmark.java`, which needs JMH; the upstream build does not compile it either.
- `CSV-198/optd_por_public.csv` (9 MB) and `perf/worldcitiespop.txt.gz` (34 MB), the inputs of the two tests below.

Excluded in `build.gradle.kts`, with the reason next to each:

- `perf/PerformanceTest`: not run by the upstream build either, and its input is not kept.
- `issues.JiraCsv198Test`: its input is not kept.
- `issues.JiraCsv248Test`: it reads a `CSVRecord` serialized by Commons CSV 1.6, whose values are a `String[]`; the
  port's are a `List`, since Axolotl has no arrays.

Result: 983 tests, 972 pass and 11 are skipped (`@Disabled` upstream).
