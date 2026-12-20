# Performance measurements

## Nested data class checks

Compare allocation per record with the earlier inline check construction.
Both benchmarks reuse the input collections and return the new record.

```sh
./gradlew :benchmarks:jmh -PjmhInclude=IdiomsBenchmark.nestedChecks -PjmhArgs="-prof gc"
```

Read `gc.alloc.rate.norm` in bytes per operation. Both versions validate the
same list of rows and the same map of lists. The Axolotl version uses the
compiler from this checkout.

## Edit and compile

`edit_loop.py` measures normal Gradle edit/compile latency against the current checkout. It copies the commons-cli port's main Axolotl and Java sources into a standalone scratch project; it never edits the corpus. Python 3.9+ and JDK 21 are required. From the checkout:

```sh
python3 benchmarks/edit_loop.py
```

Before sampling, it publishes the five required Axolotl modules and the Gradle plugin marker into this checkout's `build/test-repo`. The scratch build resolves Axolotl exclusively from that file repository, with the version read from the root build. Other dependencies use the usual Gradle plugin portal/Maven Central. Publication is outside the timed samples. To reuse already-published artifacts:

```sh
python3 benchmarks/edit_loop.py --skip-publish --repetitions 4 --warmups 2
```

`--skip-publish` checks that artifacts exist; it does not prove they were built from the current revision. Results include their hashes, the checkout revision and dirty paths. Publish again when comparing compiler changes.

The default launcher is the checkout's `gradlew` (`gradlew.bat` on Windows), with the caller's environment and Gradle/JDK configuration. Use `--gradle /absolute/path/to/launcher` for a different Gradle executable or an environment-specific wrapper. Metadata labels the host-reported logical CPU count separately from a best-effort Linux cgroup v2 `cpu.max` value; it does not claim an effective container core count. The captured `--version` output records the launcher/daemon JVM selection; `JAVA_HOME` alone may differ from the JVM a wrapper selects. No JDK or proxy configuration is installed by this script.

Each case has two warmups and four measured repetitions by default:

- **Clean:** `clean compileJava`, with the build cache disabled so compilation actually runs.
- **Unchanged:** `compileJava` without editing, retaining task outcomes such as `UP-TO-DATE`.
- **Body edit:** alternate punctuation in an `Option.Builder.get()` exception message, preserving declarations.
- **Declaration edit:** alternate the name of an added public function in `Option.axl`.

Edited warmups always change source and must execute both `generateAxl` and `compileJava`; an unchanged warmup cannot accidentally stand in for compiler warming. Sources return to baseline between cases and are restored in `finally`, including after a failed command or interruption. The final generated/class files describe the last sample; the scratch source is restored. All normal strict null, Error Prone and NullAway checks stay enabled. Each measured command explicitly enables configuration cache, disables build cache and parallel execution, and limits the scratch build to two workers, overriding user-home Gradle property defaults. Clean and edited runs must execute both tasks; unchanged runs must report both UP-TO-DATE, otherwise the harness fails with the retained log. No test suite or JMH benchmark runs.

Results go to a new directory under `benchmarks/build/edit-loop-*`. `--output PATH` accepts only a nonexistent or empty directory. Existing results are never cleared or overwritten. Each run retains:

- `RESULTS.md`: wall and task medians, task outcomes (including UP-TO-DATE), source mix and interpretation caveat.
- `results.json`: runtime/revision/artifact metadata, exact commands, warmups and samples, task results, configuration-cache reuse, translation counts, generated Java/class hashes, and separate content/mtime diffs.
- `logs/` and `profiles/`: raw command output and copied Gradle HTML profiles with their assets.
- `project/`: the standalone build and restored source for inspection.

Grouped cases can drift as compiler workers/JIT warm or other machine activity changes. A lower declaration-edit median does not establish that declaration edits are cheaper. Wall time includes launcher/client overhead; Gradle task timings isolate translation and compilation. Compare repeated runs on an otherwise idle machine and retain individual samples. The harness provides evidence, not a pass/fail performance threshold. Failed runs retain partial results and identify their log; the per-command timeout defaults to 600 seconds.

Lightweight tests use a fake launcher and start neither Gradle nor a JVM:

```sh
python3 -m unittest discover -s benchmarks -p 'test_edit_loop.py'
```

The separate CPU/runtime JMH benchmarks remain available through `./gradlew :benchmarks:jmh`; see [the performance notes](../docs/perf.md) and `benchmarks/build.gradle.kts` for their options.
