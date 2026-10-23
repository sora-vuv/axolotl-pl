# java-diff-utils, ported to Axolotl

A port of [java-diff-utils](https://github.com/java-diff-utils/java-diff-utils), the diff and patch library, made from
the `java-diff-utils` module at commit `07a374624840a238e0c4e97dc94a30e0ac92ce28` (master, 2026-10-18). Apache License
2.0: see `LICENSE`, copied from that commit (the project has no NOTICE file). Every file here is a modified version of
the upstream file of the same name or new, as listed below.

## Sources

- `src/main/axl` (29 files): the algorithm package (`MyersDiff`, `MyersDiffWithLinearSpace`, `PathNode`, `Change`,
  the factory and listener interfaces), the patch package (`Patch`, `Chunk`, `AbstractDelta` and its four deltas,
  `DeltaType`, `VerifyChunk`, `PatchFailedException`), `DiffUtils`, `UnifiedDiffUtils`, the text package
  (`DiffRowGenerator`, `DiffRow`, `StringUtils`, `DeltaMergeUtils`, `InlineDeltaMergeInfo`) and the unifieddiff
  package (`UnifiedDiffReader`, `UnifiedDiffWriter`, `UnifiedDiff`, `UnifiedDiffFile`, `UnifiedDiffParserException`).
- `src/main/java`: upstream Java that Axolotl cannot write: `DiffException` (extended), `ConflictOutput` (its method
  declares `throws`) and `package-info.java`, unchanged, and `InternalUnifiedDiffReader` (overrides
  `BufferedReader.readLine`), moved out of `UnifiedDiffReader.java`. New Java: `Checked` (rethrows a checked
  exception), `PatchApi` and `UnifiedDiffApi` (default methods with the original `throws` clauses).

Changed for the current compiler: `UnifiedDiffReader` writes `tailTxt += (nextLine() ?: "")`, since a value that
may be null cannot be added to a string.

## Tests

`src/test/java` and `src/test/resources` are the upstream tests (22 Java files), all included. Eight files are adapted,
`upstream-tests.diff` shows how:

- `DiffUtils.patch(a, p)` becomes `p.applyTo(a)` in the six files that catch `PatchFailedException` around it: the
  static `DiffUtils.patch` cannot declare `throws`, while `Patch.applyTo` keeps it through `PatchApi`.
- `ChunkConstructorTest`: the arrays passed to `Chunk` are wrapped in `Arrays.asList` (no array parameters).
- `UnifiedDiffReaderTest`: `parseFileNames` gives a `List<String>` instead of a `String[]`.

The tests read files from `target/test-classes` (Maven's layout); `build.gradle.kts` copies the test resources there.

Excluded: `UnifiedDiffReaderTest.testParseIssue107BazelDiff`, whose 2 MB input
(`01-bazel-strip-unused.patch_issue107.diff`) is not kept in the corpus.

Result: 167 tests, 164 pass and 3 are skipped (`@Disabled` upstream).
