# Ledger, a picocli tool

A command-line tool for bookings, on picocli 4.7 and Jackson 2: three subcommands, a mixin, a custom type converter,
a version provider, `Callable<Integer>` commands, CSV and JSON files through Jackson, java.nio and virtual threads.
The picocli annotation processor checks the commands at compile time.

- `src/main/axl` (9 files) and `src/test/axl` (2 files). The one Java file, `VersionLines.java`, adapts the version
  provider, whose method returns an array.
- Null mode: lenient; `-PstrictNull` selects strict mode.
- Changed for the current compiler: `ConvertCommand.axl` writes `(output ?: "")` where it added a nullable `Path` to a
  string.
- Tests: 18, which run the commands in process, all pass.

Run it alone with `./gradlew :corpus:app-picocli-ledger`.
