# Performance

## Cost of `?:` and `?.`

`a ?: b` expands to `Nulls.or(a, () -> b)` and `a?.m()` to `Nulls.map(a, $n1 -> $n1.m())`.
The benchmark in `benchmarks/` compares them with the hand-written checks
`a != null ? a : b` and `a == null ? null : a.m()`.

Run it with `./gradlew :benchmarks:jmh`.

OpenJDK 21.0.12, Linux x86_64, 4 cores; 2 forks, 5 warmup and 5 measurement iterations of 1 s.

| Benchmark        | Input   | ns/op         |
|------------------|---------|---------------|
| `?:` via `Nulls` | present | 0.675 +/- 0.059 |
| `?:` manual      | present | 0.664 +/- 0.030 |
| `?:` via `Nulls` | absent  | 0.648 +/- 0.032 |
| `?:` manual      | absent  | 0.680 +/- 0.084 |
| `?.` via `Nulls` | present | 1.010 +/- 0.141 |
| `?.` manual      | present | 1.039 +/- 0.108 |
| `?.` via `Nulls` | absent  | 0.460 +/- 0.045 |
| `?.` manual      | absent  | 0.458 +/- 0.050 |

The differences are below 2% and inside the error margin: once C2 has compiled the call site
the helper and the lambda are inlined completely.

## CPU-bound programs

Five programs are written twice in `benchmarks/`: idiomatically in Axolotl (`src/jmh/axl`, translated by the task
`translateBenchmarks`) and as a Java developer writes them by hand (`src/jmh/java/.../handwritten`). Both sides run the
same algorithm on the same input, and the benchmark checks that their results are equal. Run them with
`./gradlew :benchmarks:jmh -PjmhInclude=ProgramsBenchmark` (`-PjmhArgs="-f 1 -wi 3 -i 3"` for a short run).

The following tables record round 58, before the direct primitive mapping described below. OpenJDK 21, 4 shared
cores; 3 forks, 5 warmup and 5 measurement iterations of 1 s; microseconds per operation, error about 5 %, up to 10 %
on the noisiest rows. "Before" is the compiler before round 58.

| Program | Java | Axolotl before | Axolotl | Gap |
|---|---|---|---|---|
| n-body, 20,000 steps | 1778 (`Body[]`), 1900 (`List<Body>`) | 1815 | 1713 | none: the generated Java is the hand-written code |
| binary-trees, depth 14 | 11554 | 11640 | 11339 | none |
| fannkuch-redux, n = 9 | 26391 (`int[]`), 32830 (`IntBuffer`) | 33450 | 31409 | 19 to 27 % against `int[]`, none against the same `IntBuffer`: Axolotl has no arrays |
| word frequency, 100,000 words, `Map<String, Int>` | 10866 (stream), 8865 (loop) | 10485 | 10073 | none against the same stream; a pipe is about 15 % slower than a loop, since it builds a `List` between stages |
| parser loop, `when` on characters, `Result` | 3265 | 3251 | 3166 | none |

Single constructs (`IdiomsBenchmark`):

| Construct | Java | Axolotl before | Axolotl | Gap |
|---|---|---|---|---|
| `xs \|> map { it * 2 } \|> sum`, `Int` | 469 | 973 | 585 | 25 %: `map` boxes each element before the sum |
| `xs \|> sum`, `Double` | 440 to 482 | 716 | 449 | none |
| `m.get(k) == 3` | 2158 | 2778 | 2238 | within the error |
| `xs \|> filter { ... } \|> first`, 1000 lists of six | 48 | 95 | 91 | about 45 ns a call: `first` keeps a null first element, which `findFirst` throws on |
| `attempt` and `try` in a loop | 11.4 | 12.6 | 11.5 | none |

Loops, `when`, `try`, `use`, `?:` and `?.`, `late`, data classes and counting loops generate the Java a developer
writes; the parameter checks of data class constructors showed no cost in binary-trees.

## Checking nested collections

A public data class with a field of type `List<List<String>>` checks the rows and
their strings every time it is constructed, including when a wither creates a
copy. Each record class shares the description of those checks across instances.
The checks still read the current contents. A field of type `List<String>`
continues to use the direct element check.

Measure the allocation per record with JMH and its GC profiler.

```sh
./gradlew :benchmarks:jmh -PjmhInclude=IdiomsBenchmark.nestedChecks -PjmhArgs="-prof gc"
```

The benchmark uses one row of stops and one zone with one name, reusing the
same input collections for each call. Both methods return a new record.
`nestedChecksBefore` builds the check descriptions in the constructor.
`nestedChecksAxolotl` calls the record compiled from `Idioms.axl`.

On Temurin 21.0.13.1 the GC profiler reported 200 bytes per operation
with inline descriptions and 104 with shared descriptions. JMH 1.37 ran
two forks with three warmup and four measurement iterations of 500 ms
each, one thread and a 192 MiB maximum heap. This comparison concerns
allocation for this input. The timing intervals overlapped.

## Mapping directly to a primitive sum

`xs |> map { it * 2 } |> sum` now generates `xs.stream().mapToInt(it -> it * 2).sum()` instead of
`.map(Nulls.asGiven(it -> it * 2)).mapToInt(Integer::intValue).sum()`. A `map` immediately before `sum` uses
`mapToInt`, `mapToLong` or `mapToDouble` when its single expression has a known non-null numeric type. Unknown or
nullable results and block lambdas keep the reference stream. No mapper moves across another stage.
`Double` still reduces left to right without an identity, preserving a lone `-0.0` and returning `0.0` when empty.
Double and boxed sums use `forEachOrdered`, which can buffer elements from a parallel source.
The inferred result type is followed through earlier `map` stages too. Adjacent arithmetic mappers stay on
primitives: `xs |> map { it * 2 } |> map { it + 1 } |> sum` generates
`xs.stream().mapToInt(it -> it * 2).map(it -> it + 1).sum()`. A change of numeric type uses `mapToLong` or
`mapToDouble` between stages. A later mapper that calls a method on its parameter, uses a written parameter type,
or contains more than arithmetic keeps the preceding stage on a reference stream. Other intervening stages
also keep the reference stream.

The benchmark keeps the previous generated form as `sumBoxedBefore` and checks all three results against each
other. Temurin 21.0.13, Linux x86_64, 4 shared cores, JMH 1.37; 2 forks, 3 warmup and 5 measurement iterations of
1 s, one thread, 100,000 `Int` elements outside the integer cache:

| Form | Time, microseconds/op (99.9% interval) | Allocated bytes/op (99.9% interval) |
|---|---|---|
| Previous generated Java, `sumBoxedBefore` | 753 ± 139 | 1,600,306 ± 28 |
| Axolotl, `sumAxolotl` | 531 ± 198 | 205 ± 26 |
| Hand-written Java, `sumJava` | 663 ± 91 | 211 ± 29 |

The intermediate boxes disappear: allocation is at the hand-written Java level. Timing is noisy on this shared
machine and the intervals overlap, so these measurements do not establish a stable percentage speedup.
Reproduce with:

```sh
./gradlew :benchmarks:jmh '-PjmhInclude=IdiomsBenchmark.sum(Java|Axolotl|BoxedBefore)$' \
  '-PjmhArgs=-f 2 -wi 3 -i 5 -w 1s -r 1s -prof gc'
```

For two adjacent arithmetic maps, `xs |> map { it * 2 } |> map { it + 1 } |> sum`, the same run settings and
input size give:

| Form | Time, microseconds/op (99.9% interval) | Allocated bytes/op (99.9% interval) |
|---|---|---|
| Previously boxed first mapper, `chainBoxedBefore` | 728 ± 112 | 1,600,316 ± 15 |
| Primitive Axolotl chain, `chainAxolotl` | 689 ± 70 | 298 ± 13 |
| Hand-written primitive Java chain, `chainJava` | 716 ± 73 | 300 ± 16 |

Both mappers now run without per-element boxing. The timing intervals overlap here too. Reproduce with the same
command and `-PjmhInclude=IdiomsBenchmark.chain(Java|Axolotl|BoxedBefore)$`.

## A null-preserving `first` experiment

Replacing `Nulls.first(stream.iterator())` with
`stream.map(Nulls::inferred).findFirst().map(Nulls.Inferred::value).orElse(null)` preserves a null first element
in a box, avoiding the iterator adapter. It is kept as `firstBoxedTerminal` in the benchmarks, not in the generator.
With the same machine and JDK as above, 2 forks, 5 warmup and 5 measurement iterations of 1 s, 1,000 lists of six
elements, `filter { it > 3 }` and `first`:

| Form | Time, microseconds/op (99.9% interval) | Allocated bytes/op |
|---|---|---|
| Current Axolotl, `firstAxolotl` | 66.5 ± 4.4 | 408,000 |
| Boxed terminal experiment, `firstBoxedTerminal` | 87.9 ± 8.4 | 319,617 |
| Java `findFirst`, `firstJava` | 45.1 ± 4.6 | 207,872 |

The boxed terminal allocates less but runs slower, so it was not adopted. Java's bare `findFirst` throws on a null
first element and does not implement Axolotl's semantics. A terminal replacement would also need to preserve the
evaluation of `sorted`, `flatMap` and parallel streams, which an iterator and `findFirst` may traverse differently.
Reproduce with:

```sh
./gradlew :benchmarks:jmh '-PjmhInclude=IdiomsBenchmark.first(Java|Axolotl|BoxedTerminal)$' \
  '-PjmhArgs=-f 2 -wi 5 -i 5 -w 1s -r 1s -prof gc'
```

## `--inline-elvis`

The benchmark measures a hot, monomorphic call site. In a large program one `Nulls.or`
receives many different lambdas, and in cold or interpreted code nothing is inlined. For
those cases `--inline-elvis` (and `inlineElvis = true` in the Gradle and Maven plugins)
expands a `?:` at the root of a statement without a lambda:

```java
final var $t1 = a;
return $t1 != null ? $t1 : b;
```

Only the root of a `val`/`var` initializer, an assignment or a `return` value is expanded,
because hoisting `a` from deeper inside an expression could change the evaluation order.
An assignment such as `Holder.current.value += amount() ?: 1` keeps the `Nulls.or` call
when the receiver could name a nested Java type or a static field. This lets Java resolve
the name and evaluate the receiver before `amount()` runs.

## Compile time after an edit

### Current Commons CLI measurement

Round 62 measured a standalone copy of the current Commons CLI port's main sources: 8 Axolotl files and 33 Java
files, with the normal strict checks, Error Prone, NullAway, parameter checks and SMAP enabled. Temurin 21.0.13,
Gradle 9.8.1, 4 shared cores; four warm samples per case. The configuration cache was reused; the build cache was
disabled so that a clean build compiled the sources. Wall time includes the Gradle client.

| Case | Wall median | `generateAxl` median | `compileJava` median |
|---|---|---|---|
| Clean | 3.095 s | 0.330 s | 1.897 s |
| Unchanged | 0.928 s | UP-TO-DATE | UP-TO-DATE |
| Body edit | 2.710 s | 0.263 s | 1.567 s |
| Declaration edit | 2.356 s | 0.232 s | 1.212 s |

The edit cases ran in separate groups, and worker warming and shared-machine drift remain visible. The smaller
declaration number does not establish that declaration edits are faster. The source mix differs from the older
round 43 measurements below.

Each edit retranslates the 8 Axolotl files in the package. Only `Option.java` changes bytes, while javac rewrites
34 class files, of which only `Option.class` changes bytes. An unchanged build correctly skips both tasks.

An experimental check of only the changed generated `Option.java` kept Error Prone, NullAway and all Axolotl
strict checks enabled, with identical generated Java. Three warm samples per normal/scoped/normal block gave
`compileJava` medians of 1.823/0.711/1.423 s and wall medians of 2.928/2.081/2.307 s. The conservative comparison
with the later normal block saves about 0.71 s in the compiler and a noisier 0.23 s overall. An injected nullable
dereference in the changed file was still rejected. This is an upper bound that already knows the changed file
and pays no cost to validate reuse; it is not a production optimization.

A reusable checker cache remains deferred. Besides preserving source declarations, it would need to certify
which sources were actually checked and account for custom checkers, annotation processors, dependencies,
compiler options, failures and Gradle cache restoration. The measured overall gain does not yet justify that
correctness and maintenance burden.

The normal four-case measurement is reproducible with `benchmarks/edit_loop.py`:

```sh
python3 benchmarks/edit_loop.py --repetitions 4 --warmups 2
```

It copies the port into a separate project and keeps raw logs, task profiles, input/runtime metadata and
content-versus-mtime differences under `benchmarks/build`. See `benchmarks/README.md` in the checkout for the
output format and launcher options.

### Historical round 43 measurements

Measured in round 43 on a 4-core machine with warm Gradle and `axl` daemons, an idle machine before each run, and
medians of 5 to 6 edits (noise about 0.15 s). A body edit changes a literal in a method body; a signature edit adds a
public function.

#### Where the time goes

The recompile set of one edit, warm JVM:

| Recompiled set | javac | + Axolotl checks | + Error Prone and NullAway | Ratio |
|---|---|---|---|---|
| commons-cli, 25 files (an edit of `Option.axl`) | 212 ms | 301 ms | 1146 ms | 5.4x |
| spring-boot3-bookshelf, 5 files (an edit of `BookService.axl`) | 121 ms | 157 ms | 456 ms | 3.8x |
| the compiler, 2 files (`Reads.axl` and `Generator.axl`) | 354 ms | 956 ms | 4586 ms | 13x |

Error Prone's checks take 57 to 73% of a compile and NullAway 7 to 9%, so the two are about two thirds to four
fifths of a recompile; the Axolotl checks take 6 to 16%, javac itself the rest. Gradle recompiles the changed class
and the classes that use it, not every class.

#### Gradle, `./gradlew` wall time in seconds, before and after round 43

| Project and task | Clean | No change | Body edit | Signature edit |
|---|---|---|---|---|
| bookshelf `compileJava` | 4.0 / 3.9 | 1.3 / 1.7 | 2.41 / 2.36 | 2.29 / 2.36 |
| bookshelf `compileTestJava` (edit in main) | | 1.8 / 2.0 | 2.89 / 2.77 | 5.33 / 5.39 |
| commons-cli `compileJava` | 9.3 / 9.8 | 1.56 / 1.39 | 3.85 / 3.67 | 3.42 / 3.37 |
| the compiler `compileJava` | 15.8 / 15.3 | 1.32 / 1.25 | 8.06 / 6.88 | 7.50 / 6.50 |

A body edit in the main sources no longer translates the test files again (bookshelf: 10 test files before, 3
after), which saves more the larger the test suite, and in a multi-module build every downstream module.

#### `axl build`, wall time in seconds, before and after round 43

| Project | Clean (cold daemon) | No change | Body edit | Signature edit |
|---|---|---|---|---|
| bookshelf | 7.6 / 7.5 | 2.62 / 2.45 | 1.55 / 1.65 | 1.56 / 1.54 |
| commons-cli | 3.06 / 3.31 | 2.32 / 2.34 | 2.14 / 2.06 | 2.05 / 2.03 |
| the compiler | 14.6 / 14.6 | 11.9 / 10.7 | 11.35 / 10.33 | 10.79 / 10.30 |

`axl build` translates and compiles every file each time; it is meant for small programs and scripts.

The largest remaining gain would be to skip Error Prone, NullAway and the Axolotl checks for the classes that Gradle
recompiles only because they use the changed one, when its declarations did not change: on bookshelf's 5 files 494 ms
instead of 841 ms. It needs per-file state that survives the build cache and failed builds, and a wrong skip would
silently drop null errors, so it is not done.
