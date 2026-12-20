# Development audits

The applications and verification scripts for these rounds are retained in
[`audits/`](https://github.com/succubus-uwu/axolotl/tree/main/audits), with commands
in its README. A round may end with evidence that no language change is needed;
it does not necessarily have a separate implementation commit.

## Round 60: sensor CSV statistics

An 81-line application reads and validates sensor/value CSV, groups interleaved
readings and reports counts, means, medians and least-squares slopes. Six
deterministic series (145 readings) matched Python statistics at the printed
three-decimal precision. Empty input, invalid numbers, empty numeric fields,
nonfinite values, missing files and usage were checked. The retained runner also
checks a malformed field count and verifies that no output series is missing.

The application uses `DoubleBuffer` and `Arrays.sort` for primitive storage,
without adapters or suppressed null checks. No actionable compiler/runtime defect
was found, and this workload did not justify adding numeric array types or
indexing syntax. It was not a numerical performance benchmark.

## Round 61: concurrent gzip checksums

An 89-line application combines virtual threads, typed
`Callable<Result<Checksum, String>>`, `CompletableFuture.allOf`, byte streaming,
nested resource management and ordered error aggregation.

Text, empty and 262,145-byte binary payloads matched Python's CRC32 and byte
counts. Non-gzip, corrupt CRC, truncated and missing files produced the expected
errors. Five mixed batches and a 64-task batch retained argument order, including
duplicates; every successful task reported execution on a virtual thread.
No actionable defect or need for new syntax/runtime helpers was found.

Both application audits used ordinary strict null checks. Their original rounds
did not change repository files; the sources and portable runner were retained
in round 64.

## Round 64: legacy runtime linkage

The baseline is commit `e8a8454ae951fb5b17f5260004eaf1e3ae1a55ed`,
“Prepare the 0.3.0 release”, rather than a verified published release artifact.
A Java invoice reader and helper probes were compiled against its runtime alone,
then executed unchanged with the current runtime from checkout
`5e6dd623fd1c508db52575ccb3543bc4a2f5f38d` on JDK 21.

Both executions passed 84 assertions and produced identical output. Coverage
includes legacy Result attempt/orThrow overloads, unwrap/error propagation,
ordinary Result operations, restored interrupt flags, selected null helpers and
legacy identity behavior. Client bytecode hashes stayed unchanged. No observed
old public member descriptor was missing among the 14 old runtime classes,
including nested helper types. The current runtime jar's SHA-256 was
`2d2a46796d4679e0b10f2cae582ca52d111d00dbadf16ee81ea090e2554726d6`.

This establishes selected linkage and behavior for the historical source API.
It does not establish published artifact identity, exhaustive generated-code
compatibility, metadata/reflection/serialization behavior or source compatibility.
The supplementary `javap` comparison is not a complete formal ABI check.
No runtime fix was justified; deprecated Result delegates still stay until at
least 0.5 as documented in [Upgrading](upgrading.md).

## Round 65: source migration and parenthesized identity checks

The two-module Gradle sample was extracted unchanged from the same 0.3.0
release-preparation commit used above. The current plugin and runtime were
resolved exclusively from this checkout's local test repository for Axolotl
coordinates; external dependencies still used the sample's normal repositories.
All ten historical project files were retained. The build, all four Java tests
of the Axolotl core, and the application run succeeded with normal strict checks.
The application printed `Ok[value=hello-axolotl]` and `error: missing title`.
`axl fix --check` succeeded for both modules without changing source hashes.
This checks that sample's migration, not every 0.3.0 project or a published
artifact's identity.

A separate migration probe found that `axl fix` missed `(this) == other` in
`equals`: the compiler reported AXL001 and the fixer left the file unchanged.
The fixer now follows parentheses around `this` on either side of `==` or `!=`,
including nested parentheses and comments. It changes only the comparison
operator; comparisons of members such as `(this.n)` are left alone. Regression
coverage checks both syntactic recognition and the CLI sequence of dry run,
rewrite, compilation and an unchanged second dry run.

## Round 66: compiler availability and the native application image

An external Java 21 runtime exposed javac but lacked `lib/ct.sym`. Compiling with
`--release 21` threw an uncaught configuration exception. The compiler now returns
an ordinary error diagnostic for unavailable javac or invalid compiler options,
with the original reason and guidance about the full JDK and `JAVA_HOME`.
The exception conversion is limited to task creation; failures inside compiler
plugins and annotation processors are not reclassified as configuration errors.

The real incomplete runtime now reports one error and exits with status 1, without
a stack trace. A separate JVM limited to `java.base,java.compiler` confirmed the
no-javac branch. Regression tests cover an unsupported release and an invalid
option, including translation of the diagnostic into the build report.

The standard Linux application image built successfully with
`./gradlew :axl-cli:appImage`. Its bundled runtime includes `ct.sym`; the native
launcher compiled and ran both a small probe and the retained
`tests/conformance/hello/src/app/Main.axl` case with the expected output.
This checks the local Linux app image, not installation of the Debian, macOS or
Windows packages.

## Round 68: shortest paths and a generic fallback

The retained routes application parses directed weighted graphs and runs Dijkstra
using JDK maps and a priority queue of data-class visits. An independent Python
Bellman–Ford oracle checked 52 deterministic graphs, 101 source queries and 3,782
node distances. Cases include zero-weight edges, cycles, duplicate edges,
disconnected nodes, stale priority-queue entries and path totals above 32 bits.
Fourteen malformed-input, missing-file, invalid-source and usage cases were also
checked. This is a correctness audit, not a performance benchmark.

It exposed a compiler defect in a typed initializer:
`val outgoing: List<Edge> = map.get(node) ?: List.of()` failed when the map's
values were `ArrayList<Edge>`. The generator forced the fallback to return an
`ArrayList<Edge>` instead of the written `List<Edge>`. It now uses the written
common type for a root `?:` in local/field initializers and returns. Without a
written target it retains the existing inference behavior.

Conformance coverage checks generated Java and output, nullable elements, a
nullable result, map hits/misses, lazy fallback invocation and nested pipelines
on either side of `?:`. An incompatible nullable-element source is still rejected.
Additional regressions turn NullAway off and check both rejection and acceptance
for nullable elements of lists, list subtypes and nested `Optional<List<...>>`.
The own checker follows both alternatives as their common supertype, so an
explicit Java type argument cannot erase their nullness.
The portable runner in `audits/` replays all three retained application audits.

## Round 69: generic fallbacks outside typed initializers

The same `ArrayList<String>? ?: List.of()` still failed when assigned to an
existing `List<String>` variable, stored in a property, or passed to a function
accepting `List<String>`. Without a root initializer or return type, the generator
forced the factory to produce an `ArrayList`.

The generator now follows fully mapped Java generic supertypes to the known
factory result. The conformance case checks assignments, properties, arguments,
inferred locals, imported and package-qualified factories, transitive collection
inheritance, reordered map parameters and data-class access. Nullable elements
remain nullable, with a separate regression checking rejection and guarded
acceptance even when NullAway is disabled.

This is limited inference for otherwise untyped factory fallbacks. Source
functions, ambiguous imported owners, raw or unmapped inheritance and member
targets that could denote a field retain the previous behavior. Regressions
include both a local named `List` and a Java static field sharing a name with a
nested class; neither may be mistaken for a collection factory type.

## Round 70: a concurrent HTTP counter service

The retained service uses the JDK HTTP server, virtual-thread executor,
`ConcurrentHashMap` and `AtomicLong`, with Axolotl lambdas and checked resource
handling. It binds an ephemeral IPv4 loopback port, reports that port and stops
when its standard input receives a line. No framework or external server is needed.

An independent Python HTTP client checks 340 responses. A batch of 160 racing
increments must return exactly the numbers 1 through 160 once each, including
racing creation of the counter. Thirty-two independent keys undergo creation,
increment, read, deletion and a missing read. Other cases cover invalid/encoded
keys, the key-length boundary, unknown paths, query strings and disallowed
methods. Every response checks the status, body, content type, content length
and execution on a virtual thread; disallowed methods also check `Allow`.
The process must then stop normally without stderr output.

The compiler correctly required a null check on `URI.getPath()` and handling of
the exception from closing the input reader. After those application corrections,
the service compiled with normal strict checks; no language change was needed.
The runner retains server logs, all responses, source/class/jar hashes and JDK
identity, with bounded startup/request/shutdown waits and cleanup after failure.
This audit checks selected HTTP and concurrency behavior, not throughput, TLS,
authentication, persistence or deployment readiness.

## Round 71: JDBC transactions and documented non-null factories

A ledger application using standard JDBC exposed false positives in strict mode:
the compiler treated a successfully created connection, statement and query
result as potentially null. The Java 21 contracts return an object or throw.
Strict mode now trusts exactly `DriverManager.getConnection(url)`,
`Connection.createStatement()`, `Connection.prepareStatement(sql)` and
`PreparedStatement.executeQuery()`. A conformance case keeps rejecting unchecked
column strings, `Statement.getResultSet()` and connection warnings.

The retained audit runs against H2 2.4.240 in memory, without disabling checks.
An independent Python integer model predicts all 640 commands, including 300
seeded transfers and 317 balance queries. It checks SQL NULL, empty and Unicode
memos, duplicate-key and negative-balance constraints, invalid amounts, missing
accounts, self-transfers, values above 32 bits and the signed 64-bit limit.
A missing recipient and a credit overflow both occur after the debit statement;
the following balance queries verify that rollback preserved the original funds.

All five applications pass when the optional driver is supplied. The runner
retains the JDBC fixture, expected/actual output and driver hash. The JDBC audit
does not establish concurrency isolation, savepoint behavior, pooling or behavior
of other database drivers.

## Round 72: inferred collection types in the language server

Four regressions exercise hover and completion through the language-server
protocol after the generic fallback change. An inferred
`ArrayList<String>? ?: List.of()` displays `List<String>` and does not offer
`ensureCapacity`; nullable elements remain `List<String?>`. A local object named
`List` retains `ArrayList<String>` and its methods. A Java class
`Flipped<A, B> extends HashMap<B, A>` combined with `Map.of()` displays
`Map<String, Int>` for `Flipped<Int, String>`, without offering `HashMap.clone`.

Completion is requested after typing an incomplete `selected.` line, rather
than only on a complete file. All four cases already worked; this round retains
their protocol regressions without changing the server implementation.
It checks language-server behavior, not the UI of a particular editor.

## Round 73: compiler API documentation markup

The full build emitted 26 Javadoc warnings from compiler comments whose generic
types and operators were written with Markdown backticks. Generated HTML
contained `invalid-tag` spans, and angle-bracketed type arguments could be
interpreted as HTML tags. Eighty-five source doc comments now use standard
`{@code ...}` markup, with the bootstrap regenerated from the Axolotl sources.

The compiler module's `check` now includes Javadoc with HTML and syntax
validation. It does not require comments on every generated member. Javadoc
completed without warnings; all 264 generated HTML files were free of
`invalid-tag` spans, and the generic constructor examples retained their full
type arguments as escaped code. Self-hosting remained a fixpoint. SHA-256 hashes
of all 271 compiler class files were identical before and after the comment
changes.

## Round 74: source documentation in language-server hovers

A protocol regression confirmed that hovering an imported Axolotl function
showed its import and generated Java, without the function's doc comment.
Hovers now include the source documentation of the declaration selected by
go-to-definition. Types, fields and methods in another file are included;
function parameters and fields can use an owner's `@param` description.

Four protocol regressions check imported functions, an annotated type with field
and method comments, field/parameter descriptions from `@param`, unsaved edits
and a local that shadows a documented function. Five formatting regressions
cover balanced code braces, HTML text inside code, backtick identifiers, literal
Markdown characters, labelled method references with spaces, continued block
tags and unfinished/unsupported inline tags. The parameter case includes a
Java annotation on a line inside a multiline `{@code ...}` example, so it must
not be mistaken for a block tag.

This reads comments from Axolotl source files and formats common Javadoc tags.
It does not retrieve Java dependency documentation or expand inherited comments.

## Round 75: literal Unicode spellings in source documentation

A protocol regression found that an inline-code example containing a backslash
followed by `u0041` appeared as an HTML entity in a hover. The parser had encoded
comments for Java before exposing them as source metadata, which also made
Javadoc display the entity literally inside code tags.

Parsed `SourceFile.docs` now retains the original comment text after stripping
the comment delimiters and leading stars. Java-specific protection happens in
the generator: complete backslash runs before `u` are encoded using Java's
non-recursive Unicode translation. Both ordinary doc emission and inline enum
comments use this protection.

A new conformance case compiles and runs comments containing one to four
backslashes, repeated `u` characters, a Windows-style path, newline and
comment-terminator escape spellings. A Javadoc integration test checks the
resulting HTML for functions, record types/fields and enum constants. A protocol
test distinguishes the literal escape examples from an explicitly authored HTML
entity. The bootstrap was regenerated and its fixpoint verified.

## Round 76: concurrent process pipes and Result guards

The retained runner launches JDK worker processes with a four-child limit and
uses virtual threads to drain stdout/stderr and send stdin concurrently. A
resource guard destroys and waits for a surviving child before the I/O executor
closes. Three batches of 16 jobs check 27 children, including two full binary
pipes, exit code 7, UTF-8 echo, arguments and paths with spaces/Unicode, failed
startup, invalid jobs and timeouts with a blocked stdin writer. Python computes
byte counts and CRC32 independently and checks source-order reports. Each parent
has an isolated POSIX process group, which must be empty after its exit; failure
cleanup is limited to that group.

The program exposed strict-mode false positives for `ProcessBuilder.start()`;
its JDK contract returns a new process or throws. Only that method was added to
the non-null table; a regression still rejects unchecked `directory()` results.
It also exposed missing implicit opposite-`Result` facts in Boolean conditions:
after an early return for `output is Err || errors is Err`, both values should
be readable, and `r is Err || r.value < 0` must short-circuit correctly.

Result case facts now propagate through the existing Boolean narrowing rules.
The former unsupported `NarrowingOr` diagnostic example was moved into a positive
runtime case, and its obsolete rewrite advice was removed. Regressions retain
rejection of mutable values, an unjustified read in a true `||` branch, and
three-case sealed types. Default null checking still rejects nullable receivers
and nullable payload dereferences; explicitly disabling NullAway keeps its prior
meaning. General sealed-type complement inference was not broadened.

The process audit uses controlled JDK children, without shell execution or
descendants. Its optional `--processes` verifier is validated on Linux and uses
POSIX groups; it does not establish arbitrary-command or partial-output timeout
semantics on every operating system.


## Round 77: editor consistency for Result guards

A real LSP protocol regression reproduced the gap left by round 76: after
`if (a is Err || b is Err) { return 0 }`, hover still displayed `Result` and
completion did not offer the successful case's payload. The server now derives
opposite cases through the existing Boolean fact rules. Before accepting a
complement it checks the original Java model type is a `Result`, preserving its
generic arguments and payload null annotations rather than using a raw case.

Five protocol regressions cover compound early returns, facts retained across
statements, inferred locals, nullable payloads/receivers, negation, short-circuit
operands, conditional expressions, top-level/imported values and class
properties. Mutable names retain their declared/inferred type. Excluding `Err`
from an `Object` does not prove `Ok`, and an unjustified true `||` branch keeps
`Result`. Narrowed imported values retain their import path in hover.

The branch tests exposed a second issue: facts valid only inside the right-hand
operand of a condition leaked into its body. Statement and expression branches
now derive facts from the condition's actual outcome instead. These changes
concern editor type views; generated Java, runtime and language rules are
unchanged. Nullable receiver views remain conservative; this round does not add
general null-test flow inference to LSP.

Validation: the full local `check` completed successfully (111 tasks), including
740 conformance cases and all 267 LSP tests (28 real-protocol tests). The strict
MkDocs build also passed.

## Round 78: bounded ZIP inspection

An Axolotl inspector enumerates ZIP entries, validates a portable lexical name
policy and duplicate names, then reads every accepted entry with nested resource
management. It checks actual byte counts and CRC32 against metadata, bounded by
128 entries, 1 MiB per entry and 2 MiB total. It emits a sorted report only after
the whole archive succeeds, with Base64-encoded UTF-8 names.

The independent Python verifier checks 16 valid archives with 192 entries and
4,120,627 uncompressed bytes: stored/deflated data, empty archives/files,
Unicode names, seeded binary payloads and exact count/byte boundaries. Nineteen
invalid archives cover traversal/absolute/control-character names, duplicates,
count and byte overflow, malformed/truncated ZIPs, a modified central-directory
CRC and false small size metadata. The latter still hits the actual decompressed
byte limit. Missing files and both usage forms bring error/usage checks to 22.
All six previous application audits also passed with the updated CLI.

The application exposed unnecessary strict-mode null guards around
`ZipFile.entries()`, its wildcard elements and `ZipEntry.getName()`. Their JDK 21
contracts and implementations were checked in `src.zip`. The existing trusted
member/element tables now cover these precise methods. A build regression checks
both ordinary strict mode and disabled NullAway: positive direct/local
enumeration use succeeds, while unchecked `getEntry()`, `getInputStream()`,
`getComment()` and an ordinary wildcard Enumeration still fail.

This is bounded ZIP inspection. It does not extract files, establish filesystem
containment or symlink semantics, or cover encryption, every ZIP feature or all
possible corruptions. No syntax or runtime API was added.

Validation: the full local `check` passed (111 tasks), including 740 conformance
cases, all 33 AxlBuild tests, editor tests and Gradle/Maven integration checks.
All seven retained applications and the strict MkDocs build passed.

## Round 79: boundaries of Elvis jump diagnostics

The first version of the ZIP inspector used the unsupported Kotlin form
`use (val input = zip.getInputStream(entry) ?: return Err("missing")) { ... }`.
Its diagnostic copied the rest of the physical line into the suggested null
check, including the resource header's closing parenthesis and body. Ordinary
call arguments and semicolon-separated statements had the same problem.

The hint now parses the return value as an expression to find its boundary,
retaining nested calls, comments, string delimiters and multiline values while
leaving the enclosing delimiters/arguments alone. Bare return, break and continue
need no expression. Tokens are copied lazily so the diagnostic cannot mutate
the original token indices. An unfinished suffix such as `Err(` or `value.`
gets general advice to use a separate `if`, rather than a made-up code fragment.

Seven source-parser tests cover the resource-header reproduction, nested
arguments, following statements, all three jumps, bare return, multiline calls,
conditional values, comment/string delimiters, unfinished values and token-index
preservation. This improves advice for syntax that remains unsupported; it does
not add Elvis jumps to the language or automatically rewrite source code.

Validation: full local `check` plus `:axl-cli:installDist` passed (114 tasks),
including 740 conformance cases and the seven new parser tests. A fresh CLI run
rejected the original resource header with the corrected hint, then compiled the
repaired function with default strict checks. The strict MkDocs build passed.

## Round 80: editor facts across arguments and loop headers

Three real-protocol regressions reproduced further scope problems: in
`consume(r is Err || r.value < 0, r.toString())`, hover incorrectly described the
second argument's `r` as `Ok`. The same happened in generic constructors, nested
calls, and bodies of loops whose header expressions contained such a check.

The symbol walk now visits the receiver/argument containing the cursor, rather
than accumulating facts from previously evaluated arguments. Counting-loop
bounds use the same selection within their header. Iterable and counting-loop
bodies do not inherit facts from evaluating a header. A while body instead gets
the facts of the condition being true: `r !is Err && flag` permits the successful
case, while `r is Err || flag` proves neither case. Mutable names retain their
original type, and facts do not survive outside the loop.

The tests check hover and member completion, generic constructor and nested-call
arguments, facts established by an earlier return guard, iterable/counting loop
headers, positive/ambiguous while conditions and mutable loop variables. These
are editor scope fixes; generated Java and language/runtime semantics are
unchanged.

Validation: the full local `check` passed (111 tasks), including 740 conformance
cases and all 270 LSP tests (31 real-protocol tests). The strict MkDocs build
also passed.

## Round 81: editor facts in resources, handlers and pipelines

Four new protocol regressions reproduced false `Ok` views after evaluating a
resource initializer, attempt body, Elvis left side or pipeline source containing
`r is Err || r.value < 0`. A Boolean when subject could likewise leak the
right-operand fact into an arm, even though that fact does not describe the
subject's overall outcome.

The symbol walk now selects the active initializer/body/handler or pipeline part
by cursor position. Resource initializers are not revisited inside their body or
failure handler, and attempt expression/exit handlers do not inherit internal
body facts. Elvis fallback and when arms similarly avoid accumulating internal
facts from evaluating the left side or subject. Existing explicit when-case
narrowing and resource/exception bindings remain in place.

The tests preserve valid narrowing inside the guarded subexpression while
checking general Result views in the other contexts. They also verify the named
resource's type and a typed IOException handler parameter. All four final test
programs were separately compiled through the installed CLI with normal strict
checks; the pipeline uses the language's implicit list materialization after
map. These are editor scope fixes, with no changes to generated code or runtime.

Validation: the full local `check` passed (111 tasks), including 740 conformance
cases and all 274 LSP tests (35 real-protocol tests). The strict MkDocs build
also passed.

## Round 82: bounded HTTP downloads and inferred nullable Result payloads

A JDK HTTP client runs four request workers and virtual-thread body readers
against a loopback Python HTTP/1.1 server. Three 25-job batches check ordered
reports, HEAD, binary/UTF-8/empty bodies, a redirect, 404, chunked transfer, raw
gzip, exact/overflowing byte limits, truncated content, refused connections,
invalid input and independent header/body-read timeouts. A four-party server
barrier verifies parallel requests. Python predicts byte lengths/CRC32 and checks
that all client connections close after each batch. Body timeout closes its
stream before the shared reader executor shuts down.

Additional type probes exposed a compiler defect: after an inferred
`try attempt`, a typed nullable BodyHandler produced a false mismatch for
`HttpResponse<String?>`. The same issue rejected `List<String?>` while accepting
`List<String>` populated with null by `Collections.singletonList`. A Java probe
executing that accepted program confirmed a NullPointerException at `List.get`
followed by `String.length`.

The checker already followed nested nullability through inference, but skipped
its typed-store validation for generated `Attempts.unwrap`/`unwrapError` calls.
These payload views now use the ordinary structural check: an erased Java
annotation can be compensated only when the followed argument/lambda shape
supports it. Losing a nested `?` is rejected. Result construction retains its
existing target checks; non-null values are not indiscriminately widened to
nullable invariant arguments.

A regression checks nine source cases (17 builds across normal and disabled
NullAway modes): lists, HTTP bodies, nested maps, error payloads, corresponding
unsafe stores and a retained invariance rejection. It also exposed an existing
false positive for a generated safe-call callback with NullAway disabled; that
callback is now explicitly known to receive a non-null value. Explicit nullable
lambda annotations are not overridden. A retained runtime conformance case
executes nullable list/map/error payloads with null and non-null values.

The HTTP audit does not cover TLS, HTTP/2, authentication, arbitrary redirects or
every failure mode, and it does not inflate gzip or claim throughput results.
No runtime API or generated-code semantics were changed.

Validation: the full local `check` passed (111 tasks), including 741 conformance
cases, all 34 AxlBuild tests, 274 LSP tests and Gradle/Maven/editor integration
checks. All eight retained applications passed with the updated CLI, including
75 HTTP-client job reports. The strict MkDocs build passed.


## Round 83: nested nullable errors forwarded by `try`

Following the Result payload audit, a separate probe found that `try` could
forward `Err(List(null))` from an inferred Java factory into a function declared
as `Result<Int, List<String>>`. A Java consumer reproduced a NullPointerException
when reading the supposedly non-null element. Direct `Ok`/`Err` construction
already rejected the corresponding unsafe stores.

The typed-store checker now follows the error carried by the generated
`Attempts.propagate` call. Only the error is transferred: the successful type of
the caller remains independent. Error supertypes are mapped structurally,
including reordered generic parameters and type-variable bounds. The error
itself may widen to nullable, while nested invariant arguments must retain their
nullability. This also rejects forwarding `List<String>` as `List<String?>`,
which would expose a mutable list through an incompatible alias.

Wildcard upper bounds permit nullable values without requiring them; unbounded
stars impose no nullable-argument requirement. Unannotated Java error elements
remain untrusted (AXL104) unless the caller admits nullable or wildcard elements.
No runtime API or generated Java changes were needed.

A regression matrix covers 24 source cases and 40 builds, with selected cases
also checked with NullAway disabled. It includes nested maps, nullable success
types, bounded Result/error variables, generic identity/upcasts, reordered
supertypes, stars, a real unannotated Java jar, invariant stores and direct
constructor controls. Explicit annotated assignments retain their existing
NullAway checks; disabling NullAway does not promise those checks. A runtime
conformance case exercises eleven results with null and non-null values.


Validation: the full local `check` passed (111 tasks), including 742 conformance
cases, all 35 AxlBuild tests, 274 LSP tests and the Gradle/Maven integrations.
All eight retained applications passed with the updated installed CLI. Separate
CLI probes reject both the lost-nullability and incompatible-list-alias examples;
the runtime fixture matches all eleven output lines. The strict MkDocs build
passed.

Follow-up targets from the probes: give a lifted `try attempt ... else` the
caller's nullable scalar error context, and resolve the ambiguous Java `println`
overload for a conditional using an inferred wildcard Result error's `size()`.
Both have small independent reproductions; typed intermediate values currently
allow the corresponding programs to compile.


## Round 84: nullable error context for lifted attempts

Round 83's scalar probe declared `Result<Int, String?>` but still received a
message asking for that same nullable error type. Lifting `try attempt` put the
attempt in a `var`, which discarded the error context before checking its
handler. A separately typed intermediate Result worked.

For a directly lifted attempt whose enclosing Result error is nullable, the
generator now declares a typed error mapper. The successful value continues to
be inferred independently, and typed exception handlers keep their caught class.
A typed local inside the mapper checks nested invariant arguments: typing only
the functional interface exposed an existing lambda-invariance gap and accepted
an incompatible `List<String>` to `List<String?>` alias. The typed local rejects
that alias. The handler expression remains inside the mapper, so it is evaluated
only on failure, and throwing handlers retain their existing expansion.

Thirteen source cases (23 builds) cover nullable scalars, null literals, numeric
and generic errors, typed exceptions, nullable containers, nested nullable
arguments, independent nullable success types, throwing handlers, three unsafe
controls and a nested lambda with its own distinct error type. The outer
function's error context is applied only outside source lambdas. Valid cases run
with NullAway both enabled and disabled. The previous two Result matrices also
pass. An eleven-line runtime fixture checks
successful/error values and uses a counter to verify that creating the mapper
does not evaluate the handler.


Validation: the full local `check` passed (111 tasks), including bootstrap
verification, 743 conformance cases, all 36 AxlBuild tests, 274 LSP tests,
Gradle/Maven integrations and five library ports. All eight retained applications
passed with the updated CLI, and the strict MkDocs build passed. Additional CLI
probes accept fresh factory inference, mutable captures and a named typed
handler, while rejecting a fixed incompatible container returned by a function.

Follow-up: an independent Java consumer confirms that the existing ordinary
lambda-invariance gap can poison a non-null list through a nullable callback
result. It needs its own structural check while preserving context inference for
fresh generic factory results.


## Round 85: invariant container results of lambdas

A callback promised `List<String?>?` while returning an existing `List<String>`.
The program compiled; a Java consumer added null through the callback result and
then reproduced a NullPointerException through the original non-null list alias.
Round 84's generated typed store protected its handler, but ordinary source
lambdas still needed a structural check.

The checker now reads the callback result from explicit declarations, function
returns, assignments, casts and concrete parameters of source/annotated calls. It
checks each conditional branch independently. Nested callback returns preserve
their own context, and nullable literals and wildcard arguments remain valid.

The check distinguishes fixed generic arguments from positions still open to
inference. A bare method type variable may widen its root nullability; a variable
inside an invariant input container remains constrained by that container.
Patterns follow nested factory calls, varargs, diamond constructors and reordered
supertypes. This admits fresh `singletonList("text")`/`ArrayList()` results while
rejecting borrowed containers hidden inside a fresh outer container or a generic
identity call. Existing Java trust checks remain in force. Callback arguments involving
unresolved call type variables keep joint inference rather than prematurely
fixing those variables.

Thirty-nine source cases (78 builds across enabled/disabled NullAway modes)
cover aliases, generic wrappers, conditionals, callback arguments (including
parentheses and single varargs), assignments,
nested callbacks, constructors, varargs, wildcard results and fresh inference.
The three Result matrices also pass (158 focused builds in total). A retained
runtime case mutates fresh copies and explicitly nullable aliases, confirming
that the source non-null list remains unchanged.

A separate twelve-case/twenty-four-build matrix loads a real JSpecify-annotated Java jar
and checks constructor/method aliases, fresh inference, a parenthesized single vararg callback
and an unresolved generic call. It ensures that the check crosses module
boundaries without relying on source trees of the callee (182 focused builds
overall).


The binary API matrix exposed a javac 21 detail: nullable type-use annotations
were present in raw method attributes but absent from parameter mirrors. A small
reader now restores the parameter context without modifying javac symbols. The
matrix checks array/vararg, wildcard and inner-type paths, nullable literals and
already nullable aliases as well as unsafe stores. Covariant SAM result bounds
supply their upper-bound context; unresolved generic call parameters keep joint
inference.

An initial full run also exposed a test-only concurrent workspace rescan. The
existing workspace test now submits its rescan/diagnostic operations to the
server's request executor, matching the documented single-thread state contract.


Validation: the final full local `check` passed (111 tasks), including 744
conformance cases, all 38 AxlBuild tests, 274 LSP tests, bootstrap verification,
Gradle/Maven integrations and five library ports. All eight retained applications
passed with the final installed CLI; the strict MkDocs build passed. Separate
CLI probes now reject the original alias and its parenthesized, conditional and
single-vararg forms with AXL102 while accepting the fresh-result control.


## Round 86: fresh results through generic callbacks

Boundary probes found a round 85 false positive: a fresh `singletonList("text")`
returned through a generic Supplier factory was rejected inside a callback
promising `List<String?>`. Giving the exact same call a typed intermediate value
worked. The inference marker followed ordinary factory arguments but treated a
callback argument as fixed, losing the callback body's available inference.

Markers now follow callback results, including block returns, nested callbacks
and conditional callback arguments. Implicit inputs participate only where the
callee's method variables remain open; fixed signature and receiver types stay
constrained. Explicitly typed callback parameters and captured containers retain
their types. Unconstrained structure can be inferred at deeper generic positions,
while explicit bounds are projected onto the inferred type, including reordered
supertypes. A non-null Object bound fixes a variable's root, while permitting
nullable arguments inside a non-null container.

Twenty-seven source cases (54 builds, both NullAway modes) cover fresh/borrowed
pairs, generic Supplier/Function factories, coupled inputs, captures, stored
callbacks, block/nested/conditional bodies, unconstrained empty factories,
bounded factories, reordered bounds and non-null constructor bounds. Together
with the five retained matrices this is 236 focused builds. A runtime conformance
case creates mutable nullable lists through these contexts and confirms that a
fixed receiver's original non-null list remains unchanged.

The same boundary audit retained unsafe bound/unbound method-reference aliases
and a generic identity reference. Those are separate follow-up targets; fresh
method/constructor references already compile.


Validation: the full local `check` passed (111 tasks), including 745 conformance
cases, all 39 AxlBuild tests, 274 LSP tests, bootstrap verification,
Gradle/Maven integrations and five library ports. All eight retained applications
passed with the installed CLI, and the strict MkDocs build passed. The runtime
fixture matches ten output lines. A Java consumer also confirms the retained
method-reference alias defect with a NullPointerException for the next round.

## Round 87: structural nullability of method references

The retained boundary probe allowed `holder::read` to expose a borrowed
`List<String>` as `Supplier<List<String?>>`. A Java consumer inserted null through
that supplier and then observed a NullPointerException through the original
non-null list. Unbound and generic identity references had the same gap; a
reference accepting `List<String>` could also receive nullable elements.

Reference checks now compare nested parameter and result qualifiers, retaining
receiver bindings and inferring method variables from descriptor inputs. Explicit
bounds constrain those variables. Fresh generic factories and constructors keep
available output inference; repeated variables in invariant output positions
must agree. Vararg references check every expanded input. Binary parameter and result
annotations use the classfile annotation reader. References passed to
generic callback factories contribute their result qualifiers and inference
markers, preserving fresh/borrowed and already-nullable distinctions.

The new 33-case matrix runs 66 builds in both NullAway modes. The retained
binary API matrix grows to 18 cases/36 builds, giving 314 focused builds across
the seven callback/Result matrices. They cover bound/unbound/static references, generic identity,
nullable input/output, invariant aliases, bounds, wildcard results, fresh
factories/constructors, callback factories, expanded varargs and receiver type
arguments. JSpecify jar controls exercise annotated callback contexts and
referenced binary methods. A runtime fixture exercises valid references and
nullable containers. Nullable scalar identity and nullable generic constructor
references still encounter existing NullAway errors in the default mode; their
controls record that limitation while testing our checks separately with
NullAway disabled. The binary API also exposes an existing NullAway refusal of a
generic JDK factory reference; an equivalent lambda supplies a working control. Polymorphic identity references now pass in both modes.

A separate probe retains the next strict-Java boundary: an unannotated jar can
still expose a null root or null list elements through a method reference typed
as `Supplier<String>` or `Supplier<List<String>>`. A Java consumer confirms both
leaks. This round checks declared structural qualifiers; platform-origin
propagation through references remains a follow-up target.


Validation: the final full local `check` passed (111 tasks, 7m45s), including
746 conformance cases, all 40 AxlBuild tests, 274 LSP tests, bootstrap/fixpoint
verification, Gradle/Maven integrations and five library ports. All eight
retained applications passed with the final installed CLI; the strict MkDocs
build passed. The runtime fixture matches eight output lines. Ten separate CLI
replays reject the three original alias references with AXL102 and accept the
fresh factory/constructor controls in both NullAway modes.

## Round 88: platform results of method references

The round 87 jar probe returned null through `Supplier<String>` and a null list
element through `Supplier<List<String>>`. Ordinary calls already track values
from unannotated Java in strict mode; method references had retained declared
qualifiers without carrying that platform origin to their functional result.

References now retain the platform origin of their root result and check unknown
nested arguments against the written functional result. Unknown results require
nullable positions or a checking lambda and are reported as AXL104. Reference
results passed through generic callback factories retain their nested platform
origin. The existing package/class/member trust settings and strict-mode switch
remain effective. A discarded result, a primitive result, a constructor or a
null-marked Java result does not acquire an unknown nullable root. Diagnostics
also retain the referenced Java member as their source for package trust fixes.

A real unannotated jar supplies seventeen source cases, both NullAway modes,
strict-mode-off controls for the unsafe non-null signatures and three explicit
trust settings (47 builds). The matrix pairs non-null/nullable roots and nested
arguments, wildcard containers, bound/unbound references and generic callback
factories. A runtime jar fixture checks nullable values and a guarding lambda;
its eight output lines match. It uses an explicit container null guard because
the retained `!!`/nullable-generic-receiver false positive is a separate target.

Validation: the full local `check` passed (111 tasks, 7m18s), including 747
conformance cases, all 41 AxlBuild tests, 274 LSP tests, bootstrap/fixpoint
verification, Gradle/Maven integrations and five library ports. All eight
retained applications and the strict MkDocs build passed. The original jar
probe now receives two AXL104 errors in both NullAway modes, while class trust
and strict-mode-off CLI controls compile. Together with the retained matrices,
361 focused builds cover the callback/Result boundaries. A minimal retained
probe confirms the separate `!!` false positive for both inline access and an
inferred local containing a nullable generic list.

## Round 89: asserted containers keep only nested nullability

The retained probe declared a `Supplier<List<String?>?>`, asserted its result with
`!!`, then appended null or read the list size. Both the inline expression and
an inferred local still received AXL102 about the container root. A scalar
assertion and an explicit container guard supplied comparison cases.

The origin calculation now recognizes a successful `Objects.requireNonNull` or
runtime `Nulls.sure` call before consulting generic result annotations. Those
calls either return a non-null root or throw. The existing shape calculation
continues to retain nested nullable and platform arguments, so the assertion
does not make nullable elements or borrowed invariant containers safe.

Sixteen source cases run in both NullAway modes (32 builds), covering inline,
local, typed, reassigned, parenthesized, conditional, explicit Objects, scalar
and nested assertions. Negative controls retain errors for nullable elements,
unasserted inner containers, nullable reassignments and invariant aliases. Three
additional Java-jar controls check an asserted scalar, unknown container
elements and nullable element slots; that matrix now runs 55 builds. The runtime
fixture checks nullable elements, nested containers and an actual failing
assertion caught by `attempt`, with seven expected output lines.

A follow-up boundary pairs `echo(Main::identity, ArrayList())` with the same
call on an existing `List<String>` inside a callback promising `List<String?>`.
Both are rejected: the borrowed alias is correctly fixed, while the fresh input
should still participate in the reference's joint generic inference. The pair
is retained for the next round.

Validation: the full local `check` passed (111 tasks, 7m10s), including 748
conformance cases, all 42 AxlBuild tests, 274 LSP tests, bootstrap/fixpoint
verification, Gradle/Maven integrations and five library ports. All eight
retained applications and the strict MkDocs build passed. The original local
and inline `!!` CLI reproducer now compiles in both NullAway modes. The nine
retained callback/Result matrices cover 401 builds; negative nullable-element,
platform-element and alias controls remain rejected.

## Round 90: joint input and result constraints of generic callbacks

The retained `echo(Main::identity, ArrayList())` probe rejected a fresh list
inside a callback promising `List<String?>`. Its borrowed-list counterpart
correctly failed. A second probe wrapped a borrowed `List<String>` through an
implicit generic lambda and exposed it as `List<List<String?>>`. A Java consumer
inserted null through that view and confirmed an NPE through the original alias.

Input inference now serves references and implicit lambda parameters together.
Ordinary sibling values constrain available inference: fresh positions remain
open and captured values keep their nested qualifiers. References use actual
passed input shapes instead of inferred descriptor annotations. Parenthesized
and conditional branches retain the call context. Explicit bounds intersect
inferred positions even after an argument contributes constraints, recursive
`Comparable<T>` bounds retain the self type's nested parameters, and primitive
arguments use their boxed generic layouts.

Further probes caught an unsafe chain of callbacks and recursive analysis of
multiple conditional callback arguments. A callback-produced intermediate type
is kept fixed until constrained by a value argument. Partially known result
constraints from sibling values are also checked against each callback result,
so a nullable result hint cannot change a borrowed non-null list into a nullable
element list. Shared value-constrained callbacks still infer fresh results.

Binary API controls exposed omitted method/class type-parameter-bound
annotations in javac mirrors. The classfile reader now restores those bounds,
including interface-bound indexes. Callback values recover newly declared
binary qualifiers, including `@NonNull T`, without copying inferred target
annotations or overwriting existing library models.

A generic callback returning `List<T>` still promises a non-null outer list.
An unannotated Java reference cannot satisfy that promise without a checking
lambda. The retained platform-result helper and runtime fixture now explicitly
accept `Supplier<List<T>?>` before asserting its result, preserving their runtime
behavior while stating the boundary accurately.

The new 50-case matrix runs 100 builds in both NullAway modes. It covers fresh,
borrowed and nullable inputs, conditional/multiple callbacks, result hints,
copying, bounds, boxing, maps and reordered supertypes. The annotated Java jar
matrix now runs 26 cases/52 builds, including method/class bounds, nullable
returns and non-null projections. The platform jar matrix runs 22 cases/61
builds, including guarded/unguarded generic callback roots. Together with the
retained callback/Result matrices this is 523 focused builds.

Five controls retain existing NullAway failures: nested nullable constructor
inputs with a reference or lambda, a nullable scalar passed through a generic
JDK reference, a recursive-bound constructor input and a copy callback with a
result hint. Our checks accept them with NullAway disabled; a typed intermediate
input supplies a default-mode comparison. Inexact references can still need an
input type where javac otherwise chooses Object. This round does not replace
Java's nominal type inference.

The first full run caught regressions for null-accepting JDK methods such as
`Objects::nonNull` and `String::valueOf`. Their existing null contracts are
preserved; separate CLI replays match the old successful and error fixtures.
The runtime fixture matches nine output lines for fresh mutable results,
conditional references, nullable aliases, independent copies and generic maps.
A mutation of the fresh copy leaves the original non-null list unchanged.

An unbound generic-owner probe remains a follow-up: `transform(Holder::read,
holder)` rejects both `Holder<String>` and `Holder<String?>` when the outer
result promises `List<String?>`. The borrowed non-null receiver stays correctly
rejected; the already nullable receiver should pass. Its owner bindings still
come from the descriptor rather than the actual passed receiver.

Astra independently reviewed the round before commit. Its confirmed finding
was that partial result constraints covered method calls but omitted generic
constructors: with NullAway disabled, a constructor callback could expose a
borrowed non-null element list through a nullable element result hint. The same
constraint analysis now handles constructor calls and applies owner-variable
bounds. Five additional controls cover lambda/reference/conditional rejection
and nullable/fresh acceptance. Astra reviewed the scoped fix and found no
remaining blockers, subject to the updated test run. The default-mode probe
was already rejected by NullAway. `AGENTS.md` retains the user's request to
consult Astra before every round's commit; this environment used an Astra agent
directly because Claude Code was unavailable.

Final validation after Astra's correction: the full local `check --continue`
passed all 111 tasks in 7m28s, including 43 AxlBuild tests, 749 conformance
cases, 274 LSP tests, self-host/bootstrap checks, Gradle and Maven integrations
and retained library ports. All eight retained application audits passed again
with the updated CLI. The advisor's original constructor mutation probe now
reports AXL102 with NullAway disabled. Strict MkDocs and `git diff --check`
also passed. These are local results, not a claim about hosted CI.

## Round 91: unbound references use actual generic receivers

The retained `transform(Holder::read, holder)` probe rejected a receiver of
`Holder<String?>` inside a callback returning `List<String?>`. It treated the
owner parameters as those of javac's inferred descriptor instead of those of
the actual passed receiver. The `Holder<String>` counterpart must still fail:
exposing its list as a nullable element list would permit insertion of null
through an alias.

Unbound references now bind owner variables from the same actual input shapes
used for ordinary reference parameters. Their inference markers also project
through the owner, including inherited and reordered generic parameters.
Explicit functional contexts and bound references retain their existing paths.

Astra's independent review found a related root gap: generic call bindings
cleared a nullable `T` root when the enclosing method returned a different type
variable. Callback input analysis therefore missed a nullable unbound receiver.
Callback input bindings now retain those roots; ordinary call-result bindings
keep their existing behavior. Nullable receivers and dereferencing implicit
lambdas are rejected, while a lambda using `?.` and a fallback remains valid.
Astra reviewed this scoped correction and found no remaining implementation
blocker, contingent on final validation. Claude Code was unavailable, so this
round used a direct `gpt-6-astra` advisor at high reasoning effort.

The new 26-case matrix runs 52 builds in both NullAway modes. It covers valid
nullable/non-null owners, nested aliases, explicit and bound contexts, nullable
receiver roots, guarded lambdas, enclosing generic bounds, JDK references and
inherited `Map` owner projection. Together with the retained callback/Result
matrices, 575 focused builds are exercised. The new runtime fixture matches
five output lines, including nullable aliases, nested lists, non-null contents
and a reordered `Map::values` receiver.

Two boundaries remain explicit. An inline `Holder<String?>` constructor at a
generic callback call still receives a NullAway type-mismatch diagnostic; our
checks accept it with NullAway disabled, and a written nullable local variable
passes in both modes. An unchecked JDK `List::getFirst` result still needs a
nullable result or an assertion at the platform root. Neither diagnostic is
suppressed. A conditional pair of `Holder::read` branches still loses nullable
owner result information when call bindings merge the callback expression;
that false rejection is retained as follow-up work rather than broadening the
join without checking invariant aliases.

Final local validation: `check --continue` passed all 111 tasks in 8m10s,
including 44 AxlBuild tests, 750 conformance cases, 274 LSP tests, self-host
checks, build-tool integrations and retained ports. All eight retained
application audits passed. Six CLI replays in both NullAway modes accepted
the original nullable-owner probe and rejected borrowed widening and nullable
receivers with AXL102. Strict MkDocs and `git diff --check` passed. These
results do not assert hosted CI status.

## Round 92: compatible results of conditional method references

The round-91 follow-up rejected `transform(if (flag) Holder::read else
Holder::read, holder)` even for a `Holder<String?>` and a `List<String?>`
result. Call bindings treated the whole conditional function as an ordinary
value, losing the actual referenced results. Initial probes retained the
rejection in both NullAway modes.

Reference branches now project their actual result shapes and still-inferred
positions into the common functional result layout. Nested fixed qualifiers
must agree, including unknown Java qualifiers; a fresh position may still
adapt. Compatible value shapes merge with OR and inference positions with AND.
Nullable roots remain value alternatives rather than invariant element slots,
and platform roots survive projection. Non-reference branches retain the
existing conservative binding path.

An initial equal-result gate was insufficient: a reversed pair of a nullable
copy and a borrowed non-null list was accepted with NullAway disabled. The
conditional's inferred annotations could hide the borrowed branch when the
gate fell back to ordinary binding. The symmetric compatibility check now
rejects either order before merging. Astra reviewed the amended implementation
and independently confirmed the reversed probe's AXL102 rejection; its final
review supersedes the earlier review of the initial gate. No material review
blocker remained, subject to full validation. As in previous rounds, this
review used a direct high-effort Astra agent because Claude Code was absent.

The new 22-case matrix runs 44 builds in both NullAway modes. Controls include
nested and parenthesized conditionals, bound/unbound references, fresh and fixed
results, nullable receiver rejection, reordered inherited owners and mixed Java
platform results. The Java controls use an actual external jar: Java sources
and classpath directories are intentionally trusted as the build's own code
and do not establish a platform boundary. The jar verifies nullable/unchecked/
asserted platform roots and mixed fixed/platform results, including a direct
return. Together with the retained matrices this exercises 619 focused builds.
The new runtime fixture matches seven output lines for nullable aliases,
nested lists, non-null contents, reordered maps, factories and bound references.

Conditional lambdas and stored-function branches remain separate follow-up
work. A fixed nullable list combined with an unknown Java list is also still
conservatively rejected; this round does not infer a new nested qualifier for
that heterogeneous boundary. Ordinary direct-return invariance with NullAway
disabled is outside this supplemental conditional check's completeness claim.

Final local validation passed all 111 `check --continue` tasks in 8m42s,
including 45 AxlBuild tests, 751 conformance cases, 274 LSP tests, self-host
checks, Gradle/Maven integrations and retained ports. All eight retained
application audits passed with the updated CLI. The new runtime fixture's
seven output lines matched, and strict MkDocs plus `git diff --check` passed.
These are local results; hosted CI is not asserted.

## Round 93: conditional lambda and stored callback results

The next boundary accepted a reversed pair of conditional lambdas: a nullable
list copy first and an existing non-null list second. Both default mode and
NullAway-disabled builds compiled it. A retained Java probe selected the
borrowed branch, inserted null through the returned nullable-element view and
reproduced an NPE through the original non-null alias. A corresponding pair of
stored callbacks with different result qualifiers was also accepted. Safe
nullable lambda/reference combinations, meanwhile, were rejected.

The conditional result analysis now handles expression-bodied lambdas and
stored functional values alongside references. Lambda values are computed in
their input flow; fresh result positions retain inference markers. Stored
results retain their declared qualifiers and fixed inference positions. All
branches project to the common result layout before the existing symmetric
compatibility checks. Block lambda results remain on the conservative path.

Conditional lambda results also recover binary nested qualifiers using the
existing classfile-aware callback value analysis. The inference-marker path
now restores binary return annotations too: `@NonNull T` must constrain a slot
even when a null argument leaves `T` otherwise unconstrained. Astra reproduced
the exact nullable-result versus `clean(null)` acceptance before that marker
correction and confirmed AXL102 afterward. Both that case and a non-null text
argument are retained as controls.

The new source matrix covers 19 cases/38 builds in both NullAway modes. Six
new annotated-binary cases expand its retained matrix to 32 cases/64 builds.
The combined callback/Result matrices exercise 669 focused builds. The new
runtime fixture matches eight output lines for lambda/reference combinations,
stored callbacks, nullable aliases, generic maps and factories. NullAway still
rejects the guarded implicit nullable-receiver conditional with a type mismatch;
our checks accept that safe control with NullAway disabled, while the retained
single-lambda guarded control passes default mode. This round does not suppress
that NullAway diagnostic.

Astra's review also identified a separate input-qualifier join gap: a conditional
pair of stored functions accepting different nested input nullabilities may be
returned through a direct generic function result. Its Java caller can select
the non-null-input branch and pass a nullable-element list, producing an NPE.
The same probe compiled and failed on the published round-92 jar, retained in
the local Maven repository, so it is not introduced by this result-join change.
The baseline/current sources, CLI logs and Java proof are retained for the next
input-invariance round. This remains an explicit priority rather than a claim
that arbitrary conditional functions are fully checked. Review used the direct
high-effort Astra agent because Claude Code was unavailable.

Final local validation passed all 111 `check --continue` tasks in 8m56s,
including 46 AxlBuild tests, 752 conformance cases, 274 LSP tests, self-host
checks, Gradle/Maven integrations and retained ports. All eight application
audits passed. Fourteen CLI replays accepted the safe original cases and
rejected the unsafe result joins with AXL102 in both modes. The runtime fixture
matched eight output lines. Strict MkDocs and `git diff --check` passed; hosted
CI status is not asserted.

## Round 94: fixed inputs of conditional stored callbacks

The round-93 input follow-up returned a conditional pair of stored functions
through `choose<T, R>(Function<T, R>)`. A function accepting `List<String>` was
exposed as accepting `List<String?>`, selected by a Java caller and invoked with
a null element. Baseline and current Java probes reproduced the resulting NPE.
Astra also reproduced the same failure for inherited functional interfaces,
bounded stored values and a strict stored branch paired with a safe lambda.

Input checking now runs at the conditional itself, including direct returns,
variables, constructor arguments, Consumers and primitive-result interfaces.
It uses actual stored input qualifiers projected into the common SAM layout,
with bounded values and inherited interfaces resolved through their functional
view. The guard uses `Elements.isFunctionalInterface`, rather than assuming
that any abstract method makes a collection or arbitrary interface a callback.
Lambda/reference bodies keep their existing individual checks; stored branches
are additionally compared with the caller's fixed input context.

An explicit result or variable supplies the expected input contract. A generic
wrapper propagates that contract back through its returned type, projected to
the expected supertype first. The first projection direction wrongly rejected
matching nullable functions returned in an ArrayList but stored as a List;
Astra reproduced that regression and verified the correction. Written wildcard
and captured input targets stay outside this fixed-input comparison rather
than being mistaken for a concrete nullable input.

Further controls reproduced a second default-mode NPE in the published round
93: a nullable-element callback could mutate an actual `List<String>` passed
to a generic invocation. Constraints for actual inputs now come from ordinary
arguments, excluding the conditional callback whose inferred type could hide
that list's qualifiers. Required nullable positions remain required, while
permitted inference allows safe root widening and fresh positions. Written
context variables and explicit nullable annotations do not reopen. Binary
nested qualifiers are restored through the existing callback value analysis;
unknown Java input qualifiers are not evidence of nullable-input acceptance.

The new matrix runs 33 cases/66 builds in both NullAway modes. It covers both
orders, mixed lambdas, bounds, inherited SAMs, multiple inputs, void/primitive
results, constructors, assignments, wildcard controls and contextual supertype
projection. Three annotated binary factory controls expand the jar matrix to
35 cases/70 builds. The combined callback/Result matrices exercise 741 focused
builds. Default NullAway can preempt a supplemental AXL102 with its own generic
conditional rejection; the disabled-mode negatives still require AXL102.
The new runtime fixture matches seven output lines using Functions, Consumers,
Predicates, BiFunctions and nullable scalar functions returned through a List.

The nullable scalar generic-call mismatch remains explicit. It fails identically
on round 92, published round 93 and current code with NullAway enabled, while
our checker accepts it disabled. The matrix retains a known-failure control;
plain nullable function conditionals and a wrapper with a concrete result type
provide successful comparisons. No NullAway diagnostic is suppressed. Astra's
updated review found no remaining material issue in this scoped implementation,
subject to final checks; its direct-agent review was used because Claude Code
was unavailable.

Two adjacent generic-call failures are retained for round 95. An unannotated
Java null can cross a generic invocation into a strict callback; a shared type
variable for callback input and output can also weaken a borrowed non-null
list. Both programs compiled in default mode with published round 93 and this
round, and Java probes reproduced their NPEs on both versions. Their sources,
external jar and probe logs live under `round94-next-boundaries`. They require
preserving generic-call root provenance and correlating fixed input/output
constraints, beyond the conditional stored-input checks completed here.

Final local validation passed all 111 `check --continue` tasks in 8m42s,
including 47 AxlBuild tests, 753 conformance cases, 274 LSP tests, self-host
checks, Gradle/Maven integrations and retained ports. All eight application
audits passed, and the current runtime fixture matched seven output lines.
Strict MkDocs and `git diff --check` passed; hosted CI status is not asserted.

## Round 95: joint constraints for stored callbacks

The two retained round-94 boundary programs compiled with published round 93
and round 94 in both checker modes. Java probes reproduced an NPE in each:
an unannotated Java null reached a strict stored callback through generic
inference, and a callback sharing its input/result variable exposed a borrowed
`List<String>` as `List<String?>`.

Stored functional values are now checked at Axolotl method and constructor
calls, recursively through conditional branches. Ordinary arguments constrain
the callback independently of functional arguments. Fixed stored results use
no fresh inference positions, so conflicting input/result occurrences of one
type variable cannot merge away a nested invariant requirement. Binary result
qualifiers use the existing restoration path.

Unknown Java roots survive value analysis and local layout projection. A
callback receiving such an argument must admit null; a checked value, Elvis
fallback or `!!` remains accepted. A nullable outer result root remains a
value allowance rather than forcing a nullable instantiation of a shared type
variable. Nested contextual qualifiers remain fixed.

Two independently confirmed round-94 regressions are also corrected: ordinary
argument qualifiers are projected into the callback's canonical layout before
binding (including `Flipped<A,B> : HashMap<B,A>`), and non-null callback results
remain usable in a nullable root context. Both retained programs now compile
in both modes. Both original dangerous programs now fail with AXL102 in both
modes; their before/after artifacts remain under `round94-next-boundaries`.

The new matrix covers 23 cases/46 builds, including direct/conditional calls,
inherited generic and fixed SAMs, constructor outputs, nullable-input Java
controls, an unannotated Java callback that cannot promise nullable input acceptance, checked Java values, reordered supertypes and bounded root covariance.
Combined callback/Result matrices now exercise 787 focused builds. The runtime
fixture checks four output lines for root covariance, reordered map arguments
and a consistent nullable-list callback.

The first full conformance replay caught an overbroad stored-input check for
`Comparator.nullsFirst` passed to an ordinary function. Astra showed that a
call-wide generic guard was insufficient: a generic function can also take a
fixed comparator contract. The new walker now applies only when the formal
SAM input or result actually mentions a callee or owner type variable. Existing
checks retain concrete callback contracts and generic identity values. Both
cases have explicit positive regressions, alongside the original pipeline case.

Astra independently reviewed the implementation and found an inherited-SAM
result substitution defect. Both stored-result paths now read the SAM return
through `asMemberOf` before applying child-interface bindings; inherited
positive and negative regressions are retained. Its subsequent review found
no further material issue within this scope. Direct Astra agents were used
because Claude Code integration was unavailable. Independent Java/nullable
callback controls passed; the pre-existing conditional nullable-scalar
NullAway limitation remains unchanged and documented in earlier rounds.

Final local validation passed: `check :axl-cli:installDist` completed all 114
tasks in 7m47s, including 48 AxlBuild tests, 754 conformance cases, 274 LSP
tests, bootstrap/self-host checks, Gradle TestKit, Maven and five library ports.
All eight application audits passed against the corrected compiler jar under
`round95-retained-applications-corrected`; the formerly failing pipeline also
passed a standalone compile/run with exact expected output. MkDocs strict build
passed. No hosted CI result is claimed.

## Round 96: written SAM witnesses for conditional callbacks

A safe generic call selecting a stored `Function<String?, String>` or a fresh
lambda previously failed default NullAway checking when the ordinary argument
was a non-null String. The own checker accepted it. Experiments reproduced the
failure on the exact generated parenthesized conditional; a cast of only the
lambda did not reliably fix that output.

The generator now wraps eligible conditional arguments in the existing
`Nulls.<SAM>box(...)` identity with the known written contract. It preserves
branch choice, evaluation order and the selected callback object without a new
allocation or a new runtime API. Eligible anchors are named ordinary parameters
or explicitly typed locals, and the Java SAM must have no declared parent
interfaces. The surrounding callee must be an unambiguous Axolotl function of
the current file/class with the same formal SAM owner; named/vararg calls,
formal wildcards, unresolved overloads and Java calls retain their prior path.
Contexts with explicit ancestors, a named main type or same-name function
imports are also deferred, so an inherited or imported overload cannot supply
a different functional target. Two stored branches must have identical full types;
a mixed branch must be a fresh lambda. Inferred bindings, nullable callback
roots, wildcard targets, source Axolotl interfaces and shadowing method/class
type variables retain the previous path.

Java model queries confirm functional interfaces rather than guessing from an
abstract method. Javac uses Elements, IntelliJ uses its PSI functional method
query with annotation/sealed exclusions, and reflection conservatively confirms
interfaces annotated `@FunctionalInterface`. The latter deliberately leaves
unannotated interfaces unconfirmed. Tests cover inherited interfaces, defaults,
multiple abstract methods, markers, concrete implementers, annotations and
sealed interfaces.

Independent Astra review found and reproduced three prototype regressions:
inferred binary callback locals supplied incomplete qualifiers, a type parameter
named Function shadowed the imported SAM, and a local binding leaked after a
block. Written-only metadata now tracks lexical statement/resource scopes and
counting names, and the full method/class type-parameter names are excluded.
The retained field-shadow and binary-factory probes compare against the exact
round-95 CLI, rather than an older compiler with different checking rules.

Astra also proved that the new identity call could hide the original conditional
lambda result comparison. The checker now reads an explicit runtime box witness
as a written callback target. Its additional loss check applies only to that
witness path and exact, wildcard-free results. Thus a lambda cannot return
`List<String?>` through a fixed `Function<String, List<String>>` witness. Existing
root/Result diagnostics and wildcard variance retain their previous checks;
a valid Java `Supplier<List<? super String>>` accepting `List<String?>` is a
positive regression. No NullAway diagnostic is suppressed.

The new matrix exercises 22 cases/44 builds in both modes, bringing the retained
callback/Result matrices to 831 builds. It includes both branch orders, typed
locals, inherited binary SAMs, source-interface fallback, type-parameter and
block shadowing, binary inferred input/result callbacks, inherited-SAM fallback, lambda input failures,
nested invariant results and bounded wildcard results. One binary inferred-input
case keeps its precise round-95 limitation: default mode passes, supplemental-only
mode still reports AXL102. Reader and GenericReader inherited-SAM controls keep
their prior default-mode NullAway mismatch while passing supplemental-only mode. The former scalar conditional known-failure control
now succeeds in both modes. The runtime fixture compares ten output lines,
including exactly one evaluation of a stateful condition, Functions, Consumers
and unchanged nominal interface tests.
Java goldens were refreshed for the changed identity witnesses; expected error
snapshots were preserved.

Astra's final independent replay covered 16 CLI builds and found no remaining
material issue. It verified both checker modes for the original scalar case,
stored branches, the unsafe nested result, scoped/type-name shadowing and Java
binary/wildcard controls. The review used direct Astra agents because Claude
Code integration was unavailable. Evidence is retained under `round96-advisor`.

A further runtime comparison caught a nominal-interface change: selecting a
stored UnaryOperator or a fresh lambda for a Function parameter previously made
the fresh branch fail `is UnaryOperator`, whereas a UnaryOperator witness made
it pass. Javac builds succeeded in both versions, so compilation-only controls
could not detect this. Witnesses now require a Java SAM with no declared parent
interfaces; inherited SAMs retain the previous path until the actual parent
call's nominal target can be resolved. Fixed and generic runtime comparisons
retain the original true/false/false results.

An additional Java variance comparison caught why the parent call must be
considered: a `Function<Object,String>` stored branch is accepted by a Java
`Function<? super String,String>` parameter, whose fresh lambda has a String
input. Using the stored branch's Object witness broke a previously valid
`item.trim()` lambda. The generator now records the confirmed local Axolotl
formal SAM owner for each eligible argument and requires a match; Java wildcard
calls are not retargeted. The exact positive Java regression is retained in
both checker modes.

The final context review additionally reproduced an inherited overload with
`Function<? super String,String>` and String input alongside a source method
with Function<Object,String> and Int input. Looking only at the source method's
name/arity selected the wrong contract. Deferring ancestor/import contexts
preserves that previously valid invocation. Astra's final eight-build replay
confirmed both this case and the Java wildcard input, while the intended scalar
case passes and the unsafe nested result remains AXL102 in both modes.

Final local `check` passed all 111 tasks in 9m30s on the scoped implementation:
49 AxlBuild tests, 755 conformance cases, 274 LSP tests, 265 IntelliJ tests,
compiled documentation examples, bootstrap/fixpoint and self-host compilation,
Gradle TestKit, Maven and five library ports. All eight application audits passed
under `round96-retained-applications-final`; the ten-line runtime fixture also
passed standalone compile/run with exact output. MkDocs strict build passed.
No hosted CI result is claimed.

## Round 97: binary callback contracts at creation time

A stable inferred callback returned from a Java library could lose its nested
binary annotations after `val`, `!!` or an alias. A conditional passed to a
concrete nullable-input consumer then failed AXL102 with NullAway disabled,
even though the default checker accepted it. The retained round-96 binary-input
known-failure control now passes in both modes.

Callback-specific shape recovery now follows non-null assertions and consumes
separate snapshots for inferred SAM values that are never reassigned. Snapshots
are created at initialization, projected into the variable's functional layout,
and copied through stable aliases. General shape/value-flow machinery is
unchanged. Conditional recovery projects both branches in their narrowed flows;
functional type-argument checks consume the recovered contract as well as the
stored-input checker. Written call type arguments participate in binary recovery.
New nested traversal preserves runtime models, including the pipe adapter;
the established direct runtime recovery path remains intact.

The fix also preserves the opposite qualifier: `Function<@NonNull T,String>`
created with a nullable T binding must reject a nullable-input consumer and
accept a non-null-input consumer. The former supplemental acceptance caused a
runtime NPE; the latter previously produced a false AXL102. Nullable callback
results still fail a non-null result contract. No from-Java marker is promoted
to proof that an input accepts null.

Astra review found and reproduced unsafe intermediate designs. Global recovery
reapplied the nullable signature of `Nulls.asGiven` after its deliberate modeled
override, breaking a safe pipe. It also exposed an unsafe OR merge for reassigned
callbacks. Scoped contract recovery leaves those general paths unchanged.
Re-evaluating a stable callback's initializer was also unsound: a source factory
could capture a null value, while a later read of the initializer saw that source
variable's new non-null value. Creation-time snapshots fix both that NPE and the
reverse false rejection. Capture, pipe and reassignment controls are retained.

The new actual-JAR matrix runs 24 cases/48 builds in both checker modes, bringing
the callback/Result matrices to 879 builds. It covers nullable and non-null binary
inputs, assertions with and without messages, aliases, stable var declarations,
nested nullable containers, unknown Java inputs, nullable results, `@NonNull T`,
flow narrowing, reassignment, capture-time changes and a safe pipe. The Java
runtime fixture is packaged as a library jar and matches six output lines; a
standalone supplemental-only compilation/run also matches the exact output.

Class directories are intentionally treated as the build's own Java. Astra
initially used directory fixtures for unknown inputs, then corrected the evidence
by repackaging a real JAR and comparing frozen round 96 with the new compiler.
The distinction does not erase explicit annotations, but it changes the meaning
of an unannotated result. Its final review includes 64 JAR cases plus capture,
assertion, narrowed-type-variable, runtime-model and mutation controls. Direct
Astra agents were used because Claude Code integration was unavailable.

A separate baseline gap remains for the next round: an unannotated generic Java
factory can produce a strict callback that passes directly into a non-generic
nullable-input consumer. Its actual-JAR program compiles in both checker modes
and throws NPE; the frozen round-96 and round-97 artifacts demonstrate that this
was not introduced here. A fixed-return factory is correctly rejected AXL104
when packaged as a JAR. Concrete-consumer checking needs its own focused change,
including the known nullable-accepting JDK comparator factories.

Final local `check` passed all 111 tasks in 4m29s: 50 AxlBuild tests,
756 conformance cases, bootstrap/fixpoint and self-host checks, IDE integrations,
Gradle TestKit, Maven and all five library ports. The first full invocation was
interrupted and is not counted as a successful run. All eight application audits
passed under `round97-retained-applications`; MkDocs strict build passed. Astra
approved the scoped creation-time snapshot implementation after the material
findings above were resolved. No hosted CI result is claimed.

## Round 98: concrete callback consumer inputs

A generic unannotated Java factory could return `Function<String,T>` whose
implementation dereferenced its input. Passing its asserted result directly to
an Axolotl `Function<String?,String>` consumer compiled in both checker modes
and threw NPE. The existing stored-callback gate only checked SAM contracts
containing the callee's or owner's type variables. A concrete formal SAM needs
an input check as well.

The additional path checks fixed functional parameters of Axolotl and null-marked
Java consumers, including constructors. It checks each conditional branch and
projects inherited SAM input layouts. A nullable consumer input requires proof
that the callback accepts null; unknown Java qualifiers are not such proof.
Input roots are contravariant, while nested mutable type arguments stay
invariant. The previous dependent-generic joint input/result checker is retained;
open wildcard/captured inputs keep their existing path.

Factory behavior is kept separate from callback object type arguments.
`Comparator.nullsFirst` and `nullsLast` accept null input roots, but do not erase
nested input qualifiers. `Function.identity` and `UnaryOperator.identity` return
their input, so permitting null also requires a nullable result and compatible
nested input/result qualifiers. Exact `Predicate.isEqual` accepts any input via
Object equality. Exact predicate negation and comparator reversal preserve those
facts; unrelated transformations do not inherit them. Astra found this safe JDK case was falsely rejected by the
first prototype; its dedicated model and regression cases fix that rejection.
Model facts follow assertions, stable typed/inferred local aliases and
conditionals only when both branches have the same model. Reassigned locals do
not receive a creation-time model.

The new actual-JAR matrix runs 38 cases/76 builds, bringing the focused
callback/Result matrices to 955 builds. It includes unknown and annotated Function factories,
Predicate, Consumer and ToIntFunction inputs, safe nullable callbacks, JDK
identity coupling, nullable comparator factories, strict natural/reverse order,
conditional and typed aliases, nested qualifiers and fresh lambdas. Default
NullAway still rejects previously unsupported inferred/typed factory-alias
contexts that the supplemental checker accepts; those controls are explicit,
not presented as newly supported default programs. The runtime fixture checks
six lines including nested identity and comparator ordering.

Astra independently compared frozen round 97 and the prototype, reproduced the
runtime failures with real jars, and identified the Predicate.isEqual regression.
The review also confirmed the pre-existing wildcard consumer gap remains out of
scope. Direct Astra is used because Claude Code integration is unavailable.

Final independent Astra review approved NullChecker blob
`33cdfdf64c7eb935380165d119c18f7511e90e2b` after 38 additional compile
probes and 12 exact-output runtime checks. Original Function, constructor,
Predicate, Consumer and ToIntFunction NPE cases reject in both modes; equality
and negation models, comparator controls and matching nested identity remain
valid. Both directions of invariant nested identity changes reject. The
38-case/76-build retained JUnit matrix passed in 22 seconds.

Astra also compared a binary `@NullMarked` Java consumer whose nullable callback
parameter is falsely rejected by the supplemental checker. The same AXL102
occurs in frozen round 97; default mode accepts the safe program in both
versions. That existing binary-parameter annotation boundary remains separate
from this concrete-input change.

Final local `check` passed all 111 tasks in 8m51s: 51 AxlBuild tests,
757 conformance cases, bootstrap/fixpoint and self-host checks, IDE integrations,
Gradle TestKit, Maven and all five library ports. The preliminary invocation
failed the conditional factory-alias regression before its model was added;
it is not counted as a successful full check. All eight application audits
passed again under `round98-retained-applications-final`; MkDocs strict build
passed. No hosted CI result is claimed.

## Round 99: binary parameter type-use contracts

Java 21 retains some binary TYPE_USE annotations on method symbols while
omitting them from parameter type mirrors. Existing `ClassfileTypes.parameter`
restores those annotations, including nested SAM inputs, but ordinary argument
checking and stored-callback formal selection still read the raw mirrors. Safe
nullable callbacks passed to a Java consumer could therefore fail AXL102 with
NullAway disabled, while default mode accepted them.

Argument checking now uses restored fixed binary formals for root values and
nested type arguments. Stored-callback selection uses a separate restored formal helper that preserves
varargs array-versus-element selection. Source formals and general call
inference remain on their existing path. Method-level `@NullMarked` consumers
with closed SAM inputs no longer undergo a second unannotated-Java check merely
because their owner is unmarked; the old owner exemption is retained, including
`@NullUnmarked` override behavior.

Explicit `@NonNull T` is honored by root value checking even when T has a nullable
upper bound. Astra reproduced a default-mode NPE from an unknown Java value
passed to such a binary parameter; the restored contract now rejects AXL104.
Ordinary declared-nullable root arguments remain delegated to NullAway: the
supplemental-only mode's pre-existing acceptance is an explicit control, not a
claim of complete checking without NullAway.

Astra found a material intermediate regression: restoring a wildcard's nullable
lower bound removed an existing supplemental AXL104, while the input checker
still skipped open functional inputs. The formerly rejected program then
compiled and threw NPE. Restoration is deferred for open SAM parameters,
including varargs arrays/components. The new method-level exemption likewise
leaves open-SAM methods on their previous path. Full lower-bound invocation
validation is a separate round, rather than weakening an old rejection here.
The same issue affected a callback nested inside a source-built `List.of(...)`:
restoring the binary nested functional contract removed the old supplemental
AXL104 before recursive SAM input validation existed. Nonfunctional containers
with nested functional types therefore also defer restoration and the new
method-level exemption. Direct closed SAMs and expanded closed-SAM varargs keep
the supported path. Retained controls protect these old rejections.

Restoring the generic conditional input-constraint path fixed a nullable factory
but falsely rejected a previously valid generic identity callback. That change
was reverted: generic callback constraint inference keeps its previous path, and
the known nullable-factory supplemental false rejection remains an explicit
control for separate work.

The retained actual-JAR matrix adds 38 cases/76 builds, bringing the focused
callback/Result matrices to 1,031 builds. It covers direct/member/constructor and
inherited consumers, aliases, conditional callbacks, known generic nullable-result limitations,
varargs positions, strict input negatives, explicit type-variable annotations,
Java platform roots, source equivalents and null-marked/unmarked scopes. The
runtime fixture packages its Java API as a real jar and checks seven exact lines;
standalone default-mode compilation and execution also passed.

Direct Astra research compared the frozen round-98 CLI with successive
candidates and inspected javac's restored mirrors without changing
`ClassfileTypes`. Claude Code integration is unavailable, so the explicitly
authorized direct Astra fallback is used.

Final independent Astra review approved NullChecker blob
`3bc7a2772a5367b762508e7e9198bf3c5607dd43`. Its final 12 additional builds
verified that both nested `List.of` callback holes retain supplemental AXL104,
while fixed SAMs, ordinary nullable lists and expanded fixed-SAM varargs pass.
The preceding focused 60 builds covered wildcard-varargs rejections, generic
identity preservation, null-marked scope controls, the non-null platform root,
and JDK/source compatibility; four exact-output runtime positives passed. No
remaining material blocker was found in the scoped implementation.

Final local `check` passed all 111 tasks in 9m28s: 52 AxlBuild tests,
758 conformance cases, bootstrap/fixpoint and self-host checks, IDE integrations,
Gradle TestKit, Maven and all five library ports. The preliminary full invocation
was deliberately cancelled before scope corrections and is not counted as a
successful run. All eight application audits passed again with the final scoped
CLI under `round99-retained-applications-scoped-final`; the standalone Java-JAR
runtime matched seven lines and its generated Java golden. MkDocs strict build
passed. No hosted CI result is claimed.

## Round 100: concrete lower-bound SAM invocation contracts

A null-marked Java consumer taking `Function<? super @Nullable String,String>`
could invoke a strict String or Object callback with null. Both checker modes
accepted the external-JAR programs and both threw NPE. The same gap affected
nested List inputs, projection from ArrayList to Iterable, expanded varargs, and
identity callbacks whose returned value violated the declared result contract.
Astra retained twelve runtime NPEs across six unsafe cases in the frozen baseline.

A dedicated path now normalizes concrete SAM input lower bounds while keeping
generic joint inference and `openFunctionalInput` unchanged. Inputs and results
must be concrete, with a fixed non-wildcard SAM result. A nullable required root
needs an explicit acceptance contract or a precise behavioral model; an unknown
Java input is not proof. The check runs before nominal projection, so a callback
accepting Object is still checked for null when the consumer supplies String.
Nested shapes are viewed as the callback's accepted supertype: an ArrayList of
nullable Strings can be passed to Iterable of nullable Strings, but cannot lose
its nullable element qualifier. Nested type arguments remain invariant.

Identity keeps root and nested input/result qualifiers coupled. Equality and
nullable comparator factories retain their existing models; exact natural/reverse
order factories and their reversal wrappers have an explicit null-rejecting model.
That strict model avoids confusing a known JDK contract with an opaque generic
Java factory. Stable alias model facts remain separate from callback object type
arguments. Method-level marked-scope exemption is argument-sensitive, permitting
checked expanded varargs without globally permitting actual callback arrays.

Independent Astra review found two unsafe intermediate provenance cases. An
unmarked generic factory's `Function<T,...>` can acquire nullable T from its seed
without declaring that its callback accepts null. Broad restoration removed an
old supplemental rejection and the program threw NPE. The same happened through
an unmarked `Holder<T>.callback` field. Those inputs retain their previous path;
static signature provenance follows assertions, stable inferred/written aliases,
identity witnesses and conditional branches. No initializer value is reevaluated.
Explicit `@Nullable T` and directly instantiated generic input T in a marked
factory remain supported. Reassigned locals conservatively retain the old path.

The last review positive exposed a different intermediate regression: a marked
factory returning a callback with input List<T> lost inferred nested nullability
in the existing general shape machinery. The frozen default program was valid,
but the new checker rejected it. Nested unannotated generic-input inference now
retains its old path, and per-argument eligibility gates the new input checker as
well as annotation restoration. Both seed and parameter controls are retained.
No general binding or shape-inference rule was changed.

The new matrix adds 46 cases/92 builds, bringing the focused callback/Result
matrices to 1,123 builds. It covers String/Object roots, nested projections,
identity in both invariant directions, aliases, constructors, expanded varargs,
JDK models, unknown/proven generic inputs and fields. The prior 38-case/76-build
matrix was rerun after updating the now-supported lower-bound controls. Actual
JAR runtime compilation passed in both modes and matched seven output lines.
Upper/unbounded inputs, generic lower bounds, wildcard results, callback arrays,
outer callback containers and unresolved generic input provenance keep their
previous path; this is not a claim to have solved all Java wildcard contracts.

Direct Astra advisors were used because Claude Code integration is unavailable.
The research and candidate reviews used separate real-JAR frozen distributions.

Final independent Astra review approved NullChecker blob
`07c601fe67b68450e380b0c160a9c7e75249b446`. Fresh verification ran 66
builds: 38 core cases, four marked nested-generic controls, four unknown-generic
cases, six alias/conditional cases and fourteen provenance/strict-comparator
cases. Thirteen successful runtime checks include the restored marked nested
positive returning `ok`. All three material findings were closed; this final
approval supersedes the provisional approval withdrawn during that review.

The pre-existing default mismatch for a fresh root-nullable identity callback
remains an explicit control; a written nullable identity alias passes both modes.
The asserted marked-generic factory positive passes both, while its unasserted
same-owner default mismatch is unchanged from the frozen baseline. Supplemental
checking still delegates ordinary declared-nullable lambda roots to NullAway.

Final local `check` passed all 111 tasks in 9m13s: 53 AxlBuild tests,
759 conformance cases, bootstrap/fixpoint and self-host checks, IDE integrations,
Gradle TestKit, Maven and all five library ports. All eight application audits
passed with the final CLI under `round100-retained-applications-final`; standalone
actual-JAR runtime builds in both modes matched seven lines. MkDocs strict build
passed. The checked NullChecker blob matches the final Astra approval. No hosted
CI result is claimed.

## Round 101: replace root annotation metadata without losing nested contracts

A valid external Java callback with root `@NonNull` and annotated input/result
type arguments could crash supplemental checking with AssertionError. Java 21's
`Type.annotatedType` adds an annotation metadata kind, and `Type.addMetadata`
asserts that the kind does not already exist. Rebuilding nested arguments called
`preserve` first, attaching even an empty annotation metadata entry. Restoring a
later root annotation then attempted to add the same kind again. Distinct
annotations such as Tag and NonNull at one location exposed the same defect.

The shared helper now replaces only the current type's annotation metadata
before attaching its merged annotations. Empty annotation lists leave no empty
entry behind. It does not recursively strip metadata, discard nested arguments,
or mutate the original symbol type. Both leaf annotation restoration and
preservation use this root-only operation; inference and platform policies are
unchanged.

A new TypeMirror-level real-JAR test checks root and nested qualifier locations,
arrays versus elements, wildcard and bound annotations, enclosing/member types,
type-variable returns/parameters, class bounds and interface-only intersection
bound indexes. It also checks repeat stability and unchanged original return and
parameter symbols. The independent Astra structural harness confirmed the same
contracts before the retained test was added.

The integration matrix adds 14 cases/28 builds, bringing focused callback/Result
matrices to 1,151 builds. It covers multiple root annotations, marked valid
contracts, strict-input and nullable-result failures, aliases, repeated calls,
nullable callback assertions and conservative unmarked controls. Invalid programs
now report Axl diagnostics rather than throwing from javac internals. A separate
actual-JAR fixture compiles and matches four output lines in both checker modes.
Unmarked root/result uncertainty can still produce AXL104 without NullAway;
this conservative pre-existing policy was not expanded merely to repair the
metadata crash.

Direct Astra reviewed the exact helper diff, retained structural/integration tests
and runtime fixture with no material finding. Its independent actual-JAR probes
eliminated every baseline metadata assertion while retaining nested contracts,
repeat stability and original symbols. Claude Code integration is unavailable,
so this uses the authorized direct Astra fallback.

Final local `check` passed all 111 tasks in 9m24s: 54 AxlBuild tests,
760 conformance cases, the new structural ClassfileTypes test, bootstrap/fixpoint
and self-host checks, IDE integrations, Gradle TestKit, Maven and all five
library ports. All eight application audits passed under
`round101-retained-applications-final`; actual-JAR runtime builds matched four
lines in both modes. MkDocs strict build passed. ClassfileTypes blob
`20a10db9478c94fb8dd6ce13939fa64787f05e48` matches the reviewed helper change.
No hosted CI result is claimed.

## Round 102: retain the input contract of returned callable values

A fixed consumer can invoke a function returned by a stored callback. Previously,
checking the outer callback did not always check the returned callable's inputs.
For example, a factory of `Function<String,String>` could be passed to a consumer
that calls the returned function with null. The same loss occurred when a String
result was viewed as `Comparable<? super @Nullable String>`, or when the returned
callable was nested inside a container or exposed by a concrete class.

The supplemental checker now projects each returned value to the consumer's
expected owner, restores the SAM's declared parameter annotations, and compares
input roots contravariantly while preserving nested invariant qualifiers. It
follows upper result bounds, concrete type arguments and functional supertypes;
a lower result bound is not evidence about the value returned. Conditional
stored callbacks keep branch-specific checks. This change adds diagnostics and
does not expand platform-value or explicit NonNull trust.

The retained actual-JAR matrix has 31 cases/62 builds in both checker modes,
bringing focused callback/Result matrices to 1,213 builds. It covers nested
functions, stable aliases, assertions, conditionals, String/Comparable, concrete
callback classes, inherited SAMs, callback arrays, sibling record fields,
single/double List nesting, a growing recursive SAM and a growing generic
superclass. Safe matching consumers pass. Existing generic-bound uncertainty
and the default/supplemental invariant mismatch remain explicit controls.
The executable actual-JAR fixture matches four lines in both modes.

Astra's review found an unbounded expansion for a SAM returning
`Loop<List<T>>`. Return traversal now unfolds each SAM owner once per path and
still checks inputs at the repeated view; sibling and finite container traversal
remain separate. A second growing case, `Link<T> extends Box<Link<List<T>>>`,
requires a separate owner guard on declaration-derived supertype expansion.
A safe factory returning `Supplier<F>` with a nullable-input Function bound
also exposed missing binary bound qualifiers. Both actual and expected
type-variable results and signatures with generic SAM results keep their old
path. The latter follows stable aliases and assertion wrappers; the safe bounded
factory is retained as a positive regression.

Arbitrary expanding or rotating recursive proof, generic result/consumer bounds
and fresh lambda/method-reference results retain the previous checking path. Supplemental checking is not a complete replacement for NullAway.

Direct Astra approved the final NullChecker blob
`649bb96263b2d651561790819c0a97b451105098`. Its independent final CLI suite
matched all 36 expected outcomes: eight bounded-factory positives, eight marked
nested/Comparable controls, fourteen inherited-SAM/array/rotation cases, and six
growing-recursion/deep-container controls. The marked unsafe nested and Comparable
programs changed from baseline acceptance to AXL102 in both modes; safe controls
still pass. All three material findings in the narrowed implementation were
closed before approval. A separate 64-case baseline comparison retained every
old status. Claude Code integration is unavailable, so the review uses the
authorized direct Astra fallback.

Final local `check` passed all 111 tasks in 8m 30s: 55 AxlBuild tests,
761 conformance cases, bootstrap/fixpoint and self-host checks, IDE integrations,
Gradle TestKit, Maven and all five library ports. All eight application audits
passed with the final CLI under `round102-retained-applications-final`; the
standalone actual-JAR runtime fixture matched four lines in both modes. The
reviewed source blob is unchanged. MkDocs strict build passed. No hosted CI
result is claimed.


## Round 103: explicit type arguments on qualified method calls

Qualified calls now accept written method arguments, for example
`Collections.emptyList<String>()`, `reader.convert<Result<Item,String>>()`
and `reader?.convert<Item>(source)`. The AST retains these arguments through
normal chains, safe calls, inline calls and `try` lowering. Generated Java uses
`receiver.<Type>method(...)`; written arguments take precedence over inferred
witnesses and generated lambda parameter typing. Java still resolves overloads,
checks ordinary type compatibility and enforces bounds.

The syntax requires a qualifier and a nonempty type list. The method name and
`<` share a line, as do `>` and `(`; the list may span lines. Nested wildcard
arguments remain valid, while a top-level wildcard is not a method argument.
Uppercase call names retain constructor syntax. Bare calls, method references
and pipe stages keep their existing inference. Parser diagnostics, formatting,
IntelliJ parsing, LSP member completion and signature help follow this syntax,
including nested witness commas and ordinary comparison controls.

Early property inference recovers fully written arguments for six resolved
`java.util.Collections` factories with uniform results: emptyList, emptySet,
emptyMap, singletonList, singleton and singletonMap. Arbitrary Java methods keep
the javac inference path. If that inferred type omits nested nullable qualifiers,
write the property type; written arguments do not justify assuming an unmarked
Java factory's result is non-null.

The actual-JAR integration matrix contains 89 cases/178 builds in both checker
modes, bringing focused callback/Result matrices to 1,391 builds. Cases cover
boxing, nullable and nested arguments, inferred properties, static and instance
methods, receiver/method variable shadowing, Axolotl wrappers, Java bounds and
wrong arity, lambdas and stored callbacks, generic forwarding, arrays, varargs,
spread, assertions and mixed open/closed argument lists. The retained executable
fixture checks sixteen output lines in each mode, including safe-call argument
skipping and evaluation order across `try`.

Supplemental checking binds independently concrete written arguments before
value inference. It checks callback inputs and results and keeps borrowed nested
container qualifiers invariant. Fresh outer containers do not make their borrowed
inner containers fresh. Root nullability remains checked for wildcard-containing
arguments and independently closed arguments in mixed lists. Open, wildcard and
raw arguments do not overwrite observed result nullability with non-null proof;
deeper contracts involving them keep the existing path. Ordinary declared
nullable roots still rely on NullAway where the supplemental checker already
did so; `--no-null-checks` is not a complete replacement.

Astra's review found material gaps in hard callback binding, null-array versus
expanded varargs, binary array component qualifiers, nested borrowed containers,
wrapped nullable lambdas, wildcard-containing root arguments and nullable caller
bounds. The retained regressions cover each correction. Scalar and spread
arguments with nullable upper bounds cannot satisfy a closed non-null witness;
covariant stored callback results receive the same check. Explicit NonNull
result projections, non-null upper bounds and checked scalar values remain
positive controls. The local array-copy recovery preserves root uncertainty and
only recognizes exact fresh copies, rather than padding arrays or arbitrary
similarly named methods.

Direct Astra approved the final NullChecker blob
`c5614f8624748537f74df7d5a98c8c85701ff403`, TypeInference blob
`830fdc1e1d8caacbffe74c1550cddd113bd9b26d` and Generator blob
`6ebfcb192dbac989b99f13ad3307e5bbff986c45`. Its final independent
13-case/26-build bounded matrix closed all three nullable-bound paths in both
modes, including a previously accepted covariant Supplier that failed at runtime.
Assertions, non-null bounds and direct/aliased NonNull projections compile and
run with expected output; no-witness controls retain their intended outcomes.
Earlier independent actual-JAR suites covered wildcard roots, wrapped lambdas,
borrowed containers and generic forwarding. Claude Code integration is
unavailable, so each review uses the authorized direct Astra fallback.

The first full check exposed four positive conformance regressions and the same
failure in the jsemver port: a generated type-filter pipe passes `Class::cast` to
an explicitly typed Stream.map. Treating the unannotated cast result as unknown
lost the established input proof. The local reference check now preserves the
sole input's root nullability and platform uncertainty, retaining nested result
qualifiers and nullable-bound checks. New tests keep non-null input and nullable
output positive while rejecting nullable inputs with non-null output witnesses.
Bounded method references also retain explicit positive/negative regressions.
The earlier approval was held until this required-check finding was resolved.
The superseding review independently built and ran all four affected conformance
programs in both modes with exact output matches. Six additional reference builds
retained nullable-input rejection, non-null-input acceptance and nullable-bound
method-reference rejection. Astra approved the corrected exact blob with no
unresolved material finding.

Final local `check` passed all 111 tasks in 8m47s: 56 AxlBuild tests,
762 conformance cases, bootstrap/fixpoint and self-host checks, IDE integrations,
Gradle TestKit, Maven and all five library ports. The compiler, LSP and IntelliJ
suites passed 129, 277 and 266 tests respectively. All eight application audits
passed again with the corrected final CLI under
`round103-retained-applications-cast-final`; the executable actual-JAR fixture
matched sixteen output lines in both modes. MkDocs strict build passed. The
reviewed source blobs are unchanged. No hosted CI result is claimed.


## Round 104: Result context for explicitly typed Java callbacks

A practical asynchronous batch used qualified method arguments to compose
CompletableFuture factories, thenApply, thenCompose and handle. The chain worked
without `try`, and an equivalent callback stored as a typed Function worked with
it. But `thenApply<Result<Int,String>>({ text -> val n = try parse(text); ... })`
reported AXL006 despite its explicit callback result. Astra independently
reproduced this boundary before implementation.

The checker now asks Java metadata which method type variable the functional
argument returns directly. The query handles public non-vararg methods, static
and instance calls, inherited SAMs and the written method generic arity. Each
matching functional candidate contributes an index or a negative unknown; all
must identify a written plain Result before the lambda can propagate Err.
Nullable SAM returns and projections, nonmethod variables, nested wrappers and
unknown results do not establish that context. A Result witness on thenCompose
does not change its callback's CompletionStage result into Result.

The shared descriptor lookup retains the existing lambda-input model. This change
neither infers new Java lambda input types nor establishes non-null trust.
Receiver-class-only callback results and unsupported metadata keep the old
restriction. Raw owner names remembered for inferred factory locals and aliases
are used only for this callback-context query, not as inferred type/nullness
proof. Generic Axolotl callees substitute their existing written/receiver bindings
when determining whether a callback returns Result, without adding value-based
inference to that decision. Bootstrap Java was regenerated from Axolotl sources.

The retained actual-JAR matrix has 20 cases/40 builds, including inherited and
second method variables, inferred factory/constructor receivers, aliases,
parentheses, implicit it, arrowless Suppliers and outer-it capture. Negative
cases require AXL006 for nullable SAM returns/projections, nullable witnesses,
conflicting functional overloads, ordinary results and thenCompose. Source and
binary metadata tests retain nullable and unknown alternatives; JDK descriptor
and cached-answer checks pass. This brings focused callback/Result matrices to
1,431 builds.

The executable conformance application records virtual-worker execution, domain
errors, exceptions, transform/flatten/recovery counts and ordered results. Two
controlled futures complete in reverse order without timing assumptions. A
normal, null and exceptional handle input exercise callback-local propagation.
The retained Python audit models four batches of 212 inputs in each checker
mode, 424 inputs in total, using independent integer parse/overflow rules and
exact callback counts. Both modes keep strict null checking enabled; the
supplemental mode alone is not a complete replacement for NullAway.

Root review found an incorrect assumption that every arrowless lambda had one
implicit parameter. The callback count now follows the existing declareIt rule:
create it only when the body mentions it and no outer local it exists. Arrowless
Suppliers and captured outer it are retained positives. The initial full check
was stopped before completion to apply this correction and regenerate bootstrap;
no successful full result is claimed for that intermediate code.

The first completed full check passed all compiler, conformance and integration
checks except the new documentation example, which referenced half without its
definition. The example now includes the helper and compiles independently;
this correction changes documentation only. The clean rerun below verifies it.

Direct Astra reviewed the bounded metadata design and independently reproduced
the original failure and typed-Function control. Its actual-JAR controls cover
a two-level inherited SAM with correct Ok/Err output and a conflicting inherited
functional overload that retains AXL006. It built and ran the retained twelve-line
conformance scenario in both modes. After the count correction, independent
runtime controls cover arrowless Supplier success/short-circuit, captured outer
it and ordinary implicit-it thenApply in both modes, without the unreachable
marker. No material finding remains in the reviewed implementation.

The reviewed final Checker source blob is
`298209083c05e2dc30610e0408f5ead52dcd5b43`, generated bootstrap blob
`2844aa5618deb4c587133792366ed94326e9e504`, JavacClasses blob
`9c334d2ab87c0f1b815b85a526fa35a611b70ad0` and JavaClasses blob
`0e5658f3ffeeb629da7204a4b277c041526f3d43`. Claude Code integration is
unavailable; this uses the user-authorized direct Astra fallback for the round.

Astra issued final round approval after independently confirming the successful
full check and unchanged reviewed blobs. The approval supersedes the earlier
provisional reviews and covers the arrowless-lambda correction, fixture, audit
runner and self-contained documentation example. No material finding remains.

Final local `check` passed all 111 tasks in 3m39s (28 executed, 83 up-to-date):
57 AxlBuild tests, 763 conformance cases, ten JavacClasses tests and all eight
documentation-example pages. Bootstrap/fixpoint, self-host, IDE integrations,
Gradle TestKit, Maven and all five library ports passed across the completed
checks. All eight application audits passed with the final CLI under
`round104-retained-applications-count-final`; the four-batch callback audit passed
424 inputs across both modes under `round104-callbacks-count-final`. MkDocs
strict build passed. No hosted CI result is claimed.


## Round 105: editor parity for typed Result callback contexts

The Java metadata query added in round 104 was implemented in JavacClasses but
not in IntelliJ's PsiJavaClasses or the reflection fallback. A retained PSI test
first failed with an empty query result where the compiler gave method parameter
index zero. The same callback could therefore build correctly and still receive
AXL006 while typing in the IDE.

PsiJavaClasses now implements the query through the module Java model and its
existing cache/invalidation mechanism. It preserves every matching public
non-vararg candidate, including unknown and nullable results, checks method
variable identity rather than its name, and shares the existing functional
interface descriptor/substitution logic. Source and compiled JAR contracts cover
inherited SAMs, method/class variable shadowing, second method variables,
nullable return annotations, direct/covariant nullable projections, nested
results, generic SAM exclusions and conflicting overloads. Source-edit and
library-root changes invalidate cached answers. Highlighting accepts a valid
Result callback and still rejects a callback returning an ordinary Int.

A cold source test exposed a PSI source-stub limitation: getting a parameter type
directly could omit a nested type-use annotation before its syntax was loaded.
The query now reads the parameter's type element before substitution. Cold
source and JAR tests retain nullable inherited result projections as negative,
while an unrelated nullable callback input does not block a non-null result.
No custom annotation-name scanning or broad diagnostic suppression was added.

The reflection fallback is deliberately limited to real platform classes: both
bootstrap/platform loader identity and a named java/jdk module must match for the
queried class, method declaration, functional interface and inherited SAM path.
This matters because ReflectedClasses accepts arbitrary class loaders, and
reflection cannot observe CLASS-retained nullable annotations of their libraries.
Those retain unknown context until the javac or PSI model is available. Existing
reflection lambda-input inference was not expanded. Tests also verify that an
application class is not initialized while its unsupported metadata is queried.

Astra's independent comparison found an alias collision in Function.compose:
recursively following a receiver variable through a callback interface's keys
mistook it for the method variable. Each inheritance hop now substitutes once,
leaving free receiver variables intact. Function.compose is retained as a
negative and andThen plus inherited BinaryOperator as positives. The corrected
reflection model matches JavacClasses on all 2,336 independent JDK queries across
20 representative owners, including 190 nonempty callback contexts. The compiled
fixture's direct nullable, nested, ordinary inherited and overload controls also
match javac. A later control found an existing backend limitation:
NullableChild<X> extending Step<@Nullable X> in a compiled JAR gives a negative
PSI context, but JavacClasses loses that inherited CLASS_EXTENDS qualifier and
reports the method variable. ClassfileTypes currently restores method signatures
and bounds, not annotated class supertypes. The correct PSI negative is retained;
this round does not add annotated-supertype recovery to the backend or claim
universal binary-qualifier parity. The concrete mismatch is recorded for follow-up.

LSP diagnostic controls confirm the already-working Javac-backed path: valid
explicit Result callbacks produce no diagnostics and ordinary-result callbacks
retain AXL006. No Checker, Generator, NullChecker or bootstrap source change was
needed in this round.

Direct Astra approved the completed scoped implementation after reviewing exact
ReflectedClasses blob `fc8f39665bc6e3fe83d1cad44714d2b858f4e2d2` and
PsiJavaClasses blob `ac96fed6c5468ae485c018757b01b1d40b7b5ad9`, the cold-query
regression and compiled fixtures. It independently checked the corrected JDK
metadata comparison and the deferred backend distinction, with no unresolved
material finding. Claude Code integration is unavailable, so the round uses the
user-authorized direct Astra fallback.

Final local `check` passed all 111 tasks in 9m54s (51 executed, 60 up-to-date):
130 compiler tests, 271 IntelliJ tests, 278 LSP tests, 57 AxlBuild tests and
763 conformance cases. The nineteen PSI-model tests include the nullable
projection queried first, without warming another method's annotation context.
Bootstrap/fixpoint, self-host, Gradle TestKit, Maven and all five library ports
passed. All eight application audits passed under
`round105-retained-applications-final`; the callback audit passed 424 inputs
across both modes under `round105-callbacks-final`. MkDocs strict build passed.
The reviewed production blobs are unchanged. No hosted CI result is claimed.


## Round 106: retain inherited Java callback result qualifiers

The remaining round-105 mismatch was reproduced in an actual-JAR test:
NullableChild<X> extends Supplier<@Nullable X>, but the Java metadata query gave
a non-null result-variable context. Both checking modes consequently accepted
`try` in a callback that the plain-Result-context policy should reject. The
retained regression first failed in both modes with no diagnostics.

The loss had two causes. ClassfileTypes did not restore CLASS_EXTENDS attributes
(superclass index 65535, interfaces indexed from zero). In addition, javac's
public directSupertypes facade removes argument annotations, and source
substitution can drop annotations on type-variable occurrences. Reading class
attributes alone therefore cannot preserve a qualifier across multiple edges.

The callback-context query now walks metadata-preserving internal javac supertype
views, restores declaration-site annotations and overlays them structurally.
A substituted type variable is one replacement root, so an inner-class argument's
root qualifier is not misplaced on its enclosing type. Existing actual metadata
is retained, including nested qualifiers. Each path is visited separately until
the SAM's declaring owner; all views must agree before one method-variable index
is returned. A nullable branch rejects the context regardless of diamond order.
Root annotation union is deliberately conservative: restored NonNull cannot
erase observed Nullable, and conflicting projections do not authorize `try`.

The traversal creates new type views without assigning shared symbol, superclass
or interface fields. Existing Java lambda-input inference retains its original
descriptor path. No NullChecker, Generator or Axolotl/bootstrap change was made.
Internal Types access is guarded by api/code/util exports and released with its
JavacClasses context. The public-API fallback remains available without those
exports; full inherited annotation recovery uses the supported compiler exports.
Guards run before referencing internal TargetType enum constants.

A structural regression also exposed an older enclosing-type loss: public
getDeclaredType ignores a supplied non-parameterized enclosing view. The helper
now rebuilds that view with an immutable ClassType while retaining root metadata.
Tests cover non-generic and raw generic owners, the previous parameterized-owner
case, multiple annotations, nested arguments, repeat stability and unchanged
original symbols. Structural tests compile with the same javac internal exports
as the implementation, using the existing JDK 21 toolchain.

The expanded actual-JAR callback-context matrix contains 31 cases/62 builds,
adding eleven cases/22 builds to the retained round-104 matrix. It covers
one/two-level nullable inheritance, argument permutation, a secondary interface,
raw callbacks, both diamond orders, a plain positive diamond, NonNull-only
positive and conflicting projections. Java-source metadata controls retain
nullable one/two-level results. A separate child JVM with no inherited compiler
exports successfully queries an ordinary JDK callback context. Structural tests
check superclass/interface index separation and root-versus-enclosing placement.

Astra independently confirmed both loss mechanisms, classfile target indexes and
the non-parameterized enclosing-type defect. Its final installed comparison
matched all 2,336 JDK queries/190 nonempty contexts and recovered the previously
missed compiled nullableChild result as negative. All prior fixture controls
remained stable. A bounded 4/8/12-level diamond probe completed with positive
contexts; this is a termination control, not a general performance benchmark.

Direct Astra approved final ClassfileTypes blob
`4f05a4115945cb2a91aad80eef272d441e9c047a` and JavacClasses blob
`65919df82def6694b43fd659fabbd41d1f37f0d7` after reviewing the exact diff,
independent probes, restored metadata layouts and final verification. No material
finding remains. Claude Code integration is unavailable; the round uses the
user-authorized direct Astra fallback.

Final local `check` passed all 111 tasks in 8m43s (45 executed, 66 up-to-date):
57 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, including the no-exports child JVM. Bootstrap/fixpoint,
self-host, IDE integrations, Gradle TestKit, Maven and all five library ports
passed. All eight application audits passed under
`round106-retained-applications-final`; the callback audit passed 424 inputs
across both modes under `round106-callbacks-final`. MkDocs strict build passed.
Reviewed production blobs are unchanged. No hosted CI result is claimed.

## Round 107: inherited Java value contracts

Round 106 repaired callback result-context discovery. This round exercises the
separate value checker: passing or storing an instance of an inherited Java
functional interface as `Supplier<String>`. An actual JAR whose `Maybe<T>`
extends `Supplier<@Nullable T>` previously passed the supplemental checker.
More seriously, a diamond with an unmarked interface listed before the nullable
interface compiled in both modes and then threw NullPointerException in a
consumer. Reversing the interfaces changed the default-mode result.

The value projection now restores CLASS_EXTENDS declaration metadata before
binding type variables and joins all reachable target views. Each branch has
its own cycle guard. Nullable branches cannot disappear behind a first matching
interface. A NonNull projection replaces only its type-variable root and keeps
nullable nested data. Raw declaration projections remain separate evidence for
what javac and NullAway can see; restored metadata is not used to suppress a
supplemental diagnostic on the assumption that NullAway already checks it.

Explicit generic constraints no longer return early merely because javac's
inferred type already shows the mismatch. Astra found that the diagnostic
collector exists even with NullAway disabled; its presence cannot establish that
NullAway runs. Existing diagnostic deduplication still filters overlapping
NullAway errors. Ordinary nullable-root delegation remains outside this change:
the retained direct Supplier control rejects in default mode, while the binary
supplemental-only control still compiles. The corresponding source control
already rejects without NullAway. Supplemental checking is not a replacement
for the full default checker.

The retained matrix contains 22 cases across source/JAR and enabled/disabled
NullAway, for 88 builds. It covers one/two-level inheritance, both diamond orders,
explicit stores and consumers, aliases, direct controls, nested nullable data,
valid NonNull projections, nullable consumers and safe-navigation fallbacks.
All 32 accepted safe controls also execute and assert their returned strings.
No Axolotl compiler source, bootstrap or runtime descriptor changed.

Astra independently reproduced the mixed-diamond default-mode NPE and the valid
NonNull projection's false positive, and checked eight installed CLI controls.
Its bounded repeated-diamond stress probe passed at 4/12/18 levels (1.10/1.38/5.44s).
The traversal enumerates inheritance paths; this pathological probe is not a
compiler throughput benchmark or a general scalability guarantee. No caching
redesign was added without a practical regression. Claude Code integration is
unavailable, so this round uses the user-authorized direct Astra fallback.

The first full check exposed two existing safe lower-wildcard cases that had
relied on the removed early exit. The comparison now permits a nullable root
for `? super B`, recursing into B to retain nested invariance. Paired source/JAR
regressions accept `List<String?>` as `List<? super String>` and reject nested
`List<List<String?>>` as `List<? super List<String>>`. Upper bounds do not gain
nullable roots. The old nullable-to-strict callback control is now accepted in both modes;
its previous supplemental-only rejection was the same lower-wildcard error.
The nested-invariance negative uses an explicitly typed local. A separate probe
showed that the supplemental checker loses a deep nullable annotation on the
binary factory's `List<List<@Nullable String>>` return before this comparison;
the default checker rejects the mismatch. That independently observed binary
return-metadata gap is retained for the next round, not claimed fixed here.

A second full run exposed an inference/trust boundary when the lower-wildcard
rule was applied globally. The final rule is confined to explicit value-shape
comparison. Callback inference keeps its previous wildcard treatment, and strict
Java provenance checks keep the original target shape. An unknown nested
callback remains rejected. Unknown-input callback controls now report AXL104
before their former AXL102 because the generic provenance check runs first; those
controls accept either error and retain their previous acceptance/rejection expectations.

Final local `check` passed all 111 tasks in 8m17s (43 executed, 68 up-to-date):
58 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle
TestKit, Maven and all five library ports passed. All eight application audits
passed under `round107-retained-applications-verified`; the callback audit passed
424 inputs under `round107-callbacks-verified`. All 33 files in the staged CLI
used by these audits match the final installDist by SHA-256. No hosted CI result
is claimed.

Direct Astra approved the final implementation after reviewing the exact diff,
independent JAR probes, all material fixes and final check/audit evidence.
Approved production blobs: NullChecker
`b25788b4c5ae5942140a6ea31ccb3c171260a3d8` and ClassfileTypes
`d6216a4a90591a194545e09f0277b127721ee603`. No material review finding remains.
MkDocs strict build passed after the final audit notes.

## Round 108: binary Java method result qualifiers

Round 107 recorded a separate gap before the generic value comparison: a Java
JAR method returning `List<List<@Nullable String>>` lost its deep qualifier in
the general method-result shape. Passing it directly to a non-null consumer or
a lower-wildcard target compiled without NullAway. Default checking and Java
source controls rejected it. An explicitly typed nullable local exposed the
expected constraint and had served as round 107's comparison-only control.

The general call-shape path now reads ClassfileTypes.returned for binary methods,
then applies the existing declaredShape analysis with the existing receiver and
method bindings. Source methods keep their source mirrors. This reuses the
metadata recovery already used by callback-specific analysis. Strict provenance
for unannotated Java and the existing runtime/JDK models remain in their existing
paths; no blanket conversion from unknown Java data to non-null data is added.

A retained source/JAR matrix has eleven cases/44 builds across default and
supplemental-only checking. Seven unsafe cases cover direct consumers, lower
bounds, typed stores, aliases, occurrence-annotated generic returns, inherited
receiver bindings and nullable arrays. All seven binary supplemental controls
compiled before the fix. A valid `@NonNull T` projection with a nullable written
method argument was falsely rejected in the same mode and now compiles.
Four safe cases execute in all variants (16 runs), checking non-null data,
nullable data with a fallback, an upper-wildcard view and the non-null projection.

Callable-containing return types keep the existing callback-specific recovery
path. Their input permissions require variance-aware analysis and cannot be
joined as ordinary produced values. Round 107's direct nullable-root delegation
control therefore retains its existing expectations. Supplemental checking is
not a replacement for NullAway. No runtime descriptors, Axolotl compiler sources or bootstrap changed.
Claude Code is unavailable; the round uses the user-authorized direct Astra
advisor fallback.

Astra independently compared 68 baseline builds with 68 post-fix builds, using
source/JAR variants in both modes. Exactly ten acceptance changes were observed,
all in binary supplemental mode: nine unsafe paths now reject and one valid
explicit NonNull projection now accepts. Its probes also cover generic identity
forwarding, an upper-wildcard dereference, requireNonNull preserving nested data,
unknown Java provenance and existing JDK behavior. All source/default outcomes
were stable. Twenty-four accepted post-fix controls executed with the expected
result. A baseline unsafe consumer was separately executed and threw NPE, proving
the lost annotation could reach a failing program.

The first full run found a mutable-callback regression from applying restored
qualifiers to every general result shape. Nullable input permission from an
initializer survived an assignment of a strict-input callback because ordinary
value shapes join with OR. Astra reproduced a runtime NPE for both a direct
callback and a callback nested in a returned List, showing that excluding only
functional roots would be insufficient. General recovery now excludes return
types containing functional interfaces, recursively through declared arguments,
arrays and wildcard bounds, using the existing containsFunctionalType helper.
The established callback path remains responsible for those contracts. The old
direct reassignment negative and a new nested-list reassignment negative must
both reject. A general mutable callback variance redesign is outside this round.

Additional baseline source controls show that direct and List-nested callback
reassignment already compiled without NullAway before this round; default mode
rejects the unsafe assignment. The guard preserves existing binary callback
behavior and does not repair this separate source supplemental gap. It is
retained for follow-up rather than claiming callback source/JAR parity.

Astra reran all 68 ordinary-result cases on the final guarded CLI, plus eight
source/JAR/mode mutable callback cases. All outcomes matched the scoped change;
both direct and nested binary reassignment controls reject in both modes. The
same 24 safe final executions returned their expected result. Earlier unguarded
verification is superseded by these final guarded runs.

Final local `check` passed all 111 tasks in 9m46s (44 executed, 67 up-to-date):
59 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle
TestKit, Maven and all five library ports passed. All eight application audits
passed under `round108-retained-applications-verified`; the callback audit passed
424 inputs under `round108-callbacks-verified`. All 33 files in the final
installDist match the audited `round108-cli-verified` by SHA-256. No hosted CI
result is claimed.

Direct Astra approved final NullChecker blob
`c2282a523b6c26c86f36bf0128e99d5d50898327` after reviewing the guarded diff,
independent final probes, full-check reports and distribution/audit hash match.
The material mutable-callback finding was addressed by the scoped guard and
retained nested regression. No material review finding remains. MkDocs strict
build passed after the final audit notes.

## Round 109: mutable callback input contracts

Round 108 independently found a pre-existing supplemental-checking gap with Java
source callbacks. After `var cb = nullableCallback(); cb = strictCallback()`,
ordinary Shape::or merging retained the initializer's nullable-input permission.
Passing cb to a consumer that calls it with null compiled without NullAway and
threw NPE. A nested List and a callback returning another callback exposed the
same boundary. A strict initializer assigned a nullable-input callback only on
one branch also acquired permission on the untouched branch; a zero-iteration
loop could do the same. Checking only narrowing assignments cannot fix it.

Inferred locals now snapshot their initial shapes. Every assignment compares
concrete callable input contracts in both directions before ordinary shape
merging, using the existing recursive returnedCallableMismatch analysis. This
reuses array, container, returned-callback and callable-supertype handling and
its recursion guards. The snapshot is separate from current monotone shapes:
loop inference performs nonreporting scans, so a later reporting scan must not
compare against an already widened permission. putIfAbsent preserves the first
snapshot across repeated declaration scans and enhanced-for bindings.

This is a bounded invariant-input policy, including assignments that widen
callback input acceptance safely in isolation. Such input-contract changes are
rejected even if that particular local is never called with null. Same-input
callbacks remain mutable. Ordinary data and callback output nullability keep
their existing OR merging; scalar output covariance is not treated as an input
contract change. Generic-result/type-variable layouts keep the helper's existing
boundary. No new binary annotation recovery is added, and the round-108 guard
for callable-containing Java result types remains in place.

The retained matrix has seventeen cases/68 source/JAR builds across both modes.
Typed Axolotl aliases preserve qualifier evidence equally for source and binary
factories; before this change fourteen supplemental variants of seven input
change cases compiled. Direct, nested, returned-callback, branch and loop cases
now require a nullness error. A deliberate unused input-widening case retains
the conservative policy. Four same-input positive cases compile in all four
variants; three output/data-widening positives retain their supplemental-only
acceptance while default mode keeps its existing generic invariance checks.
All 22 accepted builds execute with both flag values (44 executions). Negative
controls still reject nullable outputs or ordinary nullable data at non-null
consumers.

Astra independently reproduced five baseline source NPEs, including the untouched
branch and zero-iteration loop. Its unaliased Java-source/JAR controls retain
binary erasure as a distinct baseline boundary. Claude Code integration is
unavailable, so this round uses the user-authorized direct Astra fallback.

Astra independently reran 28 direct-factory source/JAR supplemental builds.
All six previously unsafe source cases reject; JAR outcomes are unchanged, and
safe source controls remain accepted. Additional probes cover callback arrays,
a concrete callback class, loop-local declarations and conditional assignments.
Arrays, concrete classes and loop-local input changes compiled at baseline and
now reject with AXL102. Their same-contract controls remain accepted. Enhanced-for
bindings are already immutable and rejected earlier with AXL008; the snapshot
site there is defensive. Ten independently accepted source controls executed
and returned their expected result. Astra reviewed the bounded invariant-input
policy and found no material correctness issue.

Final local `check` passed all 111 tasks in 9m28s (44 executed, 67 up-to-date):
60 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle
TestKit, Maven and all five library ports passed. All eight application audits
passed under `round109-retained-applications-final`; the callback audit passed
424 inputs under `round109-callbacks-final`. All 33 files in installDist match
the audited `round109-cli-final` by SHA-256. No hosted CI result is claimed.

Direct Astra approved final NullChecker blob
`c2b4c1706221d428babd6957154ca450773a17c7` after reviewing the exact diff,
independent baseline/post-fix probes, positive executions, full suite reports,
application/callback evidence and complete distribution hash match. No material
review finding remains. MkDocs strict build passed after the final audit notes.

## Round 110: conditional nested callback inputs

The round initially investigated lifting round 108's callable-result recovery
guard after round 109 repaired mutable assignments. Independent Astra challenge
found a different, pre-existing default-mode hole: selecting a nullable-input
callback List on one branch and a strict-input List on the other, then invoking
the selected callback with null. Shape::or retained permission from one branch.
The same issue affected callbacks returned by Supplier, Java callback arrays,
concrete callback classes and functional intersection bounds. Actual JAR/default
programs compiled and threw NPE. Guard removal was therefore abandoned; the
round repairs conditional comparison while retaining that guard.

Conditional scanning now compares concrete callable contracts before the ordinary
value shapes merge. Concrete arms of nested conditionals are inspected separately
under their branch flow state, avoiding an intermediate OR that could erase the
comparison evidence. Each arm is projected to a common owner while retaining its
actual instantiated type arguments for recursive comparison. Intersection bounds
are checked separately. A functional whole-expression root retains the existing
contextual input checker, while its nested callable result is compared here;
functional bounds inside an intersection receive the whole-contract comparison.
Lambda and method-reference parameter inference stays on its existing path.

Stable inferred aliases recover only new binary qualifier differences, retaining
the alias's declaration-time inference and root nullable/platform flags. Recovery
requires the same erased initializer layout and does not reinterpret written
alias types. A typed List alias of a class with reordered generic arguments must
not acquire an unused type argument's callback permission. Mutable inferred aliases
and stable chains reaching them defer rather than treating erased annotations as
proof of a strict input. Existing array qualifier recovery is unchanged.

The retained matrix has 22 cases/88 source/JAR builds across both modes. Nine
negative cases cover both branch orders, stable aliases, returned callbacks,
arrays, concrete callbacks, unrelated container implementations, functional
intersections and a nested conditional tree. Safe controls cover compatible
contracts, scalar nullable results, ordinary nullable data, typed/reordered
aliases, direct reordered classes, mutable aliases and a null arm. Seven safe
controls preserve their baseline binary supplemental rejection rather than
claiming new callback metadata recovery. All 45 accepted builds execute with
both flag values (90 executions). Existing root contextual callback suites also
pass in the focused run.

Astra identified two candidate false-positive risks before final verification:
positional annotation recovery through a written alias with reordered arguments,
and asymmetric recovery of a mutable alias whose input contract did not change.
The dedicated stable-inferred recovery path addresses both; the original array
helper remains unchanged. A separate pre-existing ordinary conditional value-shape
issue rejects a reordered-class result passed to an otherwise safe strict
consumer. It reproduces on the baseline compiler and is outside this contract
comparison change; the retained safe control invokes the callback directly,
matching the independently accepted baseline path.

The comparison uses the existing returnedCallableMismatch recursion boundary.
Generic-bound callback layouts and mutable inferred alias recovery remain
explicitly deferred; the round does not claim complete conditional source/JAR
parity. General binary recovery still excludes callable-containing return types.
Claude Code integration is unavailable; this round uses the user-authorized
direct Astra advisor fallback.

Astra independently compared 124 paired baseline/candidate source/JAR/mode
builds. Exactly 26 variants changed from acceptance to rejection across eight
unsafe layouts; no previously rejected program became accepted, and every safe
baseline outcome was preserved. All 57 accepted safe variants executed with
their expected result. Each of the eight repaired actual-JAR/default layouts
was separately executed on the baseline compiler and threw a callback NPE.
The independent matrix retains generic-bound and mutable-alias negative
boundaries unchanged, rather than counting them as repaired.

Final local `check` passed all 111 tasks in 10m46s (42 executed, 69 up-to-date):
61 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle
TestKit, Maven and all five library ports passed. All eight application audits
passed under `round110-retained-applications-final`; the callback audit passed
424 inputs under `round110-callbacks-final`. All 33 files in installDist match
the independently reviewed and audited `round110-cli-candidate` by SHA-256.
No hosted CI result is claimed.

Direct Astra approved final NullChecker blob
`b188e14b5bd8e460971307be0a6999a01a131b91` after reviewing the exact diff,
independent paired probes and baseline NPEs, positive executions, full-suite
reports, application/callback evidence and complete distribution hash match.
The alias-layout and mutable-alias review findings were addressed without
broadening binary recovery. No material review finding remains in the scoped
implementation. MkDocs strict build passed after the final audit notes.

## Round 111: conditional generic layout projection

Round 110 recorded an ordinary value-shape problem outside its callback-contract
comparison. For Java `Reverse<A,B> extends ArrayList<B>`, a conditional choosing
Reverse or List ORed their argument vectors by position. Unused A occupied the
List element slot while real B could be ignored. This both falsely rejected a
safe strict callback consumer and admitted a nullable-input consumer of a strict
callback; source both modes and JAR/default builds compiled and then threw NPE.

A separate ordinary-data example needed no callback: Reverse<String,@Nullable
String> containing null, selected against List<String>, passed a non-null List
consumer. Astra reproduced compilation and runtime NPE in all four source/JAR
and enabled/disabled-NullAway variants. Nested List<Reverse<...>> controls also
failed, so an outer-owner-only correction would be insufficient.

Each conditional branch now recursively projects its shape from its actual
nominal layout to the common layout before OR. The actual supertype view supplies
source argument layouts; recursion then aligns each argument with the target
argument, including nested owners, bounds and arrays. Nullable and fromJava flags
remain attached to the original value root. A null arm contributes no child
argument facts. Same-layout values keep their original shape, including the ANY
inference sentinel. Unresolved/cyclic layouts, open inference and multiple
parameterized intersection bounds retain the legacy whole-conditional fallback.

Shape has one positional vector. For an intersection with exactly one
parameterized bound, that bound now supplies its explicit argument layout
consistently in shapeOf, shapeFromJava and shapeAs. asSuper searches all bounds.
shapeAs projects each bound to the same requested owner before combining views;
incoming slots apply only to the primary bound. Independent zero-argument bounds
retain their declared generic supertype annotations, so a fixed nullable Function
contract cannot borrow the unrelated Carrier<T> payload's slot. Independent
parameterized bounds are not merged into one invented vector.

The retained matrix has sixteen cases/64 source/JAR builds across both modes.
It covers safe and unsafe callback/data consumers, nested reordered owners,
actual nullable elements, compatible nullable targets, explicit nullable contexts
with a null arm, a primary Carrier<T> plus a separate fixed Function bound, and
foreign Java provenance. The provenance control asserts the container root
before checking its unknown child argument, so root proof cannot mask a dropped
fromJava flag. The default null-context negative may report javac's specific
nullability mismatch instead of AXL102; only that diagnostic alternative is
accepted. All 38 accepted builds execute under both flag values (76 executions).

The earlier intersection-safe callback control now also compiles in binary
supplemental mode: its fixed class/interface contract survives projection. Its
expected result changes to acceptance in all four modes. General binary return
recovery still keeps round 108's callable guard; no runtime descriptors,
Axolotl compiler source or bootstrap change is included.

Astra challenged the initial root-only projection, independently reproduced the
nested callback NPE and the all-four-mode ordinary-data NPE, and required the
explicit intersection representation strategy. Claude Code is unavailable;
this round uses the user-authorized direct Astra fallback.

Independent edge probes retain a concrete deferred two-parameterized-bound
case: `Carrier<List<@Nullable String>> & Supplier<List<String>>` passed to a
non-null Carrier payload consumer compiles in binary supplemental mode and
throws NPE. The preserved round-110 baseline has the same outcome; the other
three modes reject. Fallback is compatibility behavior, not a null-safety proof.

Astra's final candidate core matrix has twelve accepted safe builds and four
rejected nested-unsafe builds; the ordinary actual-null case rejects in all four
modes after all four baseline modes compiled and threw NPE. Its separate 32-build
candidate/baseline edge comparison executes accepted programs under both flags.
Only the intended safe one-bound binary supplemental intersection changes
acceptance in that edge comparison. Open inference and recursive Comparable<T>
controls retain outcomes and terminate. The mixed generic-bound/concrete safe
callback false rejection also reproduces on the baseline and remains deferred.

Final local `check` passed all 111 tasks in 11m02s (43 executed, 68 up-to-date):
62 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle
TestKit, Maven and all five library ports passed. All eight application audits
passed under `round111-retained-applications-final`; the callback audit passed
424 inputs under `round111-callbacks-final`. All 33 files in installDist match
the independently reviewed and audited `round111-cli-candidate` by SHA-256.
No hosted CI result is claimed.

Direct Astra approved final NullChecker blob
`66e56167a11e49cd4cd11fa8db8edc44d528fe56` after reviewing the exact diff,
independent baseline/candidate runtime probes, edge comparisons, full-suite
reports, application/callback evidence and complete distribution hash match.
No material review finding remains in scope. The deferred fallback is recorded
without claiming null-safety. MkDocs strict build passed after the final notes.

## Round 112: independent shapes for intersection bounds

Round 111 recorded a binary supplemental-mode NPE for a value whose inferred
intersection combined `Carrier<List<@Nullable String>>` and
`Supplier<List<String>>`. A single positional argument vector could not
represent both contracts. This round stores each intersection bound's argument
shapes under its own declaration owner; intersections have no shared positional
vector. Ordinary declared and array shapes retain their existing representation.

Shape joins, inference masks, qualifier restoration, comparisons and root-only
copies preserve the owner views. Projection selects the requested bound and
aligns its actual supertype arguments before combining values. Conditional
branches, inferred assignments and generic bindings use the same layout rule.
Unsupported projections involving owner-tagged shapes produce a diagnostic
instead of retaining an unrelated positional proof. The frozen initial callback
contract checks each expected intersection bound independently.

Independent review found additional write paths: inferred generic cells accepted
nullable payloads through a field assignment, setter, generic two-argument pick
and supplier callback. The retained negative controls cover all four paths,
with matching safe writes. Written type constraints retain intersection layouts;
callback result constraints project whole intersections. Static generic container
writes also retain invariant method-variable layouts, and compound fields use
their instantiated member types. Each generic argument
contribution is aligned before joining, including the previously unconnected
BindingShapes dispatch that both Astra and the new matrix caught. Callback
consumers use the normalized value layout while inference masks retain their
original layout. Method-reference failure keys distinguish individual argument
contributions, so a later successful projection cannot clear another one's error.

Frozen callback checks compare both directions in the same local intersection
layout. Their independent metadata snapshot follows stable intersection and
concrete producer aliases and root assertions; mutable value shapes do not
acquire that metadata. Reassigned aliases retain the existing recovery boundary.
The first broad check exposed numeric Elvis and heterogeneous-list regressions:
primitive arguments now box before projecting to javac's inferred reference
intersection. Existing conformance and JWT-port cases cover that behavior.

The retained 36-case matrix checks 144 builds from source Java and real classfile
JARs with NullAway enabled and disabled. All 68 accepted builds execute with both
flag values (136 executions). It includes both interface owners with nullable payloads
swapped, reversed branches, aliases, root assertions, identity and List transport,
mutable locals, generic stores, frozen callback inputs in both directions and
unknown Java child provenance after a root assertion. The safe unrelated-owner
mutable-local control remains rejected by the default NullAway path and is
accepted only by the supplemental path; this round does not claim complete
replacement checking for `--no-null-checks`. General binary callback return
recovery retains round 108's guard. No public runtime API or descriptors change.

Claude Code is unavailable in this environment. The user-authorized direct
Astra advisor reviewed the design and implementation and ran independent
baseline/candidate probes. Eight final independent scoped cases on source SHA-256
`9c9ffc1ca822da58091b9aa93d38f990b65992ac0993c4ff004c152947f70ad5`
match expectations: three safe alias/assertion cases execute with both flags,
three unsafe contract changes and both generic/nested-field writes reject.
Final local `check` passed all 111 tasks in 9m55s (42 executed, 69 up-to-date):
63 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle
TestKit, Maven and all five library ports passed. All eight application audits
passed under `round112-retained-applications-v2-final`; the callback audit passed
424 inputs under `round112-callbacks-v2-final`. All 33 files in installDist match
the reviewed and audited `round112-cli-candidate` by SHA-256. No hosted CI result
is claimed.

Direct Astra approved final NullChecker blob
`6f402101521edd3d6728848bed5e15939218d5e6` after reviewing the exact implementation,
independent runtime probes, full-suite reports, application/callback evidence and
complete distribution hash match. All material review findings were addressed;
no material finding remains in scope. MkDocs strict build passed after the final
notes.

## Round 113: closed generic callback bounds in conditionals

A retained round-111 boundary falsely rejected a safe conditional mixing
`<F extends Function<@Nullable String,String>> List<F>` with a concrete nullable-input
callback list. Javac's attributed invocation layout instantiated F without the
bound's nullable input qualifier. The comparison therefore saw two incompatible
callback contracts even though both declarations accepted null.

Astra independently reproduced 36 baseline builds: direct, stable-alias and
same-generic safe calls worked from Java sources in both modes and from JARs
with default checks; mixed, reversed and chained-alias conditionals rejected in
all four cells. The binary supplemental consumer independently rejected even
the direct safe call. Eighteen accepted baseline executions returned safely.

Conditional comparison now pairs the declared returned type with its attributed
invocation layout. An otherwise unbound method variable may contribute its
single explicit closed declared bound, projected into that nominal layout.
Existing argument, receiver and written method bindings stay authoritative.
Dependent, cyclic, unresolved, multiple-bound and unsupported layouts retain
existing behavior. Bound metadata is confined to comparison and its existing
stable-alias restoration: global shapeOf, ordinary callShape, the binary callable
return guard and mutable-alias recovery are unchanged. No runtime API or JVM
descriptor changes are included.

The retained fourteen-case matrix has 56 source/JAR builds across both modes.
It covers mixed/reversed branches, stable and chained aliases, nested lists,
same-generic and direct calls, with strict-input negative controls and explicit
nullable/strict witnesses that retain authority over the bound.
All 25 accepted programs execute under both flags (50 executions). The inferred-bound safe cases
remain rejected by the independent binary supplemental consumer check; this
round does not broaden that boundary or claim complete supplemental checking.

Independent Astra comparison covered 60 baseline and 60 candidate build cells.
Exactly nine changed: the intended mixed, reversed and stable-alias safe cases
in source/both modes and JAR/default. Fifty safe candidate executions passed,
compared with 32 on the baseline. All 24 explicit-witness, argument-binding,
dependent-bound and mutable-alias build outcomes stayed unchanged.

The mutable generic-bound alias control has a concrete existing hole: assigning
`genericStrict()` to an inferred local initialized by `genericNullable()`, then
selecting that local against a nullable-input callback list, compiles and throws
NPE on the selected strict branch in source/both modes and JAR/default. The
preserved round-112 baseline and round-113 candidate have identical outcomes;
JAR/supplemental rejects both. This deferred gap is not a safety proof or a
change introduced by comparison-local recovery.

Claude Code is unavailable; this round uses the user-authorized direct Astra
advisor.

Final local `check` passed all 111 tasks in 12m (45 executed, 66 up-to-date):
64 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle
TestKit, Maven and all five library ports passed. All eight application audits
passed under `round113-retained-applications-final`; the callback audit passed
424 inputs under `round113-callbacks-final`. All 33 files in installDist match
the reviewed and audited `round113-cli-candidate` by SHA-256. Final independent
probes used an immutable copy; cells that overlapped candidate replacement were
rerun before their outcomes were counted. No hosted CI result is claimed.


Direct Astra approved final NullChecker blob
`e55383673564e66fb1361d48af34803822a5f9c6` after the exact diff, baseline/candidate
runtime comparison, full-suite reports, application/callback results and complete
distribution hash match. No material review finding remains in the scoped change.
The existing mutable generic-alias gap remains explicitly deferred. MkDocs strict
build passed after the final audit notes.

## Round 114: frozen closed bounds on mutable callback locals

The round-113 independent audit retained a concrete existing NPE: an inferred
local initialized by genericNullable(), then reassigned genericStrict(), was
selected against a nullable-input callback list. Source builds in both modes
and JAR/default compiled and threw NPE on the strict branch; JAR/supplemental
rejected at the eventual consumer. Astra independently reproduced all four
baseline outcomes against preserved round 113.

Frozen input-contract snapshots now recover the same single explicit closed
method-variable bounds used in round 113's comparison. Stable aliases, root
assertions and conditional initializers retain this metadata only in frozen
comparison state. Ordinary mutable value shapes, shapeOf, callShape and the
binary callable-return guard remain unchanged. Intersection assignments retain
their existing round-112 metadata projection.

Each possible conditional write is checked separately against the original
snapshot in both directions before any shape join. A successful requireNonNull
wrapper is peeled for input-contract comparison, so it cannot hide conditional
branches. A target's identity assignment keeps its contract without recovering
initializers through arbitrary reassigned aliases. Both narrowing and widening
input changes reject, even if the value is never called. Output-only nullability
changes remain allowed.

The retained 26-case matrix has 104 source/JAR builds across both checking modes;
all 56 accepted programs execute with both flag values (112 executions). It
covers the original NPE, unused unsafe writes, stable and asserted aliases,
conditional initializers and writes, nested containers, loop scans, identity
writes and their conditional/asserted forms, safe same-contract writes and both
output-only directions. Plain and asserted self-assignment retain the existing
Error Prone default diagnostic; those exact controls accept in supplemental
mode. Diagnostics for rejected unsafe writes must be AXL102 or AXL104; only the
two identity controls accept the specific existing self-assignment AXL100.

Astra found two material candidate regressions: conditional self-assignment
falsely rejected, and a root assertion hid that conditional from branch splitting.
Both were corrected and retained as positive controls beside unsafe mixed-arm
negatives. An earlier broad check was intentionally interrupted for the wrapper
fix and is not claimed as verification of the final code.

Claude Code is unavailable; this round uses the user-authorized direct Astra
advisor. Its final independent v4 matrix matched all sixteen expected build
outcomes: the original unsafe write and asserted strict conditional reject in
all four cells; asserted conditional self/matching writes accept in all four
and pass all sixteen runtime executions. The final source SHA-256 is
`c46dd9ebe821987606ae76d5205729051b56cc59249dc8f12d0585545afe7bf7`.

Final local `check` passed all 111 tasks in 11m54s (42 executed, 69 up-to-date):
65 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle
TestKit, Maven and all five library ports passed. All eight application audits
passed under `round114-retained-applications-final`; the callback audit passed
424 inputs under `round114-callbacks-final`. All 33 files in installDist match
the reviewed and audited `round114-cli-v4-candidate` by SHA-256. No hosted CI
result is claimed.

Direct Astra approved final NullChecker blob
`71b508fbae32998e3928e982a39acca21b0a8f77` after reviewing the exact implementation,
independent runtime probes, full-suite reports and complete distribution hash
match. Both material candidate findings were corrected; none remains in scope.
MkDocs strict build passed after these final audit notes.

## Round 115: dependent callback bound layouts and requirements

Round 114 recovered syntactically closed bounds, but a bound such as
`F extends Function<@Nullable T,String>` still lost its input contract when T
was known from an argument. Astra reproduced mutable direct/alias replacement
followed by a nullable-input conditional: source/both modes and JAR/default
compiled and threw NPE on the selected strict branch; JAR/supplemental rejected
at the consumer. The actual JAR retained the bound annotations, including their
method-variable and type-argument positions. Compatible dependent/concrete
comparisons also falsely rejected in all four modes.

The comparison helper now closes nominal bound structure using actual method,
result and declaring-receiver layouts. It reconstructs declared owners and their
enclosing types, arrays and wildcard bounds only to establish positions. Shapes
still come from original source or classfile-restored annotations. Missing,
cyclic, erroneous, multiple and unsupported bounds remain conservative; a
substituted intersection that public Types cannot reconstruct is skipped.
Existing explicit, value and receiver bindings remain authoritative.

A method variable referenced only inside another variable's bound could lose its
nullable root in ordinary result bindings. Comparison retains that root only
for a variable with a restored single explicitly nullable bound, without changing
ordinary bindings. NN/unspecified domains keep their prior behavior. Bound
requirements also distinguish permissive upper wildcards from concrete/lower
requirements using the existing nullableRequirements analysis.

Astra found a draft wildcard regression: an upper wildcard permitting nullable
T was treated as requiring nullable input, falsely rejecting a strict safe
comparison. That was fixed before final verification. The retained array case
then exposed contextual contamination: javac inferred a nullable array input for
a strict producer in its assignment context. Delta restoration could not clear
it because both missing-before and strict-after shapes were false. Newly
recovered unbound-variable positions now replace comparison contracts
authoritatively, preserving each observed position's root nullability and Java
provenance and leaving unrelated positions unchanged. Global shapeOf/callShape,
ordinary mutable values and the binary callable-return guard are unchanged.

The retained 49-case matrix has 196 source/JAR builds across both modes. All 95
accepted programs execute under both flags (190 executions). It covers original
and alias failures, conditional/self/asserted writes, loop scans, nesting,
nullable value bindings, receiver parameters, NonNull subtraction, array inputs,
array and supplier results, compatible array branches, upper/lower wildcards and
NN-domain controls. The NN argument-only control retains supplemental acceptance
and default rejection; source/JAR downstream consumer boundaries remain explicit.
This is not a claim that supplemental checking replaces NullAway.

Astra's final independent review covered 100 valid build cells and 98 executions
from 49 accepted builds. Dependent/value/array negatives reject in all four
modes; upper-wildcard, compatible array and explicit/value-binding controls match
their expected behavior. Ninety-seven executions succeed. One deliberately
unsafe visible-source root dereference with `--no-null-checks` throws NPE,
matching a direct round-114 baseline: visible source root checks are delegated
to NullAway. Default and binary checking reject that root; a null guard passes
all four modes. This is separately recorded rather than counted as a safe
execution or presented as a new root-proof guarantee.

Claude Code is unavailable; this round uses the user-authorized direct Astra
advisor.

Final local `check` passed all 111 tasks in 13m49s (42 executed, 69 up-to-date):
66 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle
TestKit, Maven and configured library ports passed. All eight application audits
passed under `round115-retained-applications-final`; the callback audit passed
424 inputs under `round115-callbacks-final`. All 33 files in installDist match
the reviewed and audited `round115-cli-v3-candidate` by SHA-256. No hosted CI
result is claimed.

Direct Astra approved final NullChecker blob
`d7b6b7d4ccf5139dcf6673ce1bf7ef0bc87654c2` after exact-diff review, independent
baseline/candidate probes, full-suite reports and complete distribution identity.
Both material candidate findings were addressed; none remains in scope. The
supplemental source-root limitation is recorded separately. MkDocs strict build
passed after these final notes.

## Round 116: retained direct Java callback boundary audit

A direct Java consumer accepts a nullable-input callback and calls it with null.
Astra investigated whether a strict callback produced through generic arrays
could acquire the consumer's nullable permission without a conditional or local
assignment. That unsafe hypothesis did not reproduce: all sixteen closed and
dependent String/array negatives reject with AXL102 in source/JAR and both modes.
No compiler or runtime correction was justified by this evidence.

Of twelve positive cells, six nullable-array cases compile and print `safe`;
two binary supplemental array cells and four dependent String cells remain
conservatively rejected. All twelve positive outcomes match the preserved
round-114 distribution, so they are not round-115 regressions.

The cases now have a portable retained harness, `audits/direct_callbacks.py`,
with minimal Java fixtures under `audits/direct-callbacks`. It requires a real
annotated JAR separate from source inputs, nullness diagnostics rather than an
arbitrary compilation failure, and exact successful runtime output for every
accepted cell. Six supported cells must stay accepted. Conservative positive
cells may become accepted only if their runtime also succeeds, avoiding a test
that permanently requires a known false rejection.

Setup, javac/JAR, CLI compilation and runtime failures have separate commands,
logs and results in evidence.json. Fixture/class/JAR/CLI hashes and javap type
annotation metadata are retained; installed CLI hashes are compared before and
after the run. The audit checks these direct consumers and instantiations,
not arbitrary callback aliasing, a complete replacement for NullAway or compiler
performance. The compiler/runtime sources and public descriptors are unchanged.

Claude Code is unavailable; this round uses the user-authorized direct Astra
advisor. It reviewed exact runner SHA-256
`5453ba8b63f155351685354cab7207a276169dae55bcbc604e046bda94080ac5`
and both Java fixtures, then independently reproduced 28 builds, sixteen strict
rejections, six successful runtimes and six conservative rejections. Its eleven
separate synthetic classifier checks covered acceptance of future conservative
positives, unintended negative acceptance, unrelated/unformatted diagnostics,
wrong exit codes, compiler crash markers, runtime failure/output mismatch,
setup failure and timeout. All produced their expected audit outcome.

The retained final runner passed against installed round-115 CLI `23a95edb` in
`round116-direct-callbacks-final`, with the same 28/16/6/6 results and unchanged
33-file CLI hashes. MkDocs strict and git diff checks passed. Compiler/runtime
sources did not change, so the already successful round-115 full check and
application/callback results were not rerun for this audit-only change. No
hosted CI result is claimed. Direct Astra approved the script and fixtures;
no material finding remains in scope.


## Round 117: direct callback factories and typed stores

A method-owned result variable can describe the callback itself, for example
`<T extends @Nullable Object, F extends Function<@NonNull T, String>> F`.
Previously a direct Java consumer or a typed Axl local could treat this strict
callback as `Function<String?, String>` and invoke it with null. The dependent
bound's input qualifiers were lost in contextual inference. Astra reproduced
runtime failures before the correction, including typed storage in all four
source/JAR and default/supplemental combinations.

The concrete callback comparison now recovers a closed bound for a direct
method-owned result variable. This uses the existing comparison-only nominal
closure and authoritative bindings; it does not change ordinary value shapes
or infer callback contents from containers. A `!!` wrapper projects that input
contract while retaining the separately observed result-root nullability.
Typed local initialization, typed local assignment and Axl property stores
also validate concrete callback input contracts. This catches ordinary strict
callbacks as well as generic factories, including unused incompatible writes.

Recovery is intentionally limited to NullMarked factories with first-order
inputs and a closed, nonnullable, nonfunctional SAM result. Generic results,
nullable result components, higher-order inputs and recursive input bounds
retain their existing behavior. An input proof cannot establish the safety of
a returned callable or remove a nullable-result obligation. Source/default
and typed higher-order/nullable-result cases still have independently reproduced
preexisting gaps; this round does not claim to fix those result contracts.

Astra rejected an earlier proposal to recover bounds through a syntactically
fresh container getter: a factory may return a shared mutable list, so fresh
syntax proves no ownership. Its shared-list and partially bound nested-owner
controls remain rejected. Container getter recovery and the binary functional
return guard are unchanged. Stable inferred aliases and a safe binary
supplemental conditional can still be conservatively rejected.

Claude Code is unavailable in this environment; the independent advisor is the
user-authorized direct Astra agent. The first candidate exposed a real binary result regression: filtering the
raw F upper bound missed a nullable SAM result, while the later input recovery
read restored classfile bounds. The final implementation uses the same sole
ClassfileTypes-restored bound for filtering and recovery, plus a restored SAM
return declaration and owner-projected bindings for the result Shape. Nullable
or unknown Java result positions decline recovery. The nullable-result JAR
supplemental refusal was restored; that case is retained as a regression test.

The first full project check also exposed a placement error: the general
checkTypeArguments path handles method arguments and lambda/return contracts,
not just typed local stores. Applying the new storage comparison there
incorrectly rejected six existing AxlBuild groups and four conformance cases.
The comparison now enters at typed local initialization/assignment and property
stores, preserving the existing joint generic-call inference path. Declared
callback returns such as `Function<T, R>` with method-variable inputs retain
contextual inference, including stable aliases and assertions. Conditional
stores split before this deferral, so a contextual arm cannot exempt a concrete
strict sibling. This exception is distinct from a factory returning method-owned
F. These declared generic storage contracts remain outside the correction.

The new test matrix covers 39 scenarios: 36 in all four source/JAR and
NullAway/supplemental combinations, plus three deferred binary supplemental
result boundaries. All 147 builds passed their expectations: 63 accepted,
84 rejected with AXL102/104, and 126 successful executions across both branch
values. It includes direct and asserted factories, typed initialization and
writes, unused incompatible writes, conditionals, nullable value witnesses,
explicit bindings, top-level immutable properties and mutable class properties.

Independent final Astra probes covered sixty builds: 24 direct/local cases,
twelve result-boundary controls and 24 contextual generic-store cases. Eighteen
safe cases executed with exact `safe` output and 35 cases rejected. Seven
nullable-result controls retained their independently reproduced baseline NPEs;
they establish an unchanged boundary and are not safe executions. All twelve
mixed strict branches/writes rejected. Two default-mode refusals of a stable
generic alias with `!!` also reproduced on the baseline. Eight separate array
input controls passed on the earlier candidate with the same bound-recovery
logic: nullable inputs execute, strict inputs reject, in all four modes.

The safe direct JAR supplemental factory is now accepted. Eleven independently
reproduced preexisting NPE cells in direct/typed/ordinary typed-store comparisons
are rejected by the correction. Existing higher-order and nullable-result gaps
outside this input fix were recorded explicitly rather than counted as safe
executions. The shared-list and mixed-owner baseline/candidate controls retained
all eight dangerous-read rejections.

All eight retained application audits passed against the immutable
`round117-cli-v4-candidate`, as did 424 callback inputs and the portable 28-cell
direct-consumer audit (six safe executions, sixteen strict rejections and six
conservative rejections). Evidence is retained in `round117-retained-applications-v4-final`,
`round117-callbacks-v4-final` and `round117-direct-callbacks-v4-final` under build/audits.


Final local `check` passed all 111 tasks in 12m23s (42 executed, 69 up-to-date):
67 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, with no failures or errors. Bootstrap/fixpoint, self-host,
IDE integrations, Gradle TestKit, Maven and configured library ports passed.
All four conformance cases that exposed the placement error also compiled and
matched their expected runtime output in isolated CLI checks. All 33 installDist
files match the immutable reviewed and audited v4 candidate by SHA-256. No
hosted CI result is claimed.

Direct Astra issued its replacement final approval after reviewing compiler
blob `91876c6cf9228fcb79b864e43b3b485436465404`, compiler SHA-256
`e188f77e57c513c1358fbc477854bf24ce8f98f6af207f84a070296a839b0d68`,
test SHA-256 `9ddb2e6403f3cee954695e7cd53955b97f29fc378c453ce80730b34e6149728f`,
independent probes and the successful full-suite evidence. Both material
findings were addressed; none remains in scope. The earlier failed full check
is retained as investigation evidence, not final validation. MkDocs strict and
git diff checks passed after the final notes.


## Round 118: negative evidence for scalar callback results

Round 117 deliberately preserved its nullable-result boundary rather than
turning input metadata into result safety. Astra then reproduced ten unsafe
accepts: a method-owned F bounded by `Function<@Nullable T, @Nullable String>`
could reach a consumer requiring String and return null. Direct and `!!` forms
failed at runtime in source both modes and JAR default; typed storage failed in
all four modes. Existing JAR supplemental direct refusals were preserved.

A separate negative-only check now reads the same ClassfileTypes-restored bound
and scalar SAM-result declaration. It reports an explicitly nullable result
when the target SAM requires a concrete, known non-null scalar result. It
neither grants callback input permission nor changes ordinary value shapes,
positive recovery, null assertions, or the binary functional-return guard.
Unknown Java nullness is not nullable evidence. Unresolved result variables, wildcards, arrays,
parameterized results and higher-order results remain outside this correction.

The proof reuses conditionalBoundContracts with its NONE identity sentinel;
when an argument, receiver or explicit type argument already binds F, that
binding remains authoritative. The original bound must project to the target
interface, preserving a subtype that overrides the SAM with a non-null return.
Stable unreassigned inferred aliases of the same erasure and root assertions
retain negative result evidence. Conditional arms are checked under their own
branch facts. Typed aliases keep their declared contract.

The new matrix covers 34 scenarios and 136 source/JAR, default/supplemental
builds: direct, asserted, inferred/typed aliases, unused stores, repeated writes,
conditionals, properties, inherited SAMs, Supplier, non-null controls, nullable
and generic targets, explicit witnesses, argument-bound F and narrowed subtype
overrides. Every accepted build executes with both flag values and exact `safe`
results. Known safe conservative cells may either reject with AXL102/104 or
compile and execute safely; they are not permanently locked to false rejection.
The new matrix and the preceding round's 147-build input matrix passed together.

An additional independent control found a real target-provenance regression:
an explicit generic call to an unmarked Java method reached the concrete
checker despite its bare String SAM result being unknown. A null-handling
consumer that safely accepted the callback was incorrectly rejected. The
concrete checker now carries a result-contract flag through conditional arms.
Written argument checking enables the new scalar rejection only for a
NullMarked method, an explicitly non-null raw result, or a result constrained
by the written method bindings. Existing input checks and written-result
checks still run. Four source/JAR mode cells preserve the unknown contract;
explicit @NonNull and chosen non-null R remain enforced, and chosen nullable
R remains accepted. The earlier full-check run was interrupted after this
finding and is not final validation evidence.

Claude Code is unavailable; this round uses the user-authorized direct Astra
advisor. Its independent comparison includes the original 56 cells plus sixteen
result-provenance controls. The initial test expectation for the generic result
target was corrected to require only its existing JAR supplemental acceptance,
with safe conservative behavior permitted in other modes. The final 72-cell comparison had 34 rejections and 38 accepted builds with
successful runtimes. Fourteen baseline NPE accepts became rejections; four
additional chosen-non-null R contract violations also reject (their null-handling
fixture previously executed safely despite the incompatible result contract).
The other 54 outcomes were unchanged. All eight safe result-provenance controls
were preserved. No accepted runtime failure remains in this bounded matrix.


Final local `check` passed all 111 tasks in 11m37s (42 executed, 69 up-to-date):
68 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, with zero failures or errors. Bootstrap/fixpoint, self-host,
IDE integrations, Gradle TestKit, Maven and configured library ports passed.
All eight application audits passed against immutable `round118-cli-v2-candidate`,
as did 424 callback inputs and the retained 28-cell direct-consumer audit
(six safe executions, sixteen strict rejections and six conservative refusals).
Evidence is retained in `round118-retained-applications-v2-final`,
`round118-callbacks-v2-final` and `round118-direct-callbacks-v2-final` under build/audits.
All 33 installDist files match this reviewed and audited candidate by SHA-256.
No hosted CI result is claimed.

Direct Astra reviewed compiler blob `b4619c9a8b7611daf91d02a7c3a671012e41ff70`,
compiler SHA-256 `d401f17e6a86f2c0cb80d359287dec4ff593b36cbe93598054467033e0b563c6`
and test SHA-256 `1cdf07ada641eb481e60c07a04fcd3e6a88bf79d73af4babbb29c83d2691155b`,
including the material provenance finding and its correction, the independent
72-cell comparison, full-suite evidence and distribution identity. No material
finding remains in scope. MkDocs strict and git diff checks passed after the
final notes; the independent completion review is retained with the round's
local evidence before commit.


## Round 119: nullable data-result roots in callback bounds

The preceding result check admitted only scalar declared layouts. Independent
Astra probes reproduced sixteen accepted builds that dereferenced a null List,
object array or primitive array returned by a method-owned F callback. The
parameterized typed-local case failed in all four source/JAR and
NullAway/supplemental combinations; direct and dependent generic cases had
some existing conservative input refusals.

The result-layout predicate now admits declared types with arguments and arrays.
The negative proof still compares only the result root's nullable flag with a
known non-null target. It neither grants nor compares element contracts. A
non-null `List<@Nullable String>` and `@Nullable String[]` therefore retain their
existing behavior, while `String @Nullable []` and `int @Nullable []` cannot
satisfy a non-null array-result boundary. The Java fixtures preserve actual
classfile annotation paths for both array positions.

The existing NONE proof identity, argument/receiver/written F authority,
bound-to-target projection, subtype SAM override protection, known-result
provenance and branch/alias handling remain unchanged. Positive input recovery,
ordinary value shapes and binary functional-return guards are unchanged. An
explicit functional result in the nominal layout still declines the data-root
path. This is not a complete higher-order check: nominal functional detection
does not recursively resolve every type-variable bound, and no callable element
contract is inferred or validated by the root-only rejection.

The new matrix covers 32 scenarios and 128 source/JAR/default/supplemental
builds, including typed stores, properties, reassignment, conditional and asserted
values, generic elements, inherited SAMs, nullable element controls, primitive
arrays, Supplier<List<String>>, explicit witnesses, argument-bound F, and
unmarked/explicit/written target-result provenance. Every accepted build executes
both branch flags with exact expected output. Four known-safe JAR supplemental
cells may reject with nullness diagnostics or compile and execute safely;
mandatory accepted cells still have to compile.

Claude Code is unavailable; the user-authorized independent advisor is direct
Astra. Its 72-cell baseline/candidate comparison found exactly sixteen
compile-to-NPE cells replaced by the specific nullable-result-root diagnostic.
The other 56 outcomes were unchanged: the candidate had forty rejections,
thirty safe executions and two deferred unmarked explicit-result/source NPEs.
Those two existing cases bypass the concrete checker and are not claimed fixed
or counted as safe. Eight additional unmarked-root-assertion and typed
argument-bound F controls compiled and executed safely before and after. No
safe case regressed and no acceptance was widened. Initial test expectations
for the four conservative cells were corrected without broadening production
behavior. Final suite and artifact validation follow below.


Final local `check` passed all 111 tasks in 9m57s (42 executed, 69 up-to-date):
69 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, with zero failures or errors. Bootstrap/fixpoint, self-host,
IDE integrations, Gradle TestKit, Maven and configured library ports passed.
All eight application audits passed under `round119-retained-applications-final`,
as did 424 callback inputs under `round119-callbacks-final` and the retained
28-cell direct-consumer audit under `round119-direct-callbacks-final` (six safe
executions, sixteen strict rejections and six conservative refusals). All 33
installDist files match immutable `round119-cli-v1-candidate` by SHA-256. No
hosted CI result is claimed.

Direct Astra reviewed compiler blob `6cb19ad3f5b1b96c7a9d51b5a9fa222e993618b1`,
compiler SHA-256 `553c5e0ee628e0d7d8543f896be52fd4e485495971a85348a8e951b5a0be1ccb`
and test SHA-256 `9b16c0ed88b229d3bef09f1741b0cc54ee243c50ece9e799b2805dc00c8ec661`,
including all eighty independent comparisons, unchanged deferred cases, final
suite evidence, audited CLI hashes and complete distribution identity. No
material finding remains in scope. MkDocs strict and git diff checks passed
after the final notes; the independent completion review is retained with the
round's local evidence before commit.


## Round 120: explicit callback result promises on unmarked Java APIs

A Java API without NullMarked can still require an explicitly NonNull callback
result. The preceding routing skipped such methods entirely. Independent Astra
probes reproduced null List/array/Supplier results reaching those promises;
outer result assertions isolated the callback failure from the separate unknown
String return of an unmarked consumer.

The existing negative result-root comparison is extracted into a boolean helper.
Marked callbacks keep their previous known-result flag, ordering and early exit.
A separate route invokes only that result check for unmarked Java method and
constructor arguments with an explicit non-null result root. Generic and input
callback validation keep their existing routing; the new route neither grants
nor checks unspecified Java input contracts. Runtime helpers are excluded.

Explicit proof comes from the restored SAM's own result declaration or the
direct SAM result argument at that exact root (including Function/Supplier).
NonNull on a List
element or array element is not proof about the container. Inherited argument
annotations without a direct proof remain deferred; a most-specific nullable
SAM override is not overwritten by a non-null supertype argument. Existing
negative bound recovery, F authority, subtype projection and data-layout limits
remain unchanged. An unresolved generic result R still stays outside the data
layout predicate even when its use is NonNull; four independently reproduced
baseline NPE cells remain deferred and are not counted as safe executions.

The first candidate placed the route inside checkStoredCallbacks and was
unreachable behind the visitor's outer marked-code guard. Astra's v1 replay
caught unchanged NPEs. The corrected route enters directly from unmarked method
and constructor visitor branches, without enabling their old generic/input
checks. The stopped v1 main replay retained only 29 rows and is investigation
evidence, not completed validation.

The final matrix covers 29 scenarios and 116 source/JAR/default/supplemental
builds: direct values, aliases, assertions and conditionals; scalar, List, object
and primitive array and Supplier results; unknown/nullable/element-only target
controls; nullable nested inputs; explicit and argument-bound F; non-null and
nullable SAM overrides; and bad/good/nullable constructor callbacks. Every
accepted cell executes both branch flags with exact expected output. The new
matrix passed with the preceding 128-build data-root and 136-build scalar-result
matrices. The full check rebuilt the final test source.

Claude Code remains unavailable; independent review uses the user-authorized
direct Astra advisor. Its completed comparison includes 92 baseline and 92
candidate builds: main 76, stronger input-preservation four and constructor
twelve. Twenty-five baseline NPE accepts now reject with the specific callback
result-root AXL102. Three prior alias refusals remain refused; all sixty safe
cells execute successfully. Four unresolved-R NPE controls remain unchanged.
No unexpected status delta or safe regression was observed. Final suite,
distribution and documentation validation follow below.


Final local `check` passed all 111 tasks in 10m14s (43 executed, 68 up-to-date):
70 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, with zero failures or errors. Bootstrap/fixpoint, self-host,
IDE integrations, Gradle TestKit, Maven and configured library ports passed.
All eight application audits passed under `round120-retained-applications-final`,
as did 424 callback inputs under `round120-callbacks-final` and the retained
28-cell direct-consumer audit under `round120-direct-callbacks-final` (six safe
executions, sixteen strict rejections, six conservative refusals). All 33
installDist files match immutable `round120-cli-v2-candidate` by SHA-256;
independent evidence manifests match their JAR/distribution subsets. No hosted
CI result is claimed.

Direct Astra reviewed compiler blob `36c68b5b21923e5d4f33382877c6a6cb83e9025c`,
compiler SHA-256 `135205755efaefc2beebd8f4af0edada1ffd7bf15c8f4dc03c20a4689bdca4fc`
and test SHA-256 `e8c2146074596d248ab8203a4de717cce73cdc3630b82592b41c6a48d9f1cb69`,
including the unreachable-candidate finding and corrected visitor routing,
92 paired comparisons, final suite evidence and complete distribution identity.
No material finding remains within the stated scope. MkDocs strict and git diff
checks passed after these notes; the independent completion review is retained
with the round's local evidence before commit.


## Round 121: explicit non-null result-variable promises

The result-root checker already recovered negative evidence from a concrete
data result bound, but excluded a target whose declared SAM return was R.
Independent Astra probes reproduced thirty accepted builds dereferencing null
under an explicit NonNull R promise, including data, array and bounded-R cases.
Assertions, aliases and conditionals contributed only their actually accepted
baseline cells to that count; existing refusals were not counted as fixes.

The expected-layout gate now also admits a TypeVariable when the target has an
explicit non-null result root. It does not inspect or erase R's upper bound to
manufacture that promise. Bare, nullable and unspecified bounded R keep their
prior behavior. The expected-shape nullable/fromJava veto still applies, including
a Nullable R SAM override even when the interface's direct type argument is
NonNull R. Actual negative evidence still requires the existing data-bound
proof, subtype projection and authoritative F handling. No generic input
permission, positive value shape, or higher-order result contract is added.

The new matrix covers 32 scenarios and 128 source/JAR/default/supplemental
builds: direct, asserted, aliased and conditional values; List, scalar, object
and primitive arrays and Supplier; explicit/bare/bounded/nullable R; written R
arguments; known and written F; unmarked inputs; generic SAM overrides and a
forced explicit nullable-override veto; and generic constructors with non-null,
nullable-selected and safe R. Every accepted build executes both branch values
with exact expected output. The new matrix passed with the preceding 116-build
unmarked-result matrix; the full suite rebuilt the final test source.

Claude Code is unavailable; the user-authorized independent advisor is direct
Astra. Its primary 92-cell comparison closed thirty baseline runtime NPEs,
preserved 44 exact successful executions and fourteen prior refusals, and left
four wildcard-result NPE controls unchanged. Four stronger override cells used
GenericNullable<NonNull R> to enter explicit routing and still executed safely,
proving that the nullable SAM-result veto is retained.

Four additional controls retain a preexisting NPE in a nullness-inconsistent
Java hierarchy that weakens a non-null Function result with a nullable SAM
override. The existing bound-to-target shape projection loses that contradictory
override evidence; this expected-layout change neither causes nor fixes it.
Across all one hundred paired baseline/candidate cells: thirty newly reject,
48 execute safely, fourteen prior refusals remain refused, and eight are
explicitly deferred failures (four wildcards and four inconsistent-hierarchy
cases). No unexpected status delta or new acceptance was observed. Final
project, application, distribution and documentation checks follow below.


Final local `check` passed all 111 tasks in 11m19s (43 executed, 68 up-to-date):
71 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, with zero failures or errors. Bootstrap/fixpoint, self-host,
IDE integrations, Gradle TestKit, Maven and configured library ports passed.
All eight application audits passed under `round121-retained-applications-final`,
as did 424 callback inputs under `round121-callbacks-final` and the retained
28-cell direct-consumer audit under `round121-direct-callbacks-final` (six safe
executions, sixteen strict rejections, six conservative refusals). All 33
installDist files match immutable `round121-cli-v1-candidate` by SHA-256. No
hosted CI result is claimed.

Direct Astra reviewed compiler blob `0859f4797321a5775af1b101a81de0d5875a12c6`,
compiler SHA-256 `9c2eedabacfd7c8743010fddd612c6a0add00a50319fef472d25077d2e4dc50d`
and test SHA-256 `2343ba8d030c1846860b7a142e6c689d2696435e71cad2e3c89b05958bcc1c6f`,
including one hundred paired comparisons, subtype/nullable override controls,
deferred failures, final full-suite evidence and complete distribution identity.
No material finding remains within the stated scope. MkDocs strict and git diff
checks passed after these notes; the independent completion review is retained
with the round's local evidence before commit.


## Round 122: explicit non-null upper wildcard result roots

The preceding checker admitted concrete data results and explicitly non-null
result variables, but not a wildcard result layout. Independent Astra probes
reproduced nullable data results reaching `? extends NonNull R`, including
object/primitive arrays, concrete data upper bounds and Supplier. Aliases and
conditionals contributed only their accepted baseline cells to the closure count.

The expected-layout gate now also admits a WildcardType with an extends bound
when the existing explicit non-null root proof applies. It does not admit a
super or unbounded wildcard through this new gate. The expected nullable and
unknown-Java vetoes remain unchanged, as do actual data-bound negative proof,
authoritative F bindings, subtype projection, input contracts, value shapes and
positive recovery. A bare upper bound, nullable upper bound or non-null descendant
is not promoted to a root promise. A nullable wildcard root and a nullable SAM
result override retain their veto even with a non-null upper bound. Functional
actual result layouts remain outside the existing data-bound proof.

The new matrix covers 34 scenarios and 136 source/JAR/default/supplemental
builds: direct, aliased, asserted and conditional values; scalar/List, object
and primitive arrays, concrete upper bounds and Supplier; written R and F;
bare/nullable/unbounded and descendant-only controls; unmarked inputs; explicit
nullable wildcard and generic SAM overrides; and bad/good generic constructors.
Every accepted build executes both branch values with exact expected output.
The matrix passed with the preceding 128-build explicit-R matrix.

Claude Code is unavailable; independent review uses the user-authorized direct
Astra advisor. It compared 132 baseline and 132 candidate builds: main 120 and
extra 12. Thirty-eight accepted baseline NPE cells now reject with the specific
callback result-root diagnostic. All 72 safe cells retain successful runtime
output and all 22 prior refusals remain refused. The extra controls include eight
safe nullable-wildcard-root veto cases and four existing lower-wildcard AXL100
refusals; those refusals are compatibility evidence rather than nullness fixes.
No unexpected status delta, widened acceptance or safe regression was observed.
This does not claim to repair previously documented inconsistent Java nullness
hierarchies or higher-order contracts. Final suite and artifact validation follow.


Final local `check` passed all 111 tasks in 11m24s (42 executed, 69 up-to-date):
72 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, with zero failures or errors. Bootstrap/fixpoint, self-host,
IDE integrations, Gradle TestKit, Maven and configured library ports passed.
All eight application audits passed under `round122-retained-applications-final`,
as did 424 callback inputs under `round122-callbacks-final` and the retained
28-cell direct-consumer audit under `round122-direct-callbacks-final` (six safe
executions, sixteen strict rejections, six conservative refusals). All 33
installDist files match immutable `round122-cli-v1-candidate` by SHA-256. No
hosted CI result is claimed.

Direct Astra reviewed compiler blob `8d31062f1e73f6360193490ffdec70082763f56d`,
compiler SHA-256 `f52f861a39c760d9a75b36b880bf13a8bb969d7ec979651198d72df5334500eb`
and test SHA-256 `56e20224b59de68a5758c430be733f80440a55ea600f5186e522b7e81864c14d`,
including 132 paired comparisons, exact new rejection diagnostics, safe nullable
veto controls, final suite evidence and complete distribution identity. No
material finding remains within the stated scope. MkDocs strict and git diff
checks passed after the final notes; the independent completion review is
retained with the round's local evidence before commit.


## Round 123: nullable callable-object and container reference roots

The negative result proof previously admitted only data layouts without
functional types. Independent Astra probes reproduced null Supplier and
Function objects, plus null arrays and Lists containing callables, reaching
known non-null callback-result boundaries. A non-null callback object is a
separate obligation from its input domain or the payload produced by invoking it.

The negative predicate now admits declared and array reference layouts without
excluding functional types. Both its actual-bound and expected-layout uses
remain rejection-only. The proof still compares only the returned reference's
nullable flag. It does not grant or validate the returned callable's input
permission or payload qualifiers. The separate higher-order positive-recovery
veto, binary return guards, ordinary value shapes, known-target provenance,
subtype projection, expected nullable veto and authoritative F handling remain
unchanged. A top-level unresolved actual SAM-result G is still excluded.

The new matrix covers 34 scenarios and 136 source/JAR/default/supplemental
builds: marked/explicit/generic/wildcard boundaries; Function and nested Supplier
results; array and List roots; aliases, assertions, conditionals and inherited
bounds; explicit/written F; safe nullable payloads and nullable elements; nullable
SAM overrides and targets; unmarked nullable-input controls; and bad/good/nullable
constructors. Four safe binary supplemental cells retain their existing input
proof refusals or may compile and execute safely. Every accepted build executes
both flag values with exact expected output. This matrix passed together with
the preceding 136-build wildcard-result matrix.

One consumer that handles null at runtime nevertheless declares a non-null R
promise. Its newly rejected callback is a contract incompatibility, not a
runtime-NPE closure. Conversely, a non-null Supplier whose get result is nullable,
or a non-null container with nullable callable elements, keeps its existing
behavior at matching boundaries. Previously deferred callable input contracts
are not claimed fixed by this reference-root check.

Claude Code is unavailable; independent review uses the user-authorized direct
Astra advisor. Its source/JAR and both-mode baseline/candidate controls include
main 100 and sixteen extra nested-Supplier cases. Fifty baseline NPE cells
now reject with the exact result-root diagnostic; 44 exact safe executions and
fourteen prior refusals are preserved. Four runtime-safe but explicit-NN-
incompatible consumers also newly reject. Four actual-SAM-G NPE controls remain
deferred. No unexpected status delta or widened acceptance was observed. Full
suite and artifact validation follow below.


Final local `check` passed all 111 tasks in 10m52s (42 executed, 69 up-to-date):
73 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, with zero failures or errors. Bootstrap/fixpoint, self-host,
IDE integrations, Gradle TestKit, Maven and configured library ports passed.
All eight application audits passed under `round123-retained-applications-final`,
as did 424 callback inputs under `round123-callbacks-final` and the retained
28-cell direct-consumer audit under `round123-direct-callbacks-final` (six safe
executions, sixteen strict rejections, six conservative refusals). All 33
installDist files match immutable `round123-cli-v1-candidate` by SHA-256. No
hosted CI result is claimed.

Direct Astra reviewed compiler blob `0336799f2470d5988fab70c737bc5f9fe8c3945b`,
compiler SHA-256 `1cd184e31df9d0a8210a0fef85dc24c1ad254ff3676338450fec874360b6cfea`
and test SHA-256 `0185769afc614e5ad648b0a7fc9de44db0877b0dcca3ded8165ae3aaeed78478`,
including 116 paired comparisons, contract-only/deferred distinctions, final
suite evidence and complete distribution identity. No material finding remains
within the stated scope. MkDocs strict and git diff checks passed after these
notes; the independent completion review is retained with the round's local
evidence before commit.


## Round 124: explicit nullable roots of open callback result variables

A factory returning method-owned F can declare F extends Function<T,@Nullable G>
without supplying a concrete G. The preceding closed-layout recovery skipped this
case even when a consumer explicitly required a non-null callback result.
Independent baseline probes reproduced null results reaching those consumers
through direct calls, inferred aliases, assertions, inherited interfaces,
dependent variables and a recursive bound with a concrete witness.

A separate negative-only path now reads the restored bound's written nullable
requirements when its effective SAM result is a type variable. It verifies that
the effective SAM itself has a nullable result and projects that result contract
to the consumer interface. Plain unresolved variables provide no nullable proof.
Argument, receiver and written F bindings remain authoritative. Runtime helpers
are excluded; an attributed result with a different nominal owner is declined,
so subtype-specific non-null overrides are preserved without trusting contextual
qualifier inference. The existing closed reference-result path and positive
callback-input recovery are unchanged.

The tracked matrix covers 20 scenarios and 80 source/JAR/default/supplemental
builds. It exercises nullable G with and without a supplied G, direct and
wildcard consumers, aliases, assertions, inherited/dependent and witnessed
recursive bounds, authoritative F bindings, non-null SAM overrides, nullable and
unknown consumers, and safe generic array/container elements. Successful builds
execute both flag values and check exact output. Existing conservative binary
supplemental input refusals remain permitted for the two safe container cases.
An unwitnessed recursive case remains in the independent audit as a pre-existing
Java inference refusal, rather than being counted as a nullness fix.

Claude Code is unavailable; review uses the user-authorized direct Astra
advisor. Its independent 92-cell comparison confirms 32 baseline NPE admissions
now rejected with the exact stored-callback result-root diagnostic, 42 safe
executions with identical output and twelve preserved prior refusals. All 38
baseline runtime failures were independently verified as NullPointerException;
six open G[]/List<G> result-root cases remain deferred. No unexpected acceptance,
new safe-case refusal or other status change was observed. Open array/List
result layouts containing unresolved G remain outside this round's new
type-variable path; no complete solution for arbitrary generic callback
contracts is claimed. Two test-only findings (array output and a pre-existing
Java inference refusal) were corrected before the final focused run, which
passed all 80 builds in 54s.


Final local `check` passed all 111 tasks in 12m03s (42 executed, 69 up-to-date):
74 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, with zero failures or errors. Bootstrap/fixpoint, self-host,
IDE integrations, Gradle TestKit, Maven and configured library ports passed.
All eight retained application audits passed under
`round124-retained-applications-final`, as did 424 typed callback inputs under
`round124-callbacks-final` and the 28-cell direct-consumer audit under
`round124-direct-callbacks-final` (six safe executions, sixteen strict refusals,
six conservative refusals). All 33 installDist files match immutable
`round124-cli-v1-candidate` by SHA-256. No hosted CI result is claimed.

Direct Astra reviewed compiler blob `9a6e62546fcbca55405bae2b8f1413aa4da1ca88`,
compiler SHA-256 `76d3bddbff2ebc42ea81196b690507129a7cb66b6ad2bf5eb21aad13415b554f`
and test SHA-256 `94a79e25abddd2d59ee70cdab908ea06fd229fc11324c8865ebaeff3d34d7d8c`.
The independent completion review covers the final source/test identity,
92-cell comparison, full-suite evidence, retained audits, distribution identity
and these audit notes. No material finding remains within the stated scope.
Strict MkDocs and git diff checks accompany the final review before commit.


## Round 125: nullable container roots with open element variables

Round 124's independent audit retained six runtime NPE admissions for callback
results G[] and List<G> whose outer reference was explicitly nullable but whose
G could not be fully substituted. The complete-layout comparison returned no
contract and skipped the result-root contradiction. Nullability of the outer
reference does not depend on closing the element variable.

When closed reference-result recovery returns no evidence, the comparison now
falls back to the existing explicit nullable-root proof. That proof retains
runtime exclusion, argument/receiver/written F authority, same nominal owner,
effective producer SAM override and consumer projection checks. It reads only
written nullable requirements; wildcard upper bounds remain conservative. No
new value shape, element promise or callback-input permission is published.
The previously working closed comparison and type-variable-result path are
unchanged.

The tracked matrix contains 24 scenarios and 96 source/JAR/default/supplemental
builds: array/List roots at marked, explicit, generic and upper-wildcard
consumers; stable aliases, assertions, conditionals and constructors; nullable
array/List elements; nullable and unknown consumer roots; authoritative F;
and effective/non-null target subtype overrides. Every successful build executes
both flag values and checks exact output. Four safe JAR supplemental controls
may retain their old input-proof refusal; their tests require that specific
diagnostic rather than accepting an arbitrary nullness rejection. The two
nullable-root target refusals were separately reproduced with the immutable
round 124 CLI.

Claude Code and the local advisor-plugin transport are unavailable. The
repository-required review uses the user-authorized direct Astra advisor.
Independent comparison covers 104 paired source/JAR/default/supplemental cells:
16 baseline NPE admissions now fail with the exact result-root diagnostic,
59 safe executions retain identical output and 26 prior refusals retain
identical normalized diagnostics. All nineteen baseline runtime failures were
verified as NPE. Three wildcard-annotation producer NPE observations remain
unchanged; round 126 below classifies their annotation locations and unchecked
factory trust boundary. That return category is outside the declared/array
fallback. Four unwitnessed
recursive-array cases remain Java inference refusals and are not counted as
nullness fixes. No unexpected acceptance, safe-case refusal or other status
change was observed. The strengthened tracked 96-build matrix passed in 40s.


Final local `check` passed all 111 tasks in 13m43s (42 executed, 69 up-to-date):
75 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, with zero failures or errors. Bootstrap/fixpoint, self-host,
IDE integrations, Gradle TestKit, Maven and configured library ports passed.
All eight application audits passed under `round125-retained-applications-final`,
as did 424 typed callback inputs under `round125-callbacks-final` and the 28-cell
direct-consumer audit under `round125-direct-callbacks-final` (six safe executions,
sixteen strict refusals, six conservative refusals). All 33 installDist files
match immutable `round125-cli-v1-candidate` by SHA-256. No hosted CI result is claimed.

Direct Astra reviewed compiler blob `deb83a61cfd13ffe595adf7aa4acf63f2e77063c`,
compiler SHA-256 `03032274109f1ccfe328efaac0eff12b12a558455a20ad1b2f094c23adeeb80b`
and test SHA-256 `188d792db0e279ae62c320ccd3c1b4699c5ce450217f7a04dcef2fd5a1aa7066`.
Its test-strengthening recommendation was adopted: optional safe refusals now
require the old input-proof diagnostic. Final completion review covers source
and test identities, 104 paired comparisons, full-suite and retained-audit
evidence, complete distribution identity and these notes. No material finding
remains in the stated scope. Strict MkDocs and git diff checks accompany the
final review before commit.


## Round 126: wildcard annotation locations and external factory contracts

The three wildcard-producer NPE admissions recorded in round 125 required a
semantic check before any further recovery change. JSpecify 1.0's
[recognized annotation locations](https://jspecify.dev/docs/spec/#recognized-locations-for-type-use-annotations)
include wildcard bounds and exclude the wildcard itself. Therefore, the
`@Nullable` in `@Nullable ? extends @NonNull List<G>` supplies no JSpecify
nullable-result contract; the recognized List bound is non-null. The synthetic
factory casts a callback returning null to F, breaking that bound. The runtime
failure is real, but it is not evidence that a recognized nullable result
annotation was lost.

A separate `? extends @Nullable List<G>` bound permits the caller to select a
narrower non-null-result F. An unchecked factory can violate that selected F
even though its wildcard upper bound permits nullable results. Rejecting all
such calls merely because the upper bound is nullable would reject the retained
safe narrowing controls. These particular executions do not prove that an
unchecked generic factory is sound for every F. No compiler or language-test
source changes are made in this round, and no runtime NPE is claimed fixed.
Existing handling of wildcard annotations elsewhere is not claimed fully
JSpecify-conformant.

A portable audit is retained in `audits/wildcard_callbacks.py` with Java fixtures
under `audits/wildcard-callbacks/` and replay instructions in `audits/README.md`.
Nine scenarios cover 36 source/JAR/default/supplemental builds: safe narrowing,
a safe misplaced annotation, both bad factory bodies, a recognized exact
nullable result, matching nullable consumers, written F and argument-bound F.
The null-producing lambdas themselves use a recognized nullable List result;
the incompatible unchecked F boundary is isolated from an incidental non-null
lambda result target.

Every accepted build executes. Safe output, expected consumer NPE stack frames,
exact bound annotation paths in javap, structured per-error diagnostics,
command results, source/JAR/class/runner hashes and the complete CLI distribution
are checked and retained. Conservative JAR supplemental input-proof refusals are
counted separately from nullable-result refusals; every error line must belong
to the permitted diagnostic category. Setup errors, unrelated errors, changed
inputs and unexpected runtime results fail the audit. The audit contacts no
network services and starts no Gradle build.

Claude Code and the local advisor-plugin transport are unavailable. The
user-authorized direct Astra advisor independently consulted the specification
and ran 24 separate cells against its own immutable CLI snapshot: ten safe
executions, three recognized result-root refusals, five prior input-proof
refusals and six external NPE observations. Only three of those six reproduce
the original round 125 cases; three additional nullable-upper-bound controls
expose the selected-F trust boundary. All six are external contract probes,
not new compiler regressions or fixes. Astra's evidence-classification finding
was addressed by separating old input refusals from result-root proof and
requiring the expected message on every error line.


Final retained execution under `round126-wildcard-callbacks-v3-final` passed
all 36 builds: nineteen exact safe executions, three recognized result-root
refusals, eight conservative input-proof refusals and six expected external
contract NPE observations. Both initial audit-classification findings were
corrected, and the final nullable-lambda fixture change preserved these counts.
The independent advisor reviewed the final runner and exact annotation paths.
All 33 installed files, the round 126 frozen CLI and round 125 candidate remain
identical by SHA-256; final evidence also matches the runner and fixture hashes.

This audit/documentation-only round runs Python syntax compilation, its complete
36-cell audit, strict MkDocs and diff checks. The full 111-task check is the
already recorded round 125 result (13m43s, 75 AxlBuild tests and 763 conformance
cases); it was not rerun or claimed as a new round 126 execution. Compiler and
language-test sources and all distribution artifacts are unchanged from that
validated revision. No hosted CI result is claimed.

Final runner SHA-256 is `2f04288bebd1020771cbbd9b8f0c3261afdca1e9c75ec4558f5364096aba9f19`;
Probe fixture SHA-256 is `56e371e96918199c67c579e547cb9cf8f14a3e56b271c27f075dfb8066deb1cc`.
Direct Astra's completion review verifies these sources, final retained and
independent comparisons, historical same-source suite evidence, unchanged CLI
identity, annotation-location references and final documentation before commit.
No material finding remains within this audit's stated scope.


## Round 127: explicit scalar callback contracts from unmarked factories

A Java factory outside a null-marked scope can explicitly declare both the
callback input and its non-null scalar result. Its method-owned F bound kept
that declaration in source/default checking, but the conservative factory
comparison refused a safe nullable-input callback in JAR supplemental mode.
A separate written-non-null input probe admitted three NPE executions because
contextual inference erased the callback's input restriction. Both cases use a
known Java consumer; passing through an Axolotl consumer follows a different
existing inference path.

The comparison now admits a narrow declaration-proven exception to the factory
null-marked guard. Its effective SAM result must be an explicitly non-null,
non-generic top-level declared type. Raw generic declarations are excluded even
when their mirror has no type arguments. Every input root must be explicitly
nullable or non-null, and its layout must be a direct type variable or a
non-generic top-level declared type. The attributed callback owner must match
the declared bound owner. Existing result-variable, higher-order, nullable-result
and functional-input vetoes remain. Value, receiver and written F bindings keep
their existing authority; runtime helpers and closed-layout recovery are
unchanged. Recovered shapes remain local to the existing comparison.

This restores declared nullable input permission and enforces declared non-null
input restrictions without making unknown input roots newly strict. An initial
candidate lacking this input-provenance requirement caused an unwanted refusal
of a previously accepted unknown-input control; it was corrected before the
final focused run. No ordinary callback-object root or arbitrary nested result
is made non-null. Existing assertions remain necessary where the Java callback
object's own nullness is unknown.

The tracked matrix covers seventeen scenarios and 68 source/JAR/default/
supplemental builds: asserted and explicitly rooted callbacks, fixed and
value-dependent inputs, typed initialization/assignment, marked-factory control,
constructor use, authoritative F, bare and nullable result controls, unknown
inputs, written-non-null inputs, raw generic results and nested data inputs.
Successful builds execute both flag values with exact output. Optional safe
JAR supplemental refusals require the specific old input-proof diagnostic.
The final focused matrix passed in 13s. Existing conditional/fixed-input and
inherited-override limitations remain independently observed controls rather
than being counted as this round's fixes.

Claude Code and the local advisor-plugin transport are unavailable. Review uses
the user-authorized direct Astra advisor. Its initial recommendation was
refined after comparing the actual Java-consumer counterexample, excluding raw
generic declarations and requiring explicit, simple input contracts. Independent
before/after comparison contains 84 cells: two former false refusals now execute
safely and three written-non-null-input NPE admissions now fail compilation.
The other 79 cells are unchanged. Counts move from 38 refusals, 27 safe
executions and nineteen admitted NPEs to 39 refusals, 29 safe executions and
sixteen unchanged existing NPE observations. There are no new NPE admissions or
safe-case refusals. Those sixteen existing failures remain explicitly outside
this round's narrow fix; no complete callback-safety claim is made. Independent
review found no material implementation issue at the final source identities.


Final local `check` passed all 111 tasks in 13m49s (42 executed, 69 up-to-date):
76 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests and eleven
JavacClasses tests, with zero failures or errors. Bootstrap/fixpoint, self-host,
IDE integrations, Gradle TestKit, Maven and configured library ports passed.
All eight application audits passed under `round127-retained-applications-final`,
as did 424 typed callback inputs under `round127-callbacks-final` and the 28-cell
direct-consumer audit under `round127-direct-callbacks-final` (six safe executions,
sixteen strict refusals, six conservative refusals). The new wildcard audit
under `round127-wildcard-callbacks-final` retains its 36-cell counts unchanged:
nineteen safe executions, three recognized result-root refusals, eight old
input-proof refusals and six external unchecked-contract NPE observations.
All 33 installDist files match immutable `round127-cli-v1-candidate` by SHA-256.
No hosted CI result is claimed.

Direct Astra reviewed compiler blob `98ca18f746d7c17aea003d132a115c5abfe8def7`,
compiler SHA-256 `40b8ae82c5ce6a5e1812d94b7b17d6d63a4a5956a8c127566eec3a2078003aa0`
and test SHA-256 `10b71fdd1cc791a4e29a858db7a7876c1aeeed86d6195afb81bb74b10ad94cda`.
Its completion review covers these identities, the exact five intended deltas
in 84 paired cells, preserved existing failures, complete suite/audit evidence,
all 33 distribution hashes and these notes. No material finding remains within
this bounded scope. Strict MkDocs and git diff checks accompany the final review
before commit.


## Round 128: restored method-return root contracts

Java 21 can omit METHOD_RETURN type annotations from the public method mirror.
The shape path already restored some such metadata, but call-origin checking
read the raw mirror first and classified an explicitly non-null F as an unknown
Java result. JAR supplemental clients therefore needed an assertion even when
the factory had written `@NonNull F`. A nullable actual type argument could
also override an explicit `@NonNull T` return promise in source checking.

Call-origin classification now reads the declaration's restored return root
before consulting ordinary platform provenance. A known non-null root supplies
a non-null value even for an open or nullable inferred type argument. A nullable
root retains its declared origin when the raw mirror exposes it; a qualifier
recovered only from the classfile is classified as hidden so supplemental
checking reports it explicitly. Declaration-target Nullable annotations retain
priority over a conflicting NonNull type-use root. Primitive and void results
are excluded from this new classification. Existing modeled contract-null
results, protobuf defaults, assertions and attempt/fallback handling keep their
prior ordering.

Only root origin is changed. The ordinary functional-return shape guard,
PlatformValues trust classification, field handling and nested callback
permissions remain unchanged. An explicitly non-null declared Function can
still receive the old JAR supplemental child-provenance refusal. A bound-only
non-null annotation does not become an explicit method-return root annotation.
The matrix keeps this distinction observable rather than promoting every child
type to known non-null.

The tracked matrix contains 28 scenarios and 112 source/JAR/default/supplemental
builds: generic factory roots, typed initialization and aliases, assertions,
written/inferred/open nullable type-variable arguments, declared callbacks,
ordinary String/array roots, nullable array elements, nullable callback results,
non-null-only callback inputs, primitive annotation misuse, nullable-root guards,
declaration/type-use conflict, bare and bound-only roots, conditionals and
constructors. Successful builds execute both flag values with exact output.
Expected refusals require nullness diagnostics; the retained declared-Function
JAR supplemental refusal specifically requires the child-provenance diagnostic.

Claude Code and the local advisor-plugin transport remain unavailable; review
uses the user-authorized direct Astra advisor. The first candidate incorrectly
classified recovered-only Nullable as already declared, allowing two new JAR
supplemental NPE executions. Both the unit matrix and Astra caught this before
any full check or commit. Classifying that metadata as hidden fixes the issue
without broadening nested permissions. The corrected independent comparison
covers 132 valid cells: counts move from 55 safe executions, 66 refusals and
eleven admitted NPE observations to 71 safe executions, fifty refusals and the
same eleven NPE observations. Sixteen rejected cases now execute safely; no new
NPE admission is present. Five unchanged refusals change from AXL104 to AXL102:
three recovered Nullable roots become explicit supplemental evidence, while
two cleared NonNull roots expose an existing child/inferred-alias mismatch.
Twenty malformed/parser-type-noise cells from an initial probe draft
are excluded, with corrected controls retained separately.

Ten runtime failures are existing generic-callback controls; an additional
previously unrecorded source-supplemental nullable-array alias also fails in both
baseline and candidate. Its guarded alias is safe in all four modes. This is an
existing limitation, not a regression or a fix, and supplemental checking is not
claimed to replace NullAway. The first draft's two newly admitted NPEs are both
rejected again by the corrected candidate. No material implementation finding
remains in the independently reviewed root-contract scope.


A first complete check exposed one older metadata test whose `default_only`
expectation described the previous platform-root refusal. Independent replay of
that exact annotated JAR confirms only its nullable-result scenario now accepts
in supplemental mode; both non-null and null inputs return legitimate null
without exceptions. The corresponding expectation is updated to success and
executes those two inputs in both modes. Its other two default-only cases retain
the old child-provenance refusal. This six-cell follow-up is separate from the
132-cell comparison and does not change those counts. Final verification is
rerun after the expectation update; the first failed check is not a success claim.


The final focused compatibility run passed both the new 112-build root matrix
and the existing 28-build metadata matrix in 18s, including the newly accepted
nullable-result runtime checks. Compiler sources and the immutable candidate
are unchanged from the corrected independent review.


Final local `check` after the compatibility-test correction passed all 111 tasks
in 6m10s (28 executed, 83 up-to-date): 77 AxlBuild tests, 763 conformance cases,
two ClassfileTypes tests and eleven JavacClasses tests, with zero failures or
errors. Bootstrap/fixpoint, self-host, IDE integrations, Gradle TestKit, Maven
and configured library ports passed or retained their current successful task
results. The first 16m01s full run had exactly the one obsolete expectation;
its failed result is retained separately and is not a passing verification.
All eight application audits passed under `round128-retained-applications-final`,
as did 424 typed callback inputs under `round128-callbacks-final`, the 28-cell
direct audit under `round128-direct-callbacks-final` (six safe, sixteen strict,
six conservative), and the 36-cell wildcard audit under
`round128-wildcard-callbacks-final` (nineteen safe, three recognized result-root
refusals, eight old input refusals and six external unchecked-contract NPE
observations). These all use the unchanged corrected production candidate.
All 33 installDist files match immutable `round128-cli-v2-candidate` by SHA-256.
No hosted CI result is claimed.

Direct Astra reviewed compiler blob `464d708df356fb06e72fdb5b6f215de8c9588241`,
compiler SHA-256 `80e6538bbd5a4a4152a4f680fa312bbe01b047b9fde441ed128ccb35c484da49`
and final test SHA-256 `97a808acac1da2238f698ea3dde3a78aa39b031c656b578ec8146c759f624b24`.
Completion review covers those final identities, the 132 valid paired cells,
separate exact-fixture compatibility follow-up, corrected first-candidate
finding, unchanged existing limitations, final successful check and complete
audit/distribution evidence. No material finding remains within the stated
root-contract scope. Strict MkDocs and git diff checks accompany final review
before commit.


## Round 129: bounded field-root reads and explicit non-null stores

The method-return fix exposed the analogous FIELD metadata gap. A binary
NonNull String field still appeared to be an unknown Java value in supplemental
checking. A NonNull T field with a nullable receiver type argument was treated
as open/nullable even in source checking. Separate client assignment probes
showed that storing null in an explicitly non-null Java field could compile and
then fail when read; this is a write-contract gap rather than a lying Java initializer.

ClassfileTypes now restores FIELD type-use metadata through the same immutable
javac views as other declaration contracts. Metadata tests check root qualifiers,
array levels, type arguments, enclosing owners and type-variable annotations,
including unrelated Tag annotations, repeated restoration and original-symbol
nonmutation. The public API fallback remains the original field mirror.

Field-root checking runs after existing flow-state handling. Raw-visible Nullable
retains declared provenance; recovered-only Nullable remains hidden so the
supplemental checker reports it. A new non-null read proof is restricted to an
actual nongeneric, nonfunctional type without an enclosing instance owner.
Its entire superclass/interface hierarchy must contain no generic owner except
parameterized Comparable<Self>, whose operation consumes the parameter and
returns int. Raw Comparable and Comparable of a different type are excluded.
One-dimensional primitive arrays are also eligible. Other layouts retain their
previous checking path; no ordinary field shape or child permission is restored.

Explicit non-null simple-assignment validation is independent of that read
fence. It applies before the existing assignment branches to every FIELD,
including NullMarked Java, honors Nullable priority, ignores primitive annotation
misuse and checks RHS roots without suppressing them as NullAway-visible.
Nullable/unknown fields retain their existing write path. Existing nested
write-compatibility checks remain in place.

The first broad root-read candidate opened four new JAR supplemental NPE
admissions: a nullable callback result, a nullable List element, a bare List
child and a nongeneric subclass inheriting ArrayList<String>. These exposed
existing child-provenance gaps that a restored non-null root must not hide.
A functional-only fence was therefore insufficient. The final structural fence
keeps those compound read barriers while permitting observed scalar fixes;
explicit non-null stores stay enforced for all root layouts. Root assertions
and other existing child-metadata limitations are not claimed fixed.

The tracked matrix has 46 scenarios and 184 source/JAR/default/supplemental
builds, covering plain/generic scalar fields and aliases, boxed/Object values,
a simple nongeneric parent, Comparable<Self>, raw/different Comparable,
primitive versus reference/multidimensional arrays, generic/raw/functional
field barriers, nullable/bare/conflicting roots, valid and invalid static and
instance stores, NullMarked owners, nullable and strict-unknown RHS values,
assertions, primitive misuse and branch use. Accepted builds execute both flag
values with exact output. Compound JAR supplemental controls require the
retained AXL104 root-provenance refusal. This matrix and the ClassfileTypes test class (two tests) passed together in 21s.

Claude Code and the local advisor-plugin transport are unavailable; the
user-authorized direct Astra advisor reviewed each concrete scope refinement.
Its exact-source 148-cell final replay finds eighteen new safe acceptances,
three newly rejected baseline null-write NPEs, no new NPE admission and no
previously safe refusal. All four first-candidate regressions reject again.
Ten baseline NPE cells remain unchanged and individually recorded. Malformed
indexing, brace-less conditionals and imported-val write attempts were excluded
from nullness evidence; corrected valid controls were replayed with source hashes
and their original annotated JARs. This remains bounded interop verification,
not complete supplemental-checker equivalence to NullAway.


Final local `check` passed all 111 tasks in 12m50s (42 executed, 69 up-to-date):
78 AxlBuild tests, 763 conformance cases, the ClassfileTypes test class's two
tests and eleven JavacClasses tests, with zero failures or errors.
Bootstrap/fixpoint, self-host, IDE integrations, Gradle TestKit, Maven and
configured library ports passed. All eight application audits passed under
`round129-retained-applications-final`, as did 424 typed callback inputs under
`round129-callbacks-final`, the 28-cell direct audit under
`round129-direct-callbacks-final` (six safe, sixteen strict, six conservative)
and the 36-cell wildcard audit under `round129-wildcard-callbacks-final`
(nineteen safe, three recognized result-root refusals, eight old input refusals,
six external unchecked-contract NPE observations). All 33 installed CLI files
match immutable `round129-cli-v2-candidate` by SHA-256. No hosted CI result is claimed.

Direct Astra reviewed NullChecker blob `a3cdf8c565a0e1a938acc2ac054f910d1c25c9c7`,
NullChecker SHA-256 `4d1b6cbed1a295ae5e38d77e56f637e755090c175594513a5650566d19eb1c2d`,
ClassfileTypes SHA-256 `16c90f9426fe8a627f7a9ff997b38e6f178f44857ba72733f6ca9f826f790d97`,
AxlBuildTest SHA-256 `d857eade0d864dc2ddf9bf881566e2bd81fa12e968fdddb392e9a968d5ebdce5`
and ClassfileTypesTest SHA-256 `f0aa76b7af8e10b65e677dd925234e2897224e4d1651933ad8f06d316e57a08d`.
Completion review covers these exact identities, the 148 valid paired cells,
corrected first-candidate regressions, tracked 184-build and metadata verification,
final full-suite and retained-audit results, complete distribution identity and
these notes. No material finding remains within the bounded read/store scope.
Strict MkDocs and git diff checks accompany final review before commit.

## Round 130: reproducible field-contract audit

The bounded field fix now has a standalone replay under
`audits/field_contracts.py` with retained Java fixtures in `audits/field-contracts`.
Its 26 scenarios compare source and an independently compiled annotated JAR in
both default and supplemental checking: 104 builds. Scalar reads cover a
nullable actual generic argument, an inferred alias, a NullMarked owner and
Comparable<Self>. Primitive-array roots are distinct from reference arrays.
Strict negatives cover nullable roots, non-null stores for scalar/generic/
marked/array/List/callback fields, nullable RHS values and direct nullable
List elements and callback results. Nullable, unknown and conflicting qualifier
stores remain safe controls. Unknown binary roots retain their strict refusal;
source inputs retain the existing own-Java trust policy.

Four safe compound JAR supplemental controls permit either the exact previous
AXL104 root-provenance refusal or compilation followed by exact safe execution.
These are array length, List size, callback toString and size on a nongeneric
ArrayList subclass. The nullable List/callback child negatives independently
prevent the broad root-recovery regressions exposed in round 129. Every accepted
build executes, including strict negatives (which always fail the audit if
accepted) and any future conservative positive admission. No NPE is an expected
successful outcome. This audit does not claim to repair existing asserted-root,
array-child or other nested-metadata limitations.

The runner checks per-field javap FIELD annotations at the root and ARRAY or
TYPE_ARGUMENT paths, plus the nested NullMarked owner. Each rejected build must
have only its permitted error code, message family and field/operation subject.
Unformatted or unrelated errors, compiler crashes, setup failures, runtime
exceptions or unexpected output fail. Commands and logs, generated artifacts,
fixture/JAR/class hashes, JDK identity and complete installed CLI hashes remain
in a new evidence directory; runner, fixtures and CLI hashes must not change
during execution. Processes have timeouts and no network or Gradle dependency.

Compiler and backend test sources are unchanged from round 129. Its 111-task
full check (12m50s), 184-build tracked field matrix, metadata tests and retained
application/callback audits remain historical evidence for that exact code;
they are not represented as new full-suite runs in this audit-only round.

Direct Astra reviewed the case policies, exact diagnostic subjects and metadata
paths and independently replayed the finite matrix using a frozen CLI copy.
Simulated subprocess fault probes found that an error printed with exit status
zero could bypass the initial runner's rejection branch. The final runner
explicitly fails this inconsistent success report, as well as crash markers
regardless of exit status. Those injected subprocess results are tests of the
audit's failure handling, not observed compiler failures. Both full matrix
replays use the corrected runner before completion review. Claude Code and the
local advisor-plugin transport remain unavailable; this is the authorized
direct Astra fallback.

Final root replay under `round130-fields-v2-final` and Astra's independent replay
both pass all 104 builds: 50 exact-output safe executions, 50 strict rejections
and four separately counted conservative root refusals. The corrected runner's
seven simulated subprocess scenarios all have their expected outcomes,
including rejection of zero-exit errors and accepted conservative NPEs, while
future safe conservative acceptance remains permitted. All 33 installed CLI
files match round 129 by SHA-256; the four relevant compiler/backend-test source
files match commit `9017f04e` byte for byte. Python compilation, strict MkDocs
and git diff checks pass. Direct Astra's completion review pins the final
runner, both fixtures and all three documentation files and records no remaining
material finding within this audit's scope. No new compiler fix or hosted CI
result is claimed in this round.

## Round 131: nullable array-field children

Actual-JAR probes reproduced an admitted NPE in supplemental checking when
`Arrays.asList(Probe.arrayNN).get(0).trim()` read a null element from a field
whose element type was explicitly Nullable. Source checking and binary default
checking rejected the nullable child. Asserting the array root, copying it to
inferred aliases and converting it to a List could retain the same missing
binary child evidence. The round-129 non-null root fence does not by itself
protect arguments passed through these generic conversions.

NullChecker now adds a negative-only shape overlay for binary FIELD declarations
whose declared type is an array. ClassfileTypes already restores the FIELD
annotation paths. The overlay follows ARRAY components and the leaf's root,
adds only explicit Nullable bits, ignores primitive leaf annotation misuse and
removes the overlay's own root before joining it with the existing shape.
Joining preserves existing Java provenance and flow shapes. Static/instance
member selection and imported field identifiers share the path. A generic T
field instantiated as an array is outside this declaration-array scope.

The recovery stops at a leaf's root: it does not enter type arguments of a List
or Function and does not infer non-null permission. No non-null field-root
fence, callback input permission, global platform policy or classfile symbol is
changed. Bare arrays without an explicit nullable child annotation and explicit
assertions on a selected child can still admit existing runtime failures;
those are recorded separately from corrected nullable-contract cases.
Existing nested FIELD store compatibility is also outside this read overlay:
assigning a nullable-element array into a non-null-element array field can
still admit an old failure even when both roots are non-null. The round-129
root-store check is not a complete nested-array write proof.

The tracked matrix has twenty scenarios and eighty source/JAR/default/
supplemental builds, with both flag values executed for every accepted build.
It covers direct conversion, root assertions, aliases, a strict List target,
nullable List handling, non-null children, nullable array roots, nullable inner
arrays, deeper nullable leaves, an explicitly nullable T[] component, primitive
annotation misuse, reassignment, conditional joins and imported field names.
A compound root-only control still requires its old binary supplemental AXL104
refusal. The final focused run passed in 41s. The generic fixture's non-null
factory root and actual String[] backing isolate the T[] child; an explicit
row null guard avoids an unrelated existing NullAway refusal on a safe-navigation
primitive length expression. No fix for that old refusal is claimed.

Claude Code and the local advisor-plugin transport remain unavailable. The
user-authorized direct Astra advisor independently reproduced the missing
nullable child, challenged the array-only and negative-only boundaries,
reviewed the production patch and tracked matrix, and compared immutable
baseline/candidate CLI snapshots with actual annotated JARs.

Astra's completed comparison covers 104 valid paired cells (208 baseline and
candidate builds), with identical client sources and byte-identical annotated
fixture classes. Eleven baseline JAR supplemental NPE admissions now reject.
There are no new NPE admissions, no new acceptances and no formerly safe
refusals. All fifty baseline and thirty-nine candidate accepted cells execute.
Thirteen observed failures remain unchanged: four explicit child assertions,
four bare element types, four nested static FIELD stores and one nested List
child. Four malformed primitive-length-toString cells are excluded; corrected
row controls are paired instead. Guarded inner rows remain safe in all modes;
the old safe-navigation length refusal remains unchanged. These results support
the selected explicit Nullable ARRAY-path fix, not general supplemental
checker equivalence or complete array safety.

A separate root replay pairs all eighty cells of the final tracked matrix
against the old and final CLI, checks both flag values on successful executions,
and verifies identical client sources and fixture classes. It closes eight
baseline NPE admissions, preserves thirty-five exact-output safe cells and thirty-seven refusals,
and records no remaining NPE, new NPE, safe refusal or other behavior delta in
that selected matrix. These eighty cells are a separate selection from Astra's
104-cell boundary comparison; the totals are not combined.

Final local `check` passed all 111 tasks in 21m18s (42 executed, 69 up-to-date).
All thirteen backend suites have zero failures or errors, including 79 AxlBuild
tests, 763 conformance cases, two ClassfileTypes tests and eleven JavacClasses
tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle TestKit, Maven
and configured library ports passed. All eight applications and 424 typed
callback inputs passed, as did the retained field audit (104: fifty safe,
fifty strict, four conservative), direct audit (28: six safe, sixteen strict,
six conservative) and wildcard audit (36: nineteen safe, three result-root
refusals, eight prior input refusals, six separately recorded external unchecked
contract NPE observations). Those wildcard observations are not new compiler
failures or safe executions.

The installed CLI matches all 33 files of immutable
`round131-cli-v2-candidate` by SHA-256. Strict MkDocs, git diff checks and direct
Astra's completion review cover the exact final production, test and two
documentation files, full check, independent paired comparisons and retained
audits. No material finding remains within this bounded array-read scope.
No hosted CI result or general nested-field safety claim is made.

## Round 132: explicit non-null array-field stores

The previous read overlay intentionally left nested FIELD assignments alone.
A fresh actual-JAR/source replay confirmed that assigning a nullable-element
String[] into a field declaring non-null elements could compile in both default
and supplemental checking, then fail when the target field was read. A root
assertion says nothing about element contracts. Static explicit non-null child
stores reproduced NPEs in all four baseline modes.

Simple FIELD assignments now have an independent explicit array-component
check, in addition to the existing field-root validation. It applies only when
the declaration and actual RHS are arrays, restores binary target FIELD
metadata, and walks the target's ARRAY edges. At each component root, an
explicit NonNull qualifier without Nullable rejects a nullable RHS shape bit.
Primitive leaves are ignored; row references of primitive arrays remain
checkable. The walk stops at the target's leaf even if the actual value has
more dimensions: Object[] can safely hold String[] objects whose own elements
are nullable. No generic or functional leaf arguments are entered, no positive
permission is inferred and no Java provenance bit is cleared.

This is a one-way preservation check for explicit non-null component promises.
Bare target children, receiver-bound bare T[], implicit NullMarked defaults and
unknown RHS child provenance retain their previous paths. Assigning a non-null
element array to a nullable-element alias and subsequently mutating that alias
can still break the original array contract. Full mutable-array invariance,
array element writes and general field compatibility are not claimed fixed.
Nullable takes priority over a conflicting NonNull qualifier at a component.
A nullable array root can still require non-null children when an array value
is stored; assigning null to that nullable root remains permitted.

The tracked matrix has 28 scenarios and 112 source/JAR/default/supplemental
builds, executing both flag values for every accepted final cell. Assignment-only
negatives require the new write-specific AXL102 diagnostic so a later read
barrier cannot masquerade as write coverage. The marked-owner default cases
retain their earlier NullAway type-mismatch refusal; supplemental marked cases
require the new write diagnostic. An inferred alias around a conditional avoids
an earlier contextual NullAway rejection and isolates conditional shape
propagation. The final focused matrix passed in 40s.

Controls include static/instance/generic and NullMarked fields, aliases and
conditional joins, nullable roots and children, covariant Object[] storage,
multidimensional leaf/row contracts, primitive annotation misuse, conflicting
qualifiers, bare target components and unknown RHS provenance. The static
post-store read reproduces the original NPE boundary; most other negatives
return immediately after the assignment to prove checking occurs at the write.
Retained bare/unknown controls only establish unchanged acceptance for those
specific programs, not safety of future reads or alias mutation.

Claude Code and the local advisor-plugin transport remain unavailable. The
authorized direct Astra advisor independently reproduced the store gap,
reviewed the target-directed boundary and exact production patch, and checked
that primitive leaf exclusion does not disable non-null int[] row contracts.

The independent main replay pairs one hundred valid cells with exact client
sources and byte-identical fixture classes: baseline eight refusals, thirty-nine
safe executions and fifty-three NPEs become forty-seven refusals, the same
thirty-nine safe executions and fourteen unchanged NPEs. Thirty-nine baseline
NPE cells are closed, with no new admission, NPE or safe refusal. A disjoint
twelve-cell primitive-row comparison adds four closed NPEs and eight unchanged
safe controls. Thus the 112 independent paired cells close 43 NPE admissions;
this selection is separate from the tracked 112-build matrix.

The fourteen remaining main-replay failures are four bare receiver-bound T[]
targets, two implicit NullMarked child-default supplemental cells, four bare/
unannotated RHS compatibility cells and four nullable-target covariance alias
mutations. The bare-source fixture's Java initialization does not violate an
annotated Java contract; these are existing checker boundaries, not external
contract violations or new regressions. Prior self-assignment/lint controls
are replaced by exact-source valid reruns before classification. Every accepted
baseline and candidate cell executes, and no unrelated diagnostic or setup
failure is counted as a nullness refusal.

Final local `check` passed all 111 tasks in 15m43s (42 executed, 69 up-to-date).
All thirteen backend suites have zero failures or errors, including 80 AxlBuild
tests, 763 conformance cases, two ClassfileTypes tests and eleven JavacClasses
tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle TestKit, Maven
and configured library ports passed. All eight application audits and 424
typed callback inputs passed. Retained field (104: fifty safe, fifty strict,
four conservative), direct callback (28: six safe, sixteen strict, six
conservative) and wildcard (36: nineteen safe, three recognized result-root
refusals, eight prior input refusals, six separately classified external
unchecked-contract NPE observations) audits passed with unchanged expectations.
Those six deliberate external wildcard observations are distinct from the
fourteen retained array compatibility/alias failures in this round's replay.

The installed CLI matches all 33 files of immutable
`round132-cli-v1-candidate` by SHA-256. Strict MkDocs, git diff checks and direct
Astra's completion review cover the exact final production, test and two
documentation files, full check, 112 independent paired cases and retained
audits. No material finding remains within the explicit non-null component
store scope. No hosted CI result, complete field compatibility or general
mutable-array soundness claim is made.

## Round 133: reproducible array-field store audit

`audits/array_stores.py` and retained fixtures under `audits/array-stores` make
the explicit array-store fix replayable without Gradle or network services.
Twenty-six scenarios produce 104 source/JAR/default/supplemental builds. They
cover static/aliased/conditional and generic assignments, marked owners,
nullable roots and children, conflicting qualifiers, target-directed Object[]
covariance, nested rows/leaves and primitive int[][] row contracts. The primitive
row controls extend the standalone audit; round 132 covered them through its
independent twelve-cell comparison, not its tracked 112-build matrix.

Each strict negative must reject with the precise AXL102 array-field write
message and expected field subject, or its distinct root-null message.
Marked-owner default checking may report its earlier exact String[] versus
String?[] NullAway mismatch before the supplemental checker runs. Every error
line must match the case policy; no generic nullness failure is sufficient.
Most negatives return after the assignment so a later read cannot satisfy the
write proof. Safe targets and covariance depth-stop controls must compile.
Every accepted cell executes both flag values with exact output and empty
stderr. A negative that compiles always fails; the runner has no expected-NPE
policy and makes no complete mutable-array safety claim.

The script verifies exact per-field javap FIELD root and ARRAY paths, including
two array levels, primitive row references versus primitive leaves, generic
T[] signatures, the factory's nullable actual type argument and a nested
NullMarked owner. It retains commands, logs, generated classes, JAR and hashes;
runner, fixture and complete CLI identities must not change during execution.
Processes have timeouts; setup failures, compiler crashes, unrelated or
unformatted diagnostics, zero-exit error reports and unexpected runtime output
fail rather than being counted as a refusal.

Compiler and backend tests are unchanged from commit `bd4db705`. Its full
111-task check (15m43s), tracked 112-build matrix, independent 112 paired cells
and retained application/callback/field audits remain evidence for that exact
code. No new full-suite run is claimed for this audit-only round. Existing bare,
implicit-default, unknown-child and alias-mutation boundaries are unchanged.

Direct Astra reviewed the finite policies and exact fixtures, then independently
replayed the audit using its own frozen 33-file CLI copy. Thirteen injected
subprocess fault/control scenarios have their expected outcomes: unrelated,
wrong-subject and unformatted errors, status-zero error reports, compiler crash
markers at either exit status, setup failure, timeout with retained partial
output, runtime NPE and status-zero stderr exception all fail. Valid safe output
and a precise write refusal pass; a compiled strict negative fails. Additional
diagnostic-policy checks reject the old marked-owner mismatch in supplemental
mode and wrong codes/fields. A deliberately wrong primitive-row metadata depth
is rejected. These simulations verify the audit's failure handling; they are
not observed failures in the production compiler. Claude Code and the local
advisor-plugin transport remain unavailable, so this is the authorized direct
Astra fallback.

Final root and independent Astra replays both pass all 104 builds: 56 accepted
safe cells execute both flags with exact output and empty stderr, and 48 strict
negatives reject. All 33 installed CLI files match round 132 by SHA-256; compiler
and backend test sources remain byte-identical to `bd4db705`. Python compilation,
strict MkDocs and git diff checks pass. Direct Astra's completion review pins
the final runner, both fixtures and all three documentation files and records
no material finding within this standalone replay's scope. No new compiler fix,
full Gradle run or hosted CI result is claimed in this round.

## Round 134: constructor-bound bare T array stores

The explicit component check left a reproduced generic boundary: after
`val p = Probe<String>(...)`, storing nullable elements into the Java field
`T[] bare` could compile in all four source/JAR/default/supplemental modes and
fail on a later non-null String read. The field has no explicit NonNull
component annotation, but the written receiver instantiation fixes T to a
non-null String. A missing Shape slot alone is not proof: NONE can also mean
an unknown Java layout or an omitted argument.

The array assignment check now recognizes a narrowly sourced bare class-T
promise. The type parameter must belong to the field's exact declaring class.
A direct constructor must have a written type argument at that slot, an exact
owner match, a declared reference actual argument and no Nullable qualifier.
Stable inferred local aliases may trace back to that constructor, including
successful root assertions; receiver reference reassignment prevents that
trace. Mutating a field of the receiver does not erase the receiver's type
argument. There is no inference from ordinary Java factories, raw/diamond
arguments, subclass bindings, open/captured/array actual arguments, explicitly
typed locals or conditional receiver origins. Those need separate authority
models rather than interpreting NONE as non-null.

The first candidate followed root assertions through an erased raw receiver
view and then reused the older constructor's String argument. Astra reproduced
six newly refused raw-view cells and four raw-to-typed round-trip cells. The
final predicate vetoes a missing, open, nullable or Java-unknown argument at
every recursive hop before tracing provenance. Only parentheses are transparent:
global value unwrapping also strips Java casts and type witnesses, which are
not constructor authority in this path. Typed/witnessed views cannot resurrect
an argument erased by an intermediate raw view. The tracked matrix retains
raw-wrapper and raw-round-trip controls. These are corrections to the candidate,
not new fixes relative to the published baseline.
A further valid-source challenge used unqualified
`Nulls.inferred<Probe>(...).value()` and exposed six analogous second-candidate
refusals (four raw views and two supplemental nullable views). Parentheses-only
tracing restores all six; two nullable default cells retain their earlier type
mismatch. Axolotl source cast syntax is unsupported: eight cast parser controls
are excluded rather than counted as behavioral proof. The unqualified direct
witness now has a permanent regression row. An initial full check was canceled
before this test addition; only the subsequent final full check is used below.

Explicit Nullable on the declared T use still overrides a non-null constructor
binding; explicit NonNull still excludes null for a nullable actual binding.
The target-directed ARRAY walk and primitive exclusions are unchanged, and
nothing enters the generic/callback arguments or array layout hidden inside T.
This does not enforce full mutable-array invariance or repair unknown RHS
provenance, implicit Java defaults, all receiver expressions or alias mutation.

The tracked matrix has twenty-three scenarios and ninety-two four-mode builds. It covers
direct construction, stable variables, alias chains, assertions,
Objects.requireNonNull, field mutation, nullable bindings, non-null RHS values
and explicit qualifier overrides. Retained factory, typed-local, reassigned,
conditional, diamond and inherited receiver cases return after their write;
their admitted executions demonstrate unchanged behavior for those particular
programs, not safety of future reads. Every final admitted cell executes both
flag values. New negatives require the array-field write-specific AXL102
rather than relying on a later read barrier. The final 92-build focused matrix passed in 39s with the corrected receiver-view guards.

Direct Astra independently reproduced the original four NPE cells, challenged
missing-slot and Java-supertype authority, reviewed the production predicate and
tracked matrix, and replayed 104 exact-source paired cells. Baseline ten
refusals, eighty-four safe executions and ten NPEs become thirty-four refusals,
sixty-four safe executions and six unchanged NPEs. Four original NPE admissions
close. Twenty additional guarded/unused-read programs now reject because their
writes violate the known non-null constructor binding, even though their old
observed execution avoided a null dereference; these are intended contract
rejections, not NPE-derived fixes. All sixty-four ordinary safe controls remain
safe, and there is no new admission or NPE. The six retained NPEs in this
selection are unknown RHS compatibility and implicit marked-default boundaries;
other previously documented alias-mutation limits remain outside this change.

Final independent verification covers 148 source-valid paired cells, including
the 104 primary and 44 additional boundary controls. Baseline 26 refusals,
112 safe executions and ten NPEs become fifty refusals, ninety-two safe
executions and six unchanged NPEs. This includes the four intended NPE closures
and twenty intended constructor-contract refusals, with no new admission or
NPE. All ten first-candidate raw regressions and six second-candidate witness
regressions are restored to baseline behavior. Paired Axl sources and fixture
class bytes match across compiler phases; all admitted cells execute. Fifty-nine comparable emitted
source-fixture class sets also match. The eight unsupported-cast parser cells
are excluded. No remaining production correctness blocker was found within
this constructor-origin scope.

The subsequent final local `check` passed all 111 tasks in 17m34s (40 executed,
71 up-to-date). All thirteen backend suites have zero failures or errors,
including 81 AxlBuild tests, 763 conformance cases, two ClassfileTypes tests
and eleven JavacClasses tests. Bootstrap/fixpoint, self-host, IDE integrations,
Gradle TestKit, Maven and configured library ports passed. The earlier canceled
run is not a full-check result. All eight applications and 424 typed callback
inputs passed. Retained field (104: fifty safe, fifty strict, four conservative),
direct (28: six safe, sixteen strict, six conservative), wildcard (36: nineteen
safe, three recognized result-root refusals, eight prior input refusals, six
separate external unchecked-contract NPE observations) and array-store (104:
fifty-six safe, forty-eight strict) audits passed with their existing policies.

The installed CLI matches all 33 files of immutable
`round134-cli-v3-candidate` by SHA-256. Strict MkDocs, git diff checks and direct
Astra's completion review cover the exact final production, test and two
documentation files, completed full check, 148 valid paired cases, restored
candidate regressions and retained audits. Claude Code and the local advisor
transport remain unavailable; direct Astra is the authorized fallback.
No material finding remains within the constructor-origin authority scope.
No hosted CI result or general receiver/array soundness claim is made.

## Round 135: scoped defaults for concrete array components

A fresh source/JAR replay confirmed that assigning nullable elements into
`String[]` of a NullMarked Java class still compiled in supplemental checking
and failed at the subsequent String read. Default checking already refused
the write with a type mismatch. Explicit qualifiers and constructor-bound bare
T fixes did not establish the class/array defaults supplied by a null-marked
scope.

The array-field assignment check now accepts a scoped implicit non-null promise
for DeclaredType and ArrayType component roots, retaining Nullable priority and
primitive leaf exclusion. Bare T, captures and other open layouts do not become
non-null merely because of the scope; existing explicit and constructor-origin
checks remain separate. A nullable outer root does not relax its elements,
and a nullable row does not relax its own leaf contract. The target-directed
ARRAY walk stops at a declared leaf, including List<Nullable> or Object views.
Field declaration scope determines the promise, not the receiver subclass's
annotations or the scope of a hidden field with a different declaration.

[JSpecify's null-marked-scope rules](https://jspecify.dev/docs/spec/#null-marked-scope)
require more than the existing generic trusted-scope helper. The new local
proof walks enclosing declarations using qualified JSpecify NullMarked and
NullUnmarked names. A unique nearest marker wins; both together are skipped.
If no nearer marker decides first, qualified kotlin.Metadata on a top-level
class stops a package default. Explicit inner or top-level NullMarked therefore
still wins over Metadata, while Metadata on a member alone does not suppress
the package scope. Unrelated annotation lookalikes have no authority. Java
parent-package defaults do not extend into child packages. The global trusted
scope policy is unchanged; this is the proof for new array-component checks.

The simple first candidate reused the old scope helper and wrongly refused
four Java/real-Metadata supplemental controls and one actual Kotlin-compiled
Array<String?> JAR control. The final local scope walk restores all five. Two additional supplemental
lookalike controls were also wrongly refused by that candidate because an
unrelated NullMarked simple name was treated as authority; qualified markers
restore both. All seven corrected candidate-only regressions are included in
the final 214-cell comparison rather than added to its count.
Independent Kotlin evidence uses the real cached kotlin-stdlib annotation and
bundled kotlinc, with javap confirming Kotlin metadata payload and JetBrains
NotNull only at the field root. Existing default-mode refusals for those
Kotlin views are retained, not claimed repaired by this local supplemental fix.

Tracked verification comprises 21 ordinary Java scenarios in all four modes
(84 builds), plus fourteen supplemental source/JAR scope scenarios (28 builds).
The marker test uses a minimal runtime-retained kotlin.Metadata annotation as
a qualified-name/placement oracle, explicitly not Kotlin ABI emulation; the
independent real-annotation/compiled-Kotlin probes supply that separate evidence.
Tests cover real nullable row/leaf sources, primitive row references versus
leaves, nearest marked/unmarked/remarked overrides, declaration/receiver
inheritance and hiding, generic nullable T, Kotlin marker precedence,
lookalikes, dual markers and package noninheritance. Every accepted cell runs
both flag values. New supplemental negatives require the array-field write
AXL102; the generic nullable-binding default control retains its exact existing
T[] versus String?[] mismatch. The final focused 112-build run passed in 20s.

Direct Astra reviewed the scope predicate and primary specification, then
completed 214 valid paired cells. Baseline 65 refusals, 139 safe executions and
ten NPEs become 111 refusals, ninety-five safe executions and eight unchanged
NPEs. Two original supplemental NPEs close. Forty-four guarded/unused-read
programs now reject because their writes violate the known default component
contract; they are intended contract refusals, not NPE-derived fixes. All prior
refusals and ninety-five ordinary safe controls remain unchanged. No new
admission or NPE occurs. Eight unknown-RHS and alias-mutation failures remain
outside the fix. Paired source and fixture class identities match across
compiler phases, including fifty-one comparable emitted-source fixture sets.
Self-assignment/lint and capture-type-invalid controls are excluded and replaced
where appropriate before counting behavioral evidence.

Final local `check` passed all 111 tasks in 16m08s (42 executed, 69 up-to-date).
All thirteen backend suites have zero failures or errors, including 83 AxlBuild
tests, 763 conformance cases, two ClassfileTypes tests and eleven JavacClasses
tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle TestKit, Maven
and configured library ports passed. All eight applications and 424 typed
callback inputs passed. Retained field (104: fifty safe, fifty strict, four
conservative), direct (28: six safe, sixteen strict, six conservative), wildcard
(36: nineteen safe, three recognized result-root refusals, eight prior input
refusals, six distinct external unchecked-contract NPE observations) and
array-store (104: fifty-six safe, forty-eight strict) audits passed unchanged.

The installed CLI matches all 33 files of immutable
`round135-cli-v2-candidate` by SHA-256. Strict MkDocs, git diff checks and direct
Astra's completion review cover the exact final production, test and two
documentation files, completed full check, 214 valid paired cells, seven
restored candidate-only regressions, real Kotlin evidence and retained audits.
Claude Code and the local advisor transport remain unavailable; direct Astra
is the authorized fallback. No material finding remains within this scoped
concrete-component default proof. No hosted CI result or general Kotlin,
generic-array or mutable-alias soundness claim is made.

## Round 136: writer-local UNKNOWN Java array components

Fresh strict source/JAR probes reproduced an unannotated String component
stored into a Java field requiring non-null elements. A NonNull array root
and `!!` on that root do not establish an element contract. Both JAR modes
could admit the store and later throw. Owned source also admits it under the
existing explicit own-code trust policy, which this round preserves.

The array-field writer now computes separate negative UNKNOWN evidence in
strict mode. It follows parentheses, known root-only requireNonNull operations
and stable inferred local aliases, then inspects a resolved external Java FIELD
array declaration. Recovered FIELD metadata classifies each ARRAY component
root. Unannotated concrete declared/array roots are UNKNOWN unless their own
qualifier or qualified marked default supplies a contract. TypeVariable roots
and generic/SAM leaf arguments remain on their existing paths. Explicit Nullable
keeps the known-nullability AXL102 diagnostic; missing child information at a
non-null target gets a distinct writer AXL104. The target's explicit/default/
constructor authority is unchanged, as is target-directed covariance depth.

This mask is local to the assignment check: it is never merged into general
value shapes, reads or callback permissions. Root-sensitive isPlatform cannot
be its gate because a root NonNull annotation would hide unspecified children.
Conversely, the existing generic fromJava flag can be true for explicitly
NonNull children, so it is not used as UNKNOWN proof. Explicit/default component
contracts are checked directly from recovered declaration metadata.

The trust gate ignores root qualifiers while preserving owned source/class
paths, configured package/class/member trust, existing library and JDK models
and metadata-bearing Kotlin declarations. Kotlin exclusion preserves existing
API behavior; it is not a claim of non-null Kotlin elements. Relaxed mode is
unchanged. Arbitrary calls, typed witnesses, reassigned aliases and unresolved
bindings are outside the new origin trace. Unknown provenance elsewhere,
owned/trusted/relaxed failures and mutable-array alias invariance remain known
boundaries rather than repaired cases.

Astra found that the initial tracer's element() lookup silently unwrapped a
Nulls.typed(...).value() expression despite parentheses-only traversal. The
final tracer requires direct Identifier/MemberSelect syntax before that lookup
and resolves requireNonNull from the actual method-select node. This restores
the opaque-witness controls instead of borrowing a deferred origin. A permanent
witness regression verifies the boundary; actual Kotlin-compiled controls also
preserve their prior safe and failure outcomes.

Tracked verification adds 24 four-mode scenarios (96 builds), extending the
metadata oracle to fifteen supplemental source/JAR scenarios (30 builds) with
a Kotlin-marked source in an otherwise unmarked package. The older 112-build
array-store matrix changes only its two strict-JAR UNKNOWN expectations to the
new AXL104; owned-source cells remain accepted. All three matrices together
passed 238 builds in 24s. Every admitted tracked program runs both flag values;
owned/trusted/relaxed compatibility controls return safely after the store and
do not prove future reads safe. The tests distinguish UNKNOWN AXL104 from
retained Nullable AXL102, and cover actual explicit NonNull roots despite an
imprecise generic fromJava flag, primitive components, generic/callback leaf
roots, covariance depth, trust/class directories, reassignment and witnesses.

Independent direct Astra verification pairs 142 valid cells. Baseline eighteen
refusals, seventy-four safe executions and fifty NPE observations become
thirty-eight refusals, sixty-four safe executions and forty unchanged NPEs.
Exactly twenty intended strict-JAR writes now refuse: ten NPE admissions close
and ten runtime-safe writes also refuse because their declarations supply no
non-null component contract. These are intended strict-policy refusals, not
demonstrated crashes. Ordinary safe controls and all prior refusals remain
unchanged, with no unrelated admission/refusal/NPE. All eight witness cells
return to baseline behavior; Kotlin, configured trust, own-code/class-directory
and relaxed boundaries are preserved. Sources, generated Java and fixture class
identities match across compiler phases; admitted runtime output is checked.
Two unrelated self-assignment/lint controls are excluded from the valid count.

Final local `check` passed all 111 tasks in 16m16s (42 executed, 69 up-to-date).
All thirteen backend suites have zero failures or errors, including 84 AxlBuild
tests, 763 conformance cases, two ClassfileTypes tests and eleven JavacClasses
tests. Bootstrap/fixpoint, self-host, IDE integrations, Gradle TestKit, Maven
and configured library ports passed. All eight applications and 424 typed
callback inputs passed. Retained field (104: fifty safe, fifty strict, four
conservative), direct (28: six safe, sixteen strict, six conservative), wildcard
(36: nineteen safe, three recognized result-root refusals, eight prior input
refusals, six distinct external unchecked-contract NPE observations) and
array-store (104: fifty-six safe, forty-eight strict) audits passed unchanged.

The installed CLI matches all 33 files of immutable
`round136-cli-v2-candidate` by SHA-256. Strict MkDocs, git diff checks and direct
Astra's completion review cover the exact final two production files, test and
two documentation files, completed full check, 142 valid paired cases,
corrected opaque-witness origin trace and retained audits. Claude Code and the
local advisor transport remain unavailable; direct Astra is the authorized
fallback. No material finding remains within this writer-local strict Java
FIELD provenance scope. No hosted CI result or general array/value-flow
soundness claim is made.

## Round 137: explicit runtime identity provenance for array writes

Round 136 deliberately stopped UNKNOWN tracing at type-witness calls instead
of relying on generic element()/typedValue unwrapping. This round adds an
explicit negative-evidence model for three proven runtime operations:
Nulls.box returns its argument, while Nulls.typed and Nulls.inferred only store
the argument in their Typed/Inferred records and value() returns that same
reference. Independent runtime and javap checks confirm no array element is
validated or copied. Packaging alone therefore supplies no missing non-null
component contract.

Only the array writer's UNKNOWN origin trace changes. Calls must resolve by
method-select symbols to the exact axl.lang.Nulls declaration and name, with
one argument, with an array operand and array result for the recognized
identity expression. Typed/Inferred additionally require the
exact matching record value accessor, zero accessor arguments and a direct
factory receiver (parentheses are transparent). Qualified and unqualified
spellings behave identically. Array rank need not match under legal covariance;
the existing target-directed component walk still stops at target depth.

No global shape/read/callback model or positive constructor-origin authority
changes. Factories/accessors with matching names but different owners remain
opaque, including sanitizers in axl.lang.Impostor and a foreign typed factory
that returns the actual Runtime Typed record. present, wrapper aliases,
reassigned wrappers and arbitrary calls remain outside this first identity
slice; stable aliases of the resulting array use the existing origin trace.
Owned code, class directories, configured trust, relaxed mode, Kotlin, explicit
NN/Nullable and qualified defaults keep their existing policies.

Independent direct Astra verification pairs 248 valid cells: baseline 36
refusals, 120 safe executions and 92 NPE observations become 66 refusals, 108
safe executions and 74 unchanged NPEs. Exactly thirty intended strict-JAR writes
now refuse: eighteen NPE admissions close and twelve runtime-safe UNKNOWN
writes lack a declared non-null component contract. There is no unrelated
admission/refusal/NPE. Sources, generated Java and fixture classes match across
compiler phases; seven separately compiled fixture sets and 103 comparable
emitted-source sets match. Every admitted runtime outcome is checked. Four
attempts to import a foreign Nulls under the reserved unqualified name fail
AXL011; they are excluded and replaced by valid fully qualified lookalikes.

The tracked matrix adds 45 four-mode scenarios (180 builds), covering
qualified/unqualified typed, inferred and box; unknown unsafe/safe, explicit
NN, Nullable and marked-default sources; root assertions, parentheses, nested
identities and array-result aliases; covariance; exact owner/accessor/factory
controls; and trust/class-directory/relaxed boundaries. Both flags execute for
every admitted cell. The earlier 96-build field matrix changes its safe
UNKNOWN typed-witness case to the intentional strict-JAR AXL104 expectation,
preserving own-source execution. Both matrices passed together: 276 builds in
32s. An initial plain-Java fixture setup error from annotating a qualified
scoping construct was corrected with a simple imported type before this run;
it is not counted as a nullness refusal. The implementation and test boundaries
are independently reviewed; present/wrapper aliases/constructor witnesses remain
unchanged in the larger comparison.

Final verification passed on these production and test sources: the full
111-task check in 17m47s (42 executed, 69 up-to-date), including all thirteen
backend suites with zero failures/errors: 85 AxlBuildTest, 763 Conformance,
two ClassfileTypes and eleven JavacClasses tests. Bootstrap/fixpoint, self-host,
IDE/LSP, build integrations and configured ports passed. All eight retained
application audits and 424 typed-callback inputs passed, alongside field
contracts (104: fifty safe, fifty strict, four conservative), direct callbacks
(28: six safe, sixteen strict, six conservative), wildcard callbacks
(36: nineteen safe, three result-contract refusals, eight prior input refusals,
six external unchecked-contract NPE observations) and array stores
(104: fifty-six safe, forty-eight strict).

The installed CLI matches all 33 files of immutable
`round137-cli-v1-candidate` by SHA-256. Strict MkDocs and git diff checks,
followed by independent direct Astra completion review, cover the exact final
production, test and two documentation files, full check and retained audits.
Claude Code and the local advisor transport remain unavailable; direct Astra
is the authorized fallback. No hosted CI result or general array/value-flow
soundness claim is made.

## Round 138: retained runtime array-identity audit

The standalone array-store audit now retains round 137's runtime identity
boundary. Its original twenty-six scenarios remain intact. Thirty-two added
scenarios bring the matrix to 58 cases and 232 source/JAR ×
default/supplemental builds: typed/inferred/box, qualified and unqualified,
each with UNKNOWN null-filled, UNKNOWN safe-content, explicit NonNull and
explicit Nullable elements; plus array-result aliases, parentheses, nested
identities, covariance depth, nullable destinations and three sanitizers.

UNKNOWN components require the exact writer-local AXL104 for external JARs;
owned-source acceptance remains deliberate. Accepted null-filled source
controls only store the array and return safe: this audit does not claim their
subsequent element reads would be safe. Explicit Nullable writes require the
precise AXL102; known NonNull and sanitizer controls dereference their stored
contents. Every admitted cell executes both flag values with exact safe output
and empty stderr. An accepted strict negative always fails, even if runtime
contents happen to be safe. Runtime NPEs are failures, never expected outcomes.

The Java fixture now includes root-only NonNull UNKNOWN fields and sanitizers
with a foreign accessor, a foreign factory returning the actual runtime Typed
record, and an axl.lang.Impostor.box. The latter two isolate exact factory
owner identity from matching accessor and package/name. The fixture is compiled
into an actual JAR using the installed runtime; javap checks UNKNOWN fields
have no ARRAY annotations and the declaration has qualified NullUnmarked,
alongside all retained per-field paths, generic signatures and marked-owner
checks. Runner, fixture and all CLI file hashes must remain stable throughout.

Astra's initial review identified substring diagnostic matching as a potential
false positive. The runner now parses the terminal diagnostic code and compares
the whole substantive message, including the exact field, for both new and
legacy expectations. The two initial full replays were intentionally stopped
before this revision and are retained as interrupted, not passing evidence.
The advisor's initial JRE-only setup attempt also failed before compiling any
fixture and is excluded from validation counts.
The first exact-message revision then exposed four root-null oracle failures:
the existing diagnostic includes a recovery-hint suffix, omitted from the
expected string. Both replays were stopped again; the runner was corrected to
match the complete existing message. Replaying all previous round 137 rejection
messages confirmed that only these four root-null cells needed this adjustment.
These interrupted runs are not counted as final passes.

Final v3 replay and independent direct Astra replay both passed all 232 builds:
102 strict refusals (72 exact AXL102, 30 exact AXL104) and 130 safe executions,
with 260 flag invocations per replay. The original 104 cells retain their
48-refusal/56-safe split. Astra's 25 isolated runner controls passed their
expected outcomes: four valid controls accepted and twenty-one deliberately
invalid controls rejected, including wrong code/subject, embedded diagnostic
codes, extra message text, malformed/unrelated errors, exit-zero errors, crashes,
timeouts, NPE/stderr, invalid policies, duplicate names and unexpected ARRAY
metadata. Three additional isolated runner/fixture/CLI mutations were refused
by the retained hash guards. Full root-null messages pass; truncated or modified
recovery hints fail. No material finding remains after the oracle corrections.

The complete 33-file installed CLI, immutable round 137 candidate and both
replay manifests are identical. Compiler production sources and tracked compiler
tests are unchanged: round 137's successful 111-task check in 17m47s is historical
evidence for that exact compiler, not a new round 138 full check. This round
runs the expanded audit twice and checks its own failure handling; unchanged
application/callback/field audit results remain historical as well. Strict
MkDocs, git diff checks and direct Astra's final completion review cover the
exact five final audit/fixture/documentation files. Claude Code/local advisor
transport remain unavailable; direct Astra is the authorized fallback. No
hosted CI result or general array/value-flow soundness guarantee is claimed.

## Round 139: stable runtime wrapper alias provenance

Round 137 recognized only direct Typed/Inferred factory/accessor pairs. Storing
that immutable runtime record in a stable inferred local retained the same
array reference, yet hid UNKNOWN component evidence from a later Java FIELD
write. This round resolves such receiver aliases back to the exact factory.
The accessor must still resolve to the corresponding axl.lang.Nulls.Typed or
Inferred declaration; the factory must resolve by its method-select symbol to
the matching typed/inferred declaration on axl.lang.Nulls, take one array
argument and produce an array through the recognized accessor expression.

Only parentheses and inferred local identifier initializers are followed, with
no reassignment and a shared visited-element set across array and wrapper
traces. This supplies negative evidence for the array writer, not a positive
constructor binding, read permission or callback contract. Stable var locals
without a subsequent assignment are eligible, as are chains of wrappers and
resulting arrays. Reassigned locals, constructors, asserted wrapper receivers,
conditionals and arbitrary calls remain opaque. Exact factory/accessor owner
checks keep sanitizing lookalikes outside the trace. Owned Java source/class
directories, configured trust, Kotlin and relaxed mode preserve their policies.

The tracked matrix adds 47 scenarios (188 source/JAR × default/supplemental
builds): typed/inferred, qualified/unqualified, UNKNOWN null-filled and safe
contents, explicit NN and Nullable, marked defaults, chains, parentheses,
nested identities, stable var, target-directed covariance, sanitizer and opaque
receiver controls, and trust/class-directory/relaxed boundaries. Every admitted
cell executes both flag values. Null-filled UNKNOWN source controls deliberately
return safe after storing, without claiming safe element dereference. The
previous direct-identity matrix changes only its intentionally deferred wrapper
alias expectation to strict-JAR AXL104. That matrix, the prior field UNKNOWN
matrix and the new matrix passed together: 464 builds, three JUnit tests,
zero failures/errors, full focused invocation 3m13s.

Independent direct Astra replay pairs 208 valid cells. Baseline 20 refusals,
96 safe executions and 92 NPE observations become 44 refusals, 90 safe
executions and 74 unchanged NPE observations. Exactly twenty-four intended
strict-JAR writes change: eighteen demonstrated NPE admissions close and six
runtime-safe UNKNOWN writes refuse because their component contract is missing.
There is no unrelated admission, refusal or runtime change. All 208 generated
Java sets match; source and fixture class hashes also match for their respective
comparisons. Only the compiler-javac JAR differs across the complete 33-file
baseline/candidate distributions.

The primary 160-cell matrix covers unsafe actual dereferences separately from
safe-content contract refusals, deep arrays, stable and reassigned aliases,
asserted/requireNonNull wrapper boundaries, constructors, Present, arbitrary
wrapper passthroughs and sanitizers, trust/class-directory/relaxed modes, and a
legal explicitly typed Typed<ByteArray> local. Axolotl has no written String[]
source type; unsupported array type syntax is not counted as boundary evidence.
Forty constructor-authority cells retain twelve established AXL102 refusals
and twenty-eight safe executions, including raw/nullable witness controls and
an actually generic T[] field signature. Eight fresh real Kotlin JAR cells,
compiled under a NullMarked package with actual kotlin.Metadata, retain four
safe executions and four NPE observations. The remaining seventy-four NPE
observations belong to documented unchanged boundaries, not successful safe
controls or fixed cases.

The exact final production/test sources passed the complete 111-task check in
25m53s (42 executed, 69 up-to-date). All thirteen backend suites have zero
failures/errors, including 86 AxlBuildTest, 763 Conformance, two ClassfileTypes
and eleven JavacClasses tests. Bootstrap/fixpoint, self-host, IDE/LSP, Gradle
functional integration, Maven and all configured corpus ports passed. Serial
installDist passed and all 33 installed CLI files match the immutable
round139-cli-v1-candidate by SHA-256.

All retained audits passed on that immutable candidate: eight applications,
424 typed-callback inputs, field contracts (104: fifty safe, fifty strict,
four conservative), direct callbacks (28: six safe, sixteen strict, six
conservative), wildcard callbacks (36: nineteen safe, three recognized result
refusals, eight prior input refusals, six external unchecked-contract NPE
observations) and the expanded array-store audit (232: 130 safe, 102 strict).
The array-store runner requires exact safe output for both flags in every
accepted cell and treats runtime exceptions as failures.

Strict MkDocs and git diff checks, followed by direct Astra's final completion
review, cover the exact final production, test and two documentation files,
464 focused builds, 208 independent paired cells, terminal full check, retained
audits and installed 33-file identity. Claude Code/local advisor transport
remain unavailable; direct Astra is the authorized fallback. No material
finding remains within this stable inferred-wrapper writer provenance scope.
No hosted CI result or general array/value-flow soundness claim is made.

## Round 140: retained stable-wrapper array-store audit

The standalone array-store runner now retains round 139's stable wrapper
provenance without changing compiler code, compiler tests, Java fixtures or
its diagnostic/runtime/metadata oracles. The previous 58 scenario tuples and
their order remain exact. Sixteen added scenarios cross typed/inferred,
qualified/unqualified factories and UNKNOWN null-filled, UNKNOWN safe-content,
explicit NonNull and explicit Nullable elements. Ten focused controls add
wrapper chains, wrapper-to-array aliases, stable var, parentheses, nested
wrappers, a foreign factory returning the actual runtime Typed record,
reassignment to a safe wrapper, an asserted receiver and a Present wrapper.
This yields 84 scenarios and 336 source/JAR × default/supplemental builds.

UNKNOWN writes must reject with the exact writer-local AXL104 only for an
external JAR; owned source remains accepted. Explicit Nullable writes require
exact AXL102. Accepted null-filled UNKNOWN source controls store and return
safe without unsafe element reads; NN/sanitizer/safe-boundary controls really
dereference stored elements. Safe-content UNKNOWN assertions and Present
controls preserve opaque boundaries and make no new element-contract claim.
Each admitted cell executes both flag values with exact safe output and empty
stderr. Runtime NPEs and accepted strict negatives fail the audit. Existing
exact metadata and complete runner/fixture/CLI hash guards remain unchanged.

Final root and independent direct Astra replays both passed all 336 builds:
146 exact refusals (88 AXL102, 58 AXL104) and 190 safe executions, with 380 flag
invocations per replay. Previous 232 cells retain 102 strict refusals and 130
safe executions; the added 104 cells contribute forty-four refusals and sixty
safe executions. All 336 paired cell outcomes, source trees, generated Java
sets and class trees match, as do fixture metadata/classes and all 33 CLI files.
Astra's fourteen isolated new-wrapper runner controls behaved as expected:
three valid controls passed, eleven injected defects failed, including inverted
source/JAR policies, wrong code/field/message, safe-control over-refusal,
runtime NPE, and zero-exit compiler errors/crashes. There is no material finding.

The installed CLI matches the immutable round 139 candidate, and compiler
production/test hashes match that round exactly. Round 139's 111-task check in
25m53s is historical verification for this unchanged compiler, not a new full
check in round 140. Other unchanged application/callback/field audits also retain
their historical results. This round freshly runs the expanded audit twice,
checks its new policy failure handling, builds strict MkDocs and checks the diff.
Direct Astra's completion review covers the exact final three runner/documentation
files and complete installed identity. Claude Code/local advisor transport remain
unavailable; direct Astra is the authorized fallback. No hosted CI result or
general array/value-flow soundness guarantee is claimed.

## Round 141: root assertions preserve wrapper array provenance

A root assertion checks the wrapper object, not the array elements in that
record. The writer-local negative UNKNOWN trace now follows exactly resolved
java.util.Objects.requireNonNull and axl.lang.Nulls.sure (the runtime operation
used by !!) through the first argument of a wrapper receiver or initializer.
Both preserve the argument reference. The existing exact Typed/Inferred
accessor and matching typed/inferred factory checks, array operand/result gates,
stable inferred aliases, reassignment exclusion and shared cycle guard remain.
Only parentheses and these known root operations are transparent; global
unwrap, shapes, reads, callback contracts and constructor-positive authority
are unchanged. Arbitrary or same-name calls remain opaque, as do reassigned
wrappers, Present, constructors and conditional wrapper origins.

The tracked matrix adds 63 scenarios (252 source/JAR × default/supplemental
builds): typed/inferred, !!/sure/Objects root assertions, receiver and initializer
positions, UNKNOWN null-filled/safe contents, explicit NN/Nullable, the two-argument
Objects message overload, stacked assertions and resulting array aliases,
qualified factories, covariance, marked defaults, trust/class-directory/relaxed
boundaries, and actual foreign same-name requireNonNull/sure sanitizers returning
fresh safe runtime records. Every accepted cell executes both flag values.
Two earlier asserted-receiver safe-content controls intentionally change to
strict-JAR UNKNOWN refusal. The retained standalone runner changes only the
corresponding asserted-receiver case policy: it remains 84 scenarios/336 builds,
now expecting 148 strict refusals and 188 safe executions. Safe runtime contents
are distinguished from a declared component nullness contract.

The new matrix, stable-wrapper matrix and direct-identity matrix passed together:
620 builds, three JUnit tests, zero failures/errors, full focused invocation
2m1s. The known Nullable and explicit NN paths remain distinct from UNKNOWN;
foreign requireNonNull/sure sanitizers really dereference their fresh safe array
contents after writing, rather than succeeding only by avoiding the value.

The exact final production/test sources passed the full 111-task check in
23m49s (42 executed, 69 up-to-date). All thirteen backend suites have zero
failures/errors, including 87 AxlBuildTest, 763 Conformance, two ClassfileTypes
and eleven JavacClasses tests. Bootstrap/fixpoint, self-host, IDE/LSP, Gradle
functional integration, Maven and all configured corpus ports passed. All
69 module test XML suites have zero failures/errors. Serial installDist passed;
all 33 installed CLI files match immutable round141-cli-v1-candidate by SHA-256.

Independent direct Astra's primary 204-cell pair passes: baseline eight
refusals, eighty-four safe executions and 112 caught NPE observations become
fifty-eight refusals, eighty safe executions and sixty-six caught NPEs. Exactly
fifty intended strict-JAR writes change: forty-six demonstrated NPE admissions
close and four runtime-safe UNKNOWN writes refuse for missing component
contracts. There is no unrelated outcome or diagnostic change. All 204
generated Java sets and separately compiled fixture classes match; only the
compiler-javac JAR differs across the complete 33-file distributions.

An advisor-only orchestration script initially shadowed Python's stdlib queue
module before any candidate cells executed. Renaming that script corrected the
setup; the aborted setup artifacts are retained and excluded from nullness and
runtime outcome counts. Production code and frozen fixture/case inputs were
unchanged by that correction.

All retained audits passed on that immutable candidate: eight applications,
424 typed-callback inputs, field contracts (104: fifty safe, fifty strict,
four conservative), direct callbacks (28: six safe, sixteen strict, six
conservative), wildcard callbacks (36: nineteen safe, three recognized result
refusals, eight prior input refusals, six external unchecked-contract NPE
observations) and array stores (336: 188 safe, 148 strict; 88 exact AXL102 and
sixty exact AXL104). Each accepted array-store cell executes both flag values
with exact safe output and empty stderr; runtime NPEs fail that runner.

The complete independent aggregate pairs 276 cells: baseline twenty-eight
refusals, 132 safe executions and 116 caught NPE observations become seventy-eight
refusals, 128 safe executions and seventy unchanged caught NPEs. The fifty
intended changes are confined to the primary strict-JAR matrix described above.
Forty-eight constructor-authority cells retain twenty refusals and twenty-eight
safe executions. Sixteen same-package axl.lang.Impostor sure/requireNonNull
sanitizer cells remain safe, proving that a matching package and method name
alone do not imply root identity. Eight fresh real Kotlin JAR cells retain four
safe executions and four NPE observations under the explicit existing Kotlin
metadata exclusion. All 276 generated Java sets and separately compiled fixture
classes match; all eleven frozen advisor fixture/runner artifacts remain unchanged.

The advisor's first aggregate comparator incorrectly expected new Kotlin
refusals. Its expectation was corrected to the already documented Java-only
scope and the existing explicit kotlin.Metadata exclusion in
PlatformValues.untrustedArrayComponents. The initial failed comparison and the
correction are retained; no fixture, execution result, production or test code
changed. The corrected comparison has no faults. The seventy remaining NPE
observations are documented unchanged boundaries, not new safe-control successes.

Strict MkDocs, git diff checks and direct Astra's final completion review cover
the exact six final production/test/audit/documentation files, 620 focused builds,
276 independent paired cells, terminal full check, retained audits and complete
33-file installed identity. Claude Code/local advisor transport remain unavailable;
direct Astra is the authorized fallback. No material finding remains within
this root-asserted wrapper writer provenance scope. No hosted CI result or
general array/value-flow soundness guarantee is claimed.

## Round 142: retained root-asserted wrapper audit

The standalone array-store runner now retains round 141's root-assertion
provenance, preserving all previous 84 scenario tuples and their order. It adds
48 scenarios crossing Typed/Inferred, !!/Nulls.sure/Objects.requireNonNull,
receiver/initializer positions, UNKNOWN null-filled, UNKNOWN safe-content,
explicit NonNull and explicit Nullable sources. Ten focused controls cover
stacked assertion/alias chains, resulting array aliases, the two-argument
Objects message overload, reassignment, Present, and foreign/same-package
root sanitizers. This yields 142 scenarios and 568 source/JAR ×
default/supplemental builds.

The new Java sanitizers in foreign.Probe.RootLookalike and axl.lang.Impostor
return fresh safe actual runtime Typed/Inferred records. Exact javap descriptors
and generic signatures must identify those records containing String[]. Three
exact METHOD_RETURN NonNull paths are required: record root, TYPE_ARGUMENT(0)
array root and TYPE_ARGUMENT(0),ARRAY element. Missing NonNull or added Nullable
qualifiers fail fixture setup. This prevents a foreign accessor or weaker
component contract from impersonating the intended same-name root-call control.
Existing per-field/default/generic metadata checks and old field/box definitions
remain intact. The new method fixtures necessarily change their containing
class bytes; prior scenario tuple preservation does not imply unchanged fixture
class files across historical rounds.

Only exact AXL104 writer refusals satisfy external-JAR UNKNOWN cases; owned
source retains its existing acceptance. Explicit Nullable writes require exact
AXL102. Accepted null-filled UNKNOWN source controls store and return safe,
without unsafe element reads. NN, sanitized and safe-content opaque controls
read actual stored contents. Every admitted cell executes both flags with
exact safe output and empty stderr; runtime NPEs and accepted strict negatives
fail. Root assertions supply no positive component or constructor proof.
The exact diagnostic matcher, process handling and complete runner/fixture/CLI
hash guards retain their prior behavior.

The compiler production/test hashes match round 141 exactly, and all 33
installed CLI files match its immutable candidate. That round's 111-task check
in 23m49s is historical verification for this same compiler, not a new full
check in round 142. Other unchanged application/callback/field audits retain
their historical results as well. This round executes the expanded array audit
and its own fixture/oracle failure controls without Gradle or network services.

Final root and independent direct Astra replays both passed all 568 builds:
252 exact refusals (136 AXL102, 116 AXL104) and 316 safe executions, with 632
flag invocations per replay. The preserved 336 cells retain 148 refusals and
188 safe executions; the added 232 cells contribute 104 refusals and 128 safe
executions. All 568 paired outcomes, source trees, generated Java sets and class
trees match, alongside fixture metadata/classes and all 33 CLI files.

Astra's twenty-five isolated runner controls produced their expected outcomes:
six valid controls passed, nineteen injected defects failed. Wrong runtime
record descriptors, missing/wrong generic signatures, missing ARRAY NonNull and
added Nullable are refused during fixture setup before any Axl build cell.
Policy inversions, safe-content UNKNOWN admission, wrong diagnostic
code/subject/message, runtime NPE, zero-exit errors and crashes also fail closed.
The exact diagnostic/runtime oracles and complete hash guards remain intact.

Strict MkDocs, git diff checks and direct Astra's final completion review cover
the exact five final runner/fixture/documentation files and fresh replay/guard
results. Claude Code/local advisor transport remain unavailable; direct Astra
is the authorized fallback. No material finding remains. No hosted CI result
or general array/value-flow soundness guarantee is claimed.

## Round 143: protect the list produced by mapResult

A Java client could change a list of parsed order IDs after a successful
`mapResult`. On `9477b248`, adding, setting and removing through a sublist
changed `[11, 12]` to `[12, 99]`. Ordinary list-producing pipes already return
unmodifiable lists. The new `map_result_read_only` conformance case failed
on that compiler at the first attempted addition.

A final `mapResult` used as a value now exposes a typed
`Collections.unmodifiableList` view of its private buffer. This keeps nullable
elements and avoids copying the list. The element objects themselves can still
be mutable. Intermediate stages of the same pipe and a discarded statement
use the buffer directly. An inner pipe written as a separate parenthesized
source can have its own view. The runtime API is unchanged.

The Java client now sees `UnsupportedOperationException` for all five probes,
including adding to an empty result and removing a nullable element. The test
also checks a mutable copy, an ordered list with a null element after two
`mapResult` stages and the first error on bad input. All nine existing executable
cases containing `mapResult` kept their output. Seven expected Java files
changed only at the eight sites where a list escapes.

A separate negative control checked an unsafe read and a nullable mapper
feeding a non-null list. The original and rebuilt compilers emitted the same
AXL102 diagnostics. With NullAway enabled both were rejected. With
`--no-null-checks` only the unsafe read was caught. An isolated store then
read through the non-null return type still produced an NPE in that mode on
both compilers. The existing unused-buffer warning for a discarded result
also remains.

On Temurin 21.0.13.1, the three module checks for the compiler, runtime and
SMAP passed (184 tests). Both `verifyBootstrap` and `compileCompilerSources`
passed after `updateBootstrap`. All 764 conformance cases and eight
documentation example groups passed with no skips. These are targeted local
results. The full multi-project check is separate.

Claude Code was unavailable. Direct Astra reviewed the implementation, the
generated Java and before/after test evidence and found no blocking issue.
The reviewer confirmed the view counts for chained and discarded stages
and noted the extra view for a separately parenthesized pipe.

## Round 144: stop reading a stream on the first mapResult error

A Java feed produced the rows `"1"`, `"oops"` and a read failure. On
`3f99c912`, both direct parsing and parsing after `map` and `filter`
raised the read failure. A `toList()` before the mapper drained the
stream. Both functions now return `Err[error=invalid: oops]`.

The generator emits the stream operations separately from the terminal
collection. A generated enhanced `for` consumes a stream through
`Nulls.once`, a one-use `Iterable<T>` that retains the element's nullness.
A known collection with no earlier stages still goes straight into the
loop. The stream stays the caller's responsibility. The loop makes no
further iterator request after an error. Earlier operations can still
buffer input. On JDK 21 this includes an entire inner group of a `flatMap`.
A successful `mapResult` still builds its list before later stages start.

The new Java client covers a failure on a later read, an earlier read
failure, filtering, a list prefix, a following `sum`, empty input and
closing with `use`. A runtime test checks lazy traversal including null,
single use and closing. With a 24 MiB heap, direct and transformed
`Stream.generate` inputs stopped at exactly 1, 2, 37 and 25,000 calls
when the indicated row was invalid. Five existing programs kept their
output, including the earlier unused-buffer warning on a discarded pipe.
The runtime compatibility audit ran the same compiled client against the
release-preparation sources at `e8a8454a` and the new jar. All 84 checks
passed and all observed public descriptors of 14 previous classes remained.
New generated stream loops require the matching runtime.

Claude Code was unavailable. Direct Astra rejected a draft using a
`var` local assigned from `Iterator.next()`. It accepted `Ok(it)` from
`Stream<Int?>` into `List<Int>`, and rejected the safe `List<Int?>` form.
The revised enhanced loop restores the baseline diagnostics byte for byte
in both modes on the new negative fixture. With NullAway disabled the
existing gap on the unsafe list store remains. Astra independently verified
the default rejection and ran the nullable control with a null element,
then approved the revision.

On Temurin 21.0.13.1 the compiler, runtime and SMAP checks passed
(185 tests), as did all 766 conformance cases and eight documentation
example groups. An earlier run read the runtime jar while a concurrent
build was replacing it. Both affected cases passed on the separate rerun.
Gradle regenerated the bootstrap and passed `verifyBootstrap` and
`compileCompilerSources`. These are targeted checks. The multi-project
build runs separately on the previous commit.

## Round 145: check the value of a mapResult before storing it

A Java library in a separate jar returned `Ok(null)` and `Ok(["ok", null])`
from methods with no nullness annotations. On `025f57a5`, applying `!!` to
each `Result` let a mapper store the payload in a `List<String>` or a
`List<List<String>>`. Both builds, with and without NullAway, printed
the nulls and threw an NPE on each unchecked `length()` in Axolotl.
The assertion checks only the object holding the result.

The type argument in `Attempts.<T>unwrap($t1)` describes the list the
compiler is filling. The supplemental checker now compares the successful
type of the mapper with that destination, following the source's declared
bound and viewing it as a `Result`. This includes both directions of a
nested change such as `List<String>` to `List<String?>`, since another
reference could still write to the inner list. Other `try` unwraps have
no generated type argument or use an expression in place of that temporary.

The new `map_result_java_null` library fixture compiled on the old CLI.
Both modes now report AXL104 on its two unannotated producers and accept
the matching JSpecify declarations. The separate crashing example also
gets two AXL104 errors. The library fixture still builds with explicit
package trust or relaxed mode in both configurations. The project treats
classes in a classpath directory as owned code, so these checks used a jar.

The focused build test failed on the baseline with NullAway disabled.
It now checks six invalid and three valid stores with each setting of
NullAway. Direct `Ok`, stream elements, a filter, nested references and
bounded result types are included. The default checker also reports a
separate error on propagation of a nullable bounded type in one case.
A conditional that selects between differently qualified nested lists in
a typed `Ok` can still hide a mismatch with NullAway disabled. The default
checker still rejects some safe conversions, including mapping a non-null
string into a list that allows nulls.

Claude Code was unavailable. Direct Astra found that an early draft lost
qualifiers when the mapper returned a type parameter bounded by `Result`.
It rejected a safe nested list and missed an unsafe store with NullAway
off. The revised check resolves the bound before inspecting its type
arguments. Astra independently checked the reproduction and chained bounds
and approved the revision.

On Temurin 21.0.13.1 the compiler check passed (130 tests). The javac
run passed 786 tests with no skips, including all 767 conformance cases,
eight documentation example groups, message and plugin tests and the
new focused build test. `verifyBootstrap` and `compileCompilerSources`
also passed. The earlier 144 checks used this same JDK.

A separate clean archive of `3f99c912` passed the full multi-project
`check` on retry. The first run could not resolve the Gradle 8.5 and
IntelliJ test dependencies, and the Maven proxy settings displaced the
archetype's own test repository. The retry used cached, verified artifacts
and global Maven proxy settings that preserved the test profile. Gradle
XML reports counted 5,842 tests, with 76 skipped in the library ports and
no failures. Maven also passed 21 plugin tests, 14 integration projects
and the generated quickstart project. These full-build counts apply to
round 143 only.

## Round 146: widen successful mapResult values safely

On `b2b400a9` a mapper returning `Result<Int, String>` failed with AXL100
when the list was declared as `List<Number>`. Three smaller examples got
AXL102 with NullAway enabled. A named non-null result and a direct `Ok(it)`
could not fill a `List<String?>`, and `Ok(it!!)` over nullable strings
could not fill a `List<String>`.

Changing the signature of `Attempts.unwrap` in a scratch runtime let the
examples compile. It also lost the error on `name.length()` after
`val name = try maybe()`, where `maybe` returns `Result<String?, String>`.
The new helper `Attempts.mappedValue` accepts a subtype of the list element
type only in the generated loop. The old helper keeps its exact type.
Both modes gave the original diagnostics on the separate ordinary `try`
examples. The new executable case prints the widened lists and propagates
the first bad ID. A type error involving `Map<String, Int>` now prints
the entire type, including the part after the comma.

The supplemental checker views a successful value as the list's element
type before comparing nested nullness. This matters for a subclass with a
fixed element type and a map subclass that reverses the order of its type
parameters. An unmarked subclass can also introduce a concrete type with
no nullness contract. The check distinguishes that case from an explicitly
non-null argument and from a type variable supplied by the caller.

Claude Code was unavailable. Direct Astra reproduced a crash in the first
draft. A Java `Outer<@Nullable String>.Inner` extended `ArrayList<T>`, where
`T` belonged to `Outer`. The checker lost the enclosing argument and let
an Axolotl caller read a null string as non-null. Type argument shapes now
keep the enclosing arguments after the inner class's own arguments. Astra
retested the example and a nullable wildcard in both modes and approved
the revision.

The separate Java library test covers fourteen stores. With and without
NullAway the CLI reported five AXL102 errors and one AXL104, accepting
the eight safe stores. The unmarked case also passed separately with
package trust or relaxed mode in both configurations. The runtime
compatibility probe executed 84 assertions in an unchanged client and
checked the public descriptors of 14 legacy classes.

The general diamond check still flags `ArrayList()` for an explicit
`List<Object>`, including the buffer in this loop. Removing that diagnostic
will also require checking an unbounded `Result<?, String>` whose upper
bound loses its nullness on javac 21 without NullAway. The conditional
nested-list limitation recorded in round 145 remains.

A separate direct assignment and return of the inner class as a list
gave the same two AXL102 errors with NullAway before and after this change.
The supplemental checker alone missed both on the baseline and now catches
them, while both safe controls still pass.

A clean copy of the revised sources passed 976 tests on Temurin 21.0.13.1,
with no skips. These include 130 compiler, 36 runtime, 20 SMAP and 790 javac
tests. The latter include 769 conformance cases, eight documentation example
groups, diagnostic tests, the focused mapper build test and two binary
annotation tests. Gradle regenerated the bootstrap, and separate builds
passed `verifyBootstrap` and `compileCompilerSources`. The installed CLI
libraries matched byte for byte between the checkout and the clean build.

## Round 147: use an explicit Object target for a generic constructor

On `a711fb91`, assembling a request with a name and a numeric ID gave
eight AXL100 errors in both modes. The compiler suggested adding a type
to declarations that already had one, including
`val values: List<Object> = ArrayList()`. The same check rejected the
generated buffer for a `mapResult` into `List<Object>`.

A diamond inferred entirely as `Object` now follows the matching type
parameters from a declared variable, assignment or return type. A
`List<Object>` determines only A for `Extra<A, B> : ArrayList<A>`. The
diagnostic names B. Neither a scalar `Object` nor a star determines E for
`ArrayList<E>`. Untyped locals and inferred fields keep their previous
diagnostic. A field always needs a type in Java, so for the same class
the generator repeats a deliberate choice of `Object` on the constructor.
The check still applies to other contexts such as an unconstrained
constructor passed as a call argument.

The new executable case builds a mixed argument list, fills fields,
reassigns a list and maps a result. Both modes produced the same Java and
output, including `[Ada, 7]` and `Ok[value=[A, B]]`. The negative case keeps
five AXL100 errors. Separate runs copied `[null, ok]` into a nullable
destination through a local, a reassignment and a field.

Removing AXL100 also exposed unsafe copies. In a Java library,
`Result<?, String>` and `Result<? super String, String>` can carry null.
The original wildcard is still on the generated temporary when javac 21
drops the annotation on its capture. Reading a Java list through `subList`
can hide the wildcard of the source declaration too. With javac exports
the checker reads the captured wildcard. Without exports it takes a
capture with an Object upper bound conservatively. An early change to
all captures replaced two specific `try` diagnostics with generic ones.
Keeping this recovery on constructor inputs preserved both messages.

Claude Code was unavailable. The direct Astra reviewer reproduced null
dereferences through a shared `List<T>`, a generic argument viewed through
a supertype, a bounded input and a stored `Supplier<T>`. Checks now
follow the fixed constructor arguments and the bounds of their inputs.
They also cover a direct lambda and a method reference. The last review
case selected one of two lists. An alias that could write null through
either branch must respect both lists. A fresh copy into `List<Object?>`
remains valid. The checker follows both branches through stable inferred
locals, including a lifted `when`, and NullAway's conditional mismatch is
reported as AXL102 with both Axolotl types. On the last pass Astra
independently confirmed the six expected AXL102 locations in both modes
and the safe copy, with no outstanding blockers.

The earlier conditional limitation for nested payloads in `mapResult`
from round 145 is separate. This change does not infer arbitrary constructor
arguments from surrounding expressions or track all aliases after mutation.

Clean full Gradle checks also finished for `b2b400a9` and `a711fb91`.
The first passed 5,771 tests and the second 5,774, with 76 skipped in
ported libraries on each run. Both passed 21 Maven unit tests and 14
integration tests, and the generated archetype build exited successfully.

The installed CLI ran 16 small programs in each mode. In each run the
44 expected errors had the right codes and source lines. The generated
request class, its output and the five missing-argument diagnostics matched
the fixtures exactly. The CLI also ran the deprecated diamond with its
warning and a nested superclass with a qualified constructor.

On Temurin 21.0.13.1 the final targeted Gradle checks passed 985 tests
without skips. They covered 130 compiler, 36 runtime, 20 SMAP and 799
javac tests, including 771 conformance cases, eight documentation groups,
the constructor and mapper regressions, diagnostic tests and binary
annotation checks. Gradle regenerated the bootstrap, and separate tasks
passed `verifyBootstrap` and `compileCompilerSources`. The documentation
built with `mkdocs build --strict`.

## Round 148: build and run a project with separate Java and Axolotl sources

In a billing program, `Invoice.axl` called `Receipt.render` and the Java
class called back into `Invoice.total`. On `9b397487` the command
`axl check src/main/axl src/main/java` passed. With the same directories
`build` exited 2 on the second argument. Running the program failed with
AXL100 on `Receipt`. Building all of `src/main` gave a misleading package
warning (AXL014) and a different path to the source.

`build` now takes the directories together. For `run` the program's package
still determines its source root. Repeat `--source-dir` before the program
for other roots. Every argument after it goes to `main`. Local and daemon
compilation use the existing list in the job. Of overlapping roots the
most specific one supplies the relative path. An explicitly included
nested tree no longer appears on the list of skipped files.

The single-root `.axl-build` header stays as it was. Multiple roots are
stored in sorted order without repeats. A build removes obsolete outputs
only for the same set of roots, when the source is gone from all of them
and the map still identifies it. Moving a source between roots keeps its
outputs. After a failed build the manifest also accounts for maps left
over from earlier translations of the current sources.

Using another input directory as the destination for generated Java
exposed an overwrite of a handwritten `Bill.java`. The compiler now checks
before writing even the draft. Claude Code was unavailable. The direct
Astra reviewer found three more ways to lose edits in the first fix.
Cleanup removed an edited file in a nested output directory, a different
set of roots lost the record of edits, and writing through a symbolic
link changed a file outside the project. Each has a regression test.
The revised compiler refuses symbolic links at the Java and map paths.
The new optional `javaSha256` in a version 1 map identifies the exact
bytes of the generated Java across changes of roots. Cleanup leaves
edited Java in place. Astra reproduced all three fixes independently
and found no remaining blocker.

An installed CLI ran the billing example and a plain Java launcher gave
identical output, including `total 375 cents` and `[--currency, EUR]`.
`javap` showed `Invoice.axl` and the map named `billing/Invoice.axl`.
Other runs checked reordered and repeated roots, a missing directory,
two declarations of one class, a source path with spaces, an error in
an extra root and option-like program arguments.

The previous CLI retraced a new map to `Crash.axl:4`. A new build over
the older CLI's output passed with separate directories. As Astra also
confirmed, inside a source directory an old map without a checksum can
give AXL015 even for unchanged Java. Moving the verified old generated
files out of the source tree once is documented in the upgrade guide.
Keep generated outputs separate, especially when upgrading. Legacy
files outside the input trees retain the old overwrite behavior.

The clean full Gradle check of the preceding commit `9b397487` passed
5,782 tests with 76 skipped in ported libraries. The Maven plugin
passed 21 unit and 14 integration tests. The generated archetype build
also succeeded.

On Temurin 21.0.13.1 the revised implementation passed 18 focused CLI
tests locally and with the daemon combined, also in a clean copy. The
expanded run passed 1,136 tests without skips. These were 150 CLI,
131 compiler, 36 runtime, 20 SMAP and 799 javac tests, including 771
conformance cases and eight documentation groups. Both bootstrap checks
passed, and the documentation built with `mkdocs build --strict`.

## Round 149: keep program frames when reporting exceptions

A Java event dispatcher called an Axolotl listener by reflection. With
`78d7e20e` the listener's exception stopped at `Main.axl:8`. The frame
in the dispatcher that had invoked it was gone. An exception suppressed
during cleanup had the opposite problem. Its trace included the launcher
and picocli. With two exceptions referring to each other as their cause,
the program reached the throw, but `axl run` printed no error and had to
be stopped after 12 seconds. Plain Java reported the cycle immediately.

The retracer already visits causes and suppressed exceptions once per
object. The launcher had a second loop over causes that could run forever.
It now supplies a stack filter to that same traversal. The filter looks
for the call from `RunCommand.runMain` and removes the launcher and its
adjacent reflection frames. A trace from a worker thread can have no
such call. It keeps all of its frames. Other retracer clients still use
the one-argument method, which maps lines without filtering frames.

The two CLI regressions failed locally and with the daemon on the old
implementation. The exception in the cycle test limits calls to its
`getCause` so a regression fails the test without hanging the build.
The initial narrow selection also fell short of the daemon suite's
job count assertion. Running all the launch tests exercises that check.
A separate SMAP test covers a shared cause, a cycle and a suppressed
exception, and checks that filtering runs before source lookup.

The installed CLI exited 1 on the cycle, the suppressed exception and
the reflective listener. One more program dispatched the listener on
a separate thread with `FutureTask`. After stripping the Java launcher's
thread heading, a compiler warning and the VM option notices, each of
the four traces matched the plain Java trace exactly.

Claude Code was unavailable. The direct Astra reviewer checked the
three original traces and also ran a stackless exception, a suppressed
cycle and reflection on a worker thread. There were no blocking findings.
The worker case is now in the CLI tests as well.

Astra also reviewed the worker regression against the traces and
confirmed that it checks the two missing frames. On Temurin 21.0.13.1
the final Gradle run passed 344 tests without skips across the CLI
(156, including local and daemon runs), SMAP (21), compiler (131)
and runtime (36). The SMAP Javadoc build, `compileCompilerSources`,
`verifyBootstrap` and `mkdocs build --strict` passed.

## Round 150: reject nulls inside nested collections on record construction

A Java service read an Axolotl `Manifest` with Jackson 2.17.0 and called
its `dispatch` method. The stop names were a `List<List<String>>` and the
zones a `Map<String, List<String>>`. On `653f9214`, Jackson rejected
`[null]` for stops. It accepted `[[null]]` and a null name inside one
zone. The service then failed calling `toUpperCase` on a string whose
type excluded null. Its test driver printed 500 instead of the 400 it
printed for a mapping error. Direct construction from Java, without
Jackson, also admitted the bad values.

Public data class constructors now follow the declared collection and
map types inside one another. The generator keeps the original calls
for shallow checks, including a `List<List<String?>>`. For nested checks
it describes the non-null positions to the runtime. A nullable collection
may be absent and still require non-null contents when present. Stars
and unbounded parameters allow null. A `T : Object` element is checked.
Validation ends where the declared collection types end. It does not
inspect arbitrary objects, copy the contents or guard subsequent mutations.

The runtime assembles the path only on failure. A nested null in a map
key uses the key's position in iteration order. A null key keeps the
previous message. The first implementation forced a lazy map value when
only the key needed a check. A Java map with a throwing `getValue`
reproduced this. The revised traversal skips the unused side, and the
runtime tests cover that map and a key whose `toString` must not run
during successful validation.

Both bad JSON requests now fail in the constructor at `stops[0][0]` and
`zones[south][0]`. The six requests gave two successes, four mapping
errors and no late failures. The direct Java client had nine bad nested
inputs, five valid inputs including nullable cells and absent rows, and
three existing outer errors. All nine were previously accepted. Each
now fails with the expected field path and the constructor's Axolotl
line. The other eight outcomes stayed the same. The installed CLI
produced identical output with NullAway enabled and disabled. With
`--no-param-checks` the Java and output matched the old build byte for
byte. The new executable conformance case and two existing cases matched
their output, with a single line changed in the existing Java fixtures.

Claude Code was unavailable. The direct Astra reviewer approved the
implementation and controls. The review also identified a separate
order dependency in the generator's handling of a bound that names
another type parameter. The old and new builds with `--check-java`
gave the same six NullAway errors for explicit nullable arguments to
`T : U`, in either order. Without that check the generated parameter
checks can differ between `<T : U, U>` and `<U, T : U>`. This also
applies to ordinary functions. That bound needs a separate decision
across the compiler and the Java signatures.

The extra cost depends on the contents. In a small allocation probe on
Temurin 21, a manifest reused a list of one row and a map of one zone.
After warmup the thread allocation counter measured 32 bytes per record
before the nested traversal and 200 with it. A Java experiment moving
the check descriptions to static fields used 104. This measures one
input and JVM, with a volatile result to keep the records alive. It
suggests a way to avoid allocating descriptions for each new record.

The clean full Gradle check of `78d7e20e` from round 148 passed 5,797
tests with 76 skipped in ported libraries. The Maven plugin passed 21
unit and 14 integration tests. The generated archetype built successfully.

Gradle regenerated the bootstrap in two passes. The second added the
nested check to the enum arguments in `Decl`. Both `verifyBootstrap`
and `compileCompilerSources` passed. On Temurin 21.0.13.1 the final
targeted run passed 1,148 tests with no skips, comprising 132 compiler,
38 runtime, 21 SMAP, 156 CLI and 801 javac tests. These included 772
conformance cases and eight documentation groups. The documentation
built with `mkdocs build --strict`.

## Round 151: share the checks of a record's nested collections

The manifest from round 150 allocated a fresh description of the same
two checks on every constructor call. The generated record now keeps
immutable descriptions in a private nested class. Its constructor still
visits the actual values on each call, including calls from withers.
Shallow checks keep their direct runtime calls. A record that needs
none of the nested checks gets no extra class.

An early version put static fields directly on the record. The JVM
initializes an interface with a default method before the implementing
class. When the interface initialized a constant with a call to the
record constructor, the fields were still null. A valid `Grid` failed
with `ExceptionInInitializerError`. The new conformance test reproduces
this cycle. Initializing the checks on first use in a nested class
fixed it. Giving all such classes the same name then tripped Error
Prone's `SameNameButDifferent` in a file with two records. The name
now includes the record name. The fixture builds with `-Werror`.

The installed CLI matched the Java and output of three conformance
cases. A Java client saw one record component on `Grid` and got the
expected result for 1,000 calls to `withCells` on four threads. Half
were valid copies and half had a null cell at `cells[0][1]`. The six
Jackson requests and the 17 Java examples from round 150 gave the same
output as before with the default settings, with `--no-null-checks`
and with `--no-param-checks`. The last option also kept the generated
Java byte for byte. In `javap -c` only the nested class built checks.
The constructor still called `Nulls.nested` for both fields.

The allocation counter on Temurin 21.0.13.1 went from 200 to 104 bytes
per record after warmup. A new JMH benchmark compares the previous
constructor with the record built by the current compiler, reusing the
same collections. With two forks, three warmup and four measurement
iterations of 500 ms each, one thread and a 192 MiB heap limit, the GC
profiler measured 200.000 and 104.001 bytes per operation. Timing
intervals overlapped. See [performance](perf.md#checking-nested-collections)
for the command and workload.

Claude Code was unavailable. The direct Astra reviewer checked the diff,
the regenerated bootstrap and the test evidence, including the two
failed designs and the allocation comparison. No blocking issues were
found. The final JMH run above repeated the measurement after the name
change.

The full Gradle check on a clean copy of `b9117204` from round 150
passed 5,808 tests with 76 skipped in ported libraries. The Maven plugin
passed 21 unit tests and 14 integration tests. The generated archetype
built successfully.

Gradle regenerated the bootstrap, including the holder for the nested
arguments of `EnumDecl`. Both `verifyBootstrap` and `compileCompilerSources`
passed. The targeted run on Temurin 21.0.13.1 passed 1,149 tests with
no skips, comprising 133 compiler, 38 runtime, 21 SMAP, 156 CLI and 801
javac tests. These included 772 conformance cases and eight documentation
groups. The documentation built with `mkdocs build --strict`.

## Round 152: preserve nullness when one type parameter bounds another

A catalog accepted a nullable string for a key declared with `<Id, Key : Id>`.
The call compiled with and without NullAway, then failed inside
`key.hashCode()`. Reversing the declaration order added a Java entry
check, although the same body was legal in both orders.

Only the parameter's own bound now determines whether it can be null.
A bound naming another type parameter gets a qualified JSpecify
`@NonNull` in Java unless written with `?`. The supplemental checker
reads this annotation from sources and class files for fixed parameters,
including nested lists. Error Prone and NullAway can both report the
same null literal. Translating both to the same AXL102 keeps one message.

The installed CLI rejected 11 unsafe calls once each in all four
combinations of source or JAR and NullAway enabled or disabled. The
13 valid results stayed the same, including a nullable bound, a nullable
parameter and a narrowed key. A direct Java client got five entry
failures for two functions and three nested collections, including both
declaration orders. All five calls succeeded with parameter checks off.
The Java and output of the expanded parameter check fixture matched.

Claude Code was unavailable. The direct Astra reviewer found no blocking
issue and checked nullable uses, forwarding and nested arguments. The
reviewer also confirmed a limitation for varargs. A nullable element
passed to a vararg of the bounded type gives AXL102 by default but
can still compile with `--no-null-checks`.

The full Gradle check of round 151 at `e55d2426` passed 5,809 tests with
76 skipped in library ports. The Maven plugin passed 21 unit and 14
integration tests and the generated archetype built successfully.

Gradle regenerated the bootstrap. Both `verifyBootstrap` and
`compileCompilerSources` passed. On Temurin 21 the targeted run passed
1,151 tests with no skips, comprising 134 compiler, 38 runtime, 21 SMAP,
156 CLI and 802 javac tests including 772 conformance cases and eight
documentation groups. The documentation built with `mkdocs build --strict`.

## Round 153: retry failed Maven translations

With `val name = Character.getName(65)`, the first Maven
`generate-sources` reported AXL104. Running the same goal again with
no edits translated zero files and succeeded. Inference had produced
a Java file alongside the error. The plugin took the existence of that
file as evidence of successful translation.

The plugin now discards Java and line maps from failed translations.
It remembers their packages for the next run and refreshes the older
state format once. A repeated build after a successful correction
still reuses the generated files.

Claude Code was unavailable. The direct Astra reviewer found that
deleting a failed source could leave a dependent file using the
draft's types. A new test reproduced this with a function in A and
an inferred value in B. Invalidating the entire cache also regenerated
an unrelated package, failing an existing test. Tracking affected
packages kept that test passing and caught the missing function.
Astra approved the revised implementation.

Maven 3.9.11 on Java 21 passed all 23 plugin unit tests. In a separate
project the packaged plugin read the old cache and rejected the same
source twice with AXL104. Neither failed run left Java or a line map.
Adding an explicit `String?` succeeded, the next invocation translated
zero files, and restoring the original error failed again. The
documentation built with `mkdocs build --strict`.

## Round 154: preserve field updates during compound assignments

A counter starting at 2 ran `count += try bump() + count`. The call
added 10 and returned 1. The expanded expression gave 15, but the
compound assignment gave 5. The generated Java restored the initial
field value before evaluating the rest of the right side. Even a
division by zero could undo a write made by the call.

When the right side needs statements, the generator now performs the
compound operation on the saved value and writes the field once on
success. This keeps Java's compound operator and its type rules.
The installed CLI gave 15 in both forms. A Java client compared five
operators on 36 input pairs each, checking both the field and whether
arithmetic threw. Before the change 122 of 180 cases differed. All
180 matched afterwards with null checking on and off. String appending
gave `start:middle` in place of `start:start`. The default build still
rejected a Long added to an Int with AXL100 at the same position.

With `--inline-elvis`, a receiver selected by a call could run after
the left side of `?:`. Saving the receiver first fixed the order.
Claude Code was unavailable. The direct Astra reviewer found that the
first fix tried to store a nested Java type in a variable. Qualified
paths such as `Holder.Nested` can also name a field, so those assignments
keep the ordinary `Nulls.or` expression. A second test replaces the
receiver during the call. Both modes now update the original object,
and a mutable fallback is captured correctly. Astra approved the revision.

The clean Gradle check of round 152 at `9f6d2a28` passed 5,811 tests
with 76 skipped in library ports. The Maven plugin passed 21 unit and
14 integration tests and the generated archetype built successfully.

The revised bootstrap was regenerated by Gradle. Both `verifyBootstrap`
and `compileCompilerSources` passed. The installed CLI reproduced the
Java and output of all three affected fixtures. The targeted Gradle run
on Temurin 21 passed 1,151 tests with no skips, including 134 compiler,
38 runtime, 21 SMAP, 156 CLI and 802 javac tests. The latter included
772 conformance cases and eight documentation groups. The documentation
built with `mkdocs build --strict`.

## Round 155: place import edits in the written header

A file used a function from a second file of the same package. Adding
the suggested import for `ArrayList` then put it above `package`. The
language server used the position of the last import in the AST, which
could be an implicit import at line zero.

The edit now follows the last package or import declaration in the
source tokens. A qualified name can span lines. Its semicolon and
trailing comments stay with it. Tests apply the actual edits with and
without a same-package call and with zero or two explicit imports.

Claude Code was unavailable. The direct Astra reviewer pointed out
that the first change still split a multi-line import. A further
example separated a doc comment from the function it described.
Both failed before their fixes. The parser rejected a proposed
same-line counterexample without a semicolon before an edit was
available. The revised tests cover a legal same-line declaration,
a trailing block comment and a doc comment. Astra approved the
revision. All seven quick-fix tests passed in the standalone harness.

On Java 21, Gradle passed all 280 LSP tests. A client drove the
installed server over standard input and output, applied the suggested
edit and requested the generated Java. The import followed `package`
and the Java included it. The installed CLI built the edited project
and running it printed 4 and an empty list. The documentation built
with `mkdocs build --strict`.

## Round 156: keep document edits in request order

With the language server busy, editing, closing, reopening and editing
the same file left the server showing the text from disk. Changes had
been grouped by URI across all waiting work. The task before the close
consumed the later edits, then reopening replaced them.

Only consecutive changes of the same document can share a queue entry
now. Every other submission ends that group. The request thread takes
the group under the same lock used to append texts and releases it
before parsing. Completion still has the newest version that parses
when the current text is incomplete.

Both new regression tests failed on the original implementation. The
standalone JUnit run on Java 21 passed all 101 workspace tests. Gradle
passed four focused tests, covering requests between edits, a save of
an erroneous version, reopening and the parsing fallback. A client
requested generated Java twice from the installed server. It saw
`disk()` twice before the fix, then `newest()` followed by `next()` on
each of three runs afterwards.

Claude Code was unavailable. The direct Astra reviewer checked the
queue handoff and approved the change. A background compilation still
logged a rejected submission during shutdown in the standalone run.
Shutdown is separate from edit ordering. The documentation built with
`mkdocs build --strict`.

## Round 157: keep Java diagnostics from the owning module

A Java helper in main referenced a class available only in tests.
The language server reported the missing class and then cleared the
error when it checked the tests. In the opposite direction, a test
module set to Java 17 could report a missing `List.getFirst()` in a
main source targeting Java 21.

The server remembers each module's checked Java files, including
those without errors. A module that lists another module's root
after its own defers to that module for those files. Until main is
checked, a test compilation can still give feedback on shared Java.

Claude Code was unavailable. The direct Astra reviewer found that a
late result could put a removed module back in that set and hide the
remaining module's diagnostics. Holding the request thread through
the rescan reproduced this in five of five runs. Checking the model
when the result arrives fixed all five. A file outside the configured
modules continued to receive diagnostics. Astra approved the revision.

All 281 LSP tests passed in an isolated Java 21 run of this change.
Six Gradle tests passed with the previous rounds integrated. A client
drove the installed server and waited for a separate error in the test
module to confirm that its diagnostics had arrived. The main error
remained visible until the helper was fixed, then cleared while a test
error was still visible. The documentation built with
`mkdocs build --strict`.

## Round 158: recheck argument labels after edits in another package

A call to `diff(left = 5, right = 2)` in package app returned 3.
Swapping the two Int parameters in package util made incremental
Gradle and Maven builds produce -3. Clean builds diagnosed the first
label. With both arguments compiled to positional ints the JVM cannot
detect the mistake.

The parser now records the presence of an argument label while it
collects annotations. The parse cache retains that bit alongside the
ordinary parse result. Both plugins use it when deciding which files
to translate again. A qualified call needs no import, and the owner of
a method can be the result of a factory. To cover both, a change in
any Axolotl package rechecks every file with argument labels. Maven
also refreshes its previous generation state once.

A probe reused the same cache key for eight texts including an
annotation, a string containing a call, a comment before a label,
an inferred top-level value and an explicitly typed one. Only the
labeled calls and inferred value required cross-package checking.
The 155 files in the library ports, 27 compiler sources and six
sample files contained no argument labels. This change adds no
translations there. Projects using many labels may retranslate
unrelated callers.

Claude Code was unavailable. The direct Astra reviewer checked the
parser walk, invalidation and cache upgrade and found no material
issue. On Java 21, 134 compiler tests, five javac tests, a Gradle
TestKit regression and 25 Maven unit tests passed. The new Maven
tests first failed against the original implementation. They also
cover a removed function and a label in a qualified call.

In a separate Gradle project the incremental and clean failures gave
identical AXL001 messages at line 3, column 26. Fixing the labels
restored 3, then generation was up to date. The packaged Maven
plugin rejected the old stale cache, a retry, a clean build and a
second parameter swap. After correction it produced 3 and translated
zero of two files on the next build. The documentation built with
`mkdocs build --strict`. The broader Maven integration run was still
in progress at this checkpoint.

## Round 159: stop queuing background work during LSP shutdown

Closing a workspace could stop the request executor while a compilation
was still preparing its results. The reverse happened when a request
tried to start a compilation after close. Both paths could throw
`RejectedExecutionException`. A test holds a compilation at progress
startup until the request executor has stopped. A second test requests
compilation after close. Both failed before the change.

The shutdown flag, executor shutdown and both submissions now share
a lock. Waiting for threads, compiling and publishing diagnostics run
outside that lock. The request thread still checks whether the module
survived a rescan before using the result.

On the isolated queue fix the standalone harness passed 103 workspace
tests with this change. A further 40 startup and protocol tests passed
both before and after it. The log had shown 30 rejected results and
one rejected compilation request. The repeat showed none. One early
standalone JVM stayed alive after JUnit finished. Both comparison
runs exited explicitly after the tests. The tests still logged some
pipe closures and javac errors reading temporary files during teardown.
A separate probe confirmed that temporary file cleanup can overlap
javac. Changing when those files are removed is outside this fix.

Claude Code was unavailable. The direct Astra reviewer approved the
version that preserves the module rescan check. Seven regressions
covering queue order, shared Java diagnostics and shutdown passed
together in the isolated harness.

Gradle passed all 287 language server tests on Java 21. Their captured
standard error contained no `RejectedExecutionException`. The same
report for round 154 contained 35 mentions. Other teardown messages
about files and pipes remain. A client drove the installed server
through import insertion, three close and reopen sequences and a
main and test compilation before and after fixing the Java helper.
All returned the expected results. The documentation built with
`mkdocs build --strict`.

The remaining Maven checks from round 158 passed all 14 integration
tests and built the generated archetype. A shell wrapper then looked
for a separate Gradle example in the wrong scratch directory. The
example ran independently from its own directory and passed all five
checks described in round 158.

## Round 160: track the complete receiver of a checked property

In an address book a check of one contact's email allowed a second
contact's nullable email to reach `String.concat`. The null checker
used the field symbol and the symbol of its immediate receiver. Those
are identical for `a.entry.email` and `b.entry.email`. The receiver
table was also shared across branches. A check inside a branch that
returned could change what the remaining code was allowed to use.

A flow state now contains the local origins and an immutable set of
checked property paths. A path includes each receiver back to its
root. Branches that rejoin keep the paths common to both. This also
keeps two different checked properties available at once. A bare
property and the same property through `this` match, including when
one reads the field of a data class and the other calls its accessor.

Claude Code was unavailable. The direct Astra reviewer found that
two allocations could share the constructor symbol. In both modes
`C("x").s != null` allowed a separate `C(null).s` and the program
threw for both a class and a data class. Restricting stable receivers
to names, field selections and record accessors gave AXL102 in both
cases. Astra approved the revision. Loop exits need separate work.

The installed CLI checked 80 ordinary class examples and 80 data
class examples, including joins after different checks. In each of
the default and `--no-null-checks` modes, the original checker missed
64 of 144 unsafe reads. The revision rejected all 144 at the expected
lines and accepted the 16 safe reads. A separate Java 21 JAR exposed
a final field and a record with a JSpecify nullable email. In both
modes the original code failed at run time on line 7. The revised
compiler flagged that line. The safe program still produced the
expected primary address, copy address and skip result.

Gradle passed 14 targeted tests on Java 21. The installed CLI reported
AXL102 on the expected nine lines in the additional nested, generic
and record probes and ran five safe cases in each mode. The
documentation built with `mkdocs build --strict`. The wider Gradle
run including the whole javac suite was still in progress at this
checkpoint.

## Round 161: follow assignments through loop exits and repeated tests

A loop looking for a name could leave a nullable local empty on a
`break`. Passing it to `String.concat` then failed at run time. The
checker dropped the branch that jumped and assumed every exit had
failed the loop test. It also checked a `while` condition only with
the values from before the first iteration. A counting loop looked
like a single execution of its body.

Each loop now collects the states at its own jumps. A `continue`
reaches the updates and the next test, as does the ordinary end of
the body. Only the path out through a false condition gets the
narrowing it proves. Each `break` contributes separately. This
also covers a jump out of a `when` and the single pass of the
generated `do` loop that splits a condition containing `try`.

Claude Code was unavailable. The direct Astra reviewer pointed out
that the first revision could reject an assignment in `1..1`. A
probe confirmed it for both `Int` and `Long`. The checker now
compares literal bounds of a plain counting loop to decide whether
the loop must start. It still allows for zero iterations when it
cannot prove this and does not try to compute an exact trip count.
Astra approved the revision.

On Java 21, the old CLI built all eleven failing examples and a
Java caller caught eleven null pointer exceptions in each mode.
The revised Gradle distribution reported AXL102 at all eleven
reads, four further reads including a value passed through three
successive iterations, and three in the counting examples. All
eight safe results matched in both the default and
`--no-null-checks` modes. Gradle passed 16 targeted tests in a
clean copy. The two new regression tests check the exact error
lines and the absence of extra errors.
A separate run passed 44 conformance cases covering loops and
narrowing. The documentation built with `mkdocs build --strict`.

## Round 162: refresh failed callers when a declaration changes

A caller of `diff(left = 5, right = 2)` kept its label error after
the author of `diff` put the parameters back in order and saved.
In another file, `val n = Caller.answer()` kept an error about a
missing method. Reopening documents to clear these messages could
cost the user unsaved edits.

When a Java draft changes, the workspace now retries failed translations
with a parse tree, including those in other packages. It uses the text
in the editor for open documents. If a draft changes during the pass,
an earlier document can be retried. The number of failed translations
bounds the number of passes. This handles chains of callers but does
not guarantee convergence for a cycle.

Claude Code was unavailable. In successive reviews the direct Astra
advisor found stale results in closed and open documents, including
one opened before its dependency. A caller that regained one function
could still have a separate error. The editor then inferred `int n`
correctly while the save still published AXL100. The module compiler
had written the partial Java file too late for type inference. It now
removes obsolete drafts and supplies the current ones before inference,
skipping duplicate class names. Astra approved the combined revision.

On Java 21 all 295 Gradle language server tests passed, including
eight new ones. The installed server was checked over JSON-RPC with
a Java diagnostic marking the end of each compilation, starting with
the one on open. Before the fix both label errors and the missing
method survived the first save after the edit. With the fix the
corrected call and the missing method cleared on that save. The other
label error remained. Renaming the method brought back AXL100 and
restoring it cleared the error again. The import quick fix still
produced a runnable program and checking tests still preserved main
Java diagnostics until the main source was fixed.

## Round 163: keep nullable elements through flatMap

A pipe that counted the characters in a list of rows failed at
`it.length()` when a row contained null. The lambda passed through
`Nulls.flat` had lost the type arguments of the stream feeding it.
There was a second way to miss a nullable element. In a chain ending
with `.get(0).length()`, the checker tested the receiver before it
had visited the lambda that produced the list.

The checker now takes the input of the wrapped lambda from the stream
and visits a receiver before testing its use. This also covers ordinary
Java Stream calls. Claude Code was unavailable. The direct Astra
reviewer approved the changes. Following the results of explicit
`return` statements in a block lambda is separate work.

Before the fix only one of the nine unsafe lines in the new regression
test received AXL102. All nine now do, with no extra errors in either
mode. Gradle passed 24 targeted tests. A separate run of the isolated
patch passed 205 conformance cases.

A Java 21 JAR returned rows containing nulls with JSpecify annotations.
The previous CLI built all five reads and the Java caller caught a null
pointer exception at each one. The revised distribution reported AXL102
at those same five lines, both by default and with `--no-null-checks`.
The safe program kept the nulls in the flattened list, filtered them
before counting ten characters, and used a fallback for a missing value.
Its five outputs matched before and after the change in both modes.

The separate full `check` of a clean archive of round 154
(`4e3a784f`) also finished. The Gradle XML reports contained
5,811 passes and 76 skips with no failures or errors. The Maven
plugin passed 23 unit tests, 14 integration projects and its
archetype check. That archive predates the changes in rounds 155–163.

## Round 164: add doubles in encounter order on a parallel stream

An ordered stream of `1.0e16`, `-1.0e16` and `1.0` produced `0.0`
on a parallel pipe and `1.0` with a left-to-right loop. The translator
used `reduce` with floating-point addition. A parallel reduction can
group the last two numbers first and lose the unit.

Switching to a sequential stream passed the examples on OpenJDK 21
but still relied on an operation whose contract requires associative
addition. It also made earlier stages sequential. The runtime now uses
`forEachOrdered` to add doubles in encounter order. A primitive
accumulator takes the first item as its initial value so that a single
`-0.0` keeps its sign. For a boxed stream the receiver fixes the type
before javac selects the overload of `Nulls::plus`. Known primitive
integer sums still use the JDK's `sum`. Parallel stages may buffer
items, and an unordered stream has no fixed encounter order.

Claude Code was unavailable. The direct Astra advisor reviewed both
approaches and recommended the ordered traversal. The boxed accumulator
now rejects a null result from its operator, covered by a runtime test.
Astra approved the integration.

The installed CLI was tested with 160 lists including signed zeros,
infinities and NaN, using a direct sum, a primitive map and a boxed map.
Each ran with common pool parallelism 1 and 4 and with NullAway on and
off. A Java loop supplied the expected values. Of 1,920 comparisons,
1,212 differed before the change and none afterwards. A Java client
also verified a single read of each input and that closing the stream
remains the caller's responsibility. The old bytecode ran with the new
runtime and retained its old arithmetic. The reverse combination failed
to link on all three paths, so the upgrade guide calls for a matching
runtime and recompilation.

A small telemetry application read batches of JSpecify-annotated Java
records from a separate JAR. It flattened missing samples, skipped
absent labels and summed changes on a parallel stream. In each null
checking mode all 204 reports agreed with a Java loop on the first
available label, count and total, including a single negative zero.

Gradle regenerated the bootstrap and verified it byte for byte in a
separate checkout of the candidate. The compiler, runtime, SMAP and
CLI checks and a selection of javac tests passed, 1,157 tests in all.
These included all 772 conformance cases and eight documentation tests.

The longer Gradle run started on round 160 also finished. Its compiler,
runtime, SMAP, CLI and full javac suites passed 1,276 tests. That run
used the earlier compiler and its corresponding conformance fixtures.

The documentation built with MkDocs in strict mode.

## Round 165: count with the signed values of bounds and steps

`for (i in 0..0xFFFFFFFF)` entered the loop even though the same bound
in an `Int` variable made the range empty. The translator interpreted
the hexadecimal digits as a positive `BigInteger` when deciding whether
the loop should run. It now evaluates the sign at the literal's own
width before widening. This also makes `-0xFFFFFFFF` a valid step of
one and catches a negative step such as `0xFFFFFFFF` before translation.

There was a second problem near the limits of `Int`. Counting down from
2147483648L to 2147483647 by two should visit just the first value.
`Math.floorMod(long, int)` returns an `int`, so the addition that found
the last value could overflow before assignment to a `long`. The
generator widens the bound before the arithmetic. When only javac
knows the types, a min or max of the saved bounds selects their
common width. The empty-range test still uses the original bounds.

Claude Code was unavailable. The direct Astra advisor found that
recognizing unary plus made a previously saved bound stay inline,
exposing the overflow on more inputs. The regression cases now include
unary plus and calls whose types only javac sees. Astra approved the
revised implementation and its integration with the generated bootstrap.

A Java driver called 48 Axolotl functions that read up to five offsets
in a window. It compared the offsets and the selected Java overload
against a loop using `BigInteger`. Java suppliers also recorded the
order and number of reads. In each null checking mode 186 out of
48,750 comparisons failed before the change and none failed after it.
The Gradle distribution passed 60,000 literal checks and, in each
mode, 34 literal and parameter pairs, ten mixed-width cases and 13
cases with Java calls. All 14 selected conformance cases passed.

Gradle regenerated the bootstrap and verified the fixed point.
The compiler checks and focused javac tests passed 151 tests in all.
MkDocs built the documentation in strict mode.

## Round 166: keep the subject of a nested when in scope

In a function with `when (val s = pick())`, a nested `when (s)`
could switch on a top-level `s` instead of the selected value. A
circle of radius three gave the side of the global square, nine.
The generator now keeps the original local name and type while
emitting the arms and restores the enclosing bindings afterwards.
This applies both to a second switch and to a type test after a
guard.

A second problem appeared when the same classes implemented several
interfaces. The first matching interface determined which branches
the checker required. It could demand an `else` for an open interface
even when the subject had a sealed type with all branches present.
The checker now uses the declared type of a plain name. With several
candidates and no reliable type it leaves the decision to javac.
For example, a new binding may keep a narrower type from its branch.
A missing branch in this case can give AXL100 instead of AXL001.
On a declared subject the checker still names a missing case.

Claude Code was unavailable. The direct Astra advisor found that
inferring the type of another `when` could resolve a local name to a
global declaration. Astra also caught a new binding inside an
`is Shape` arm that kept the declared type `Named` in the checker,
even though Java used the narrowed type. Both became regression
cases. Astra approved the revised patches. A separate run of the
two changes passed 81 conformance cases, including the diagnostics
for an open subject and a missing `Text` case.

A Java client used a payment ledger with an open tagging interface and
two sealed interfaces. Declaring the open one first previously gave
four incorrect AXL001 errors. Declaring the sealed payment type first
allowed the build but 683 out of 1,024 transactions used the global
fee instead of the amount credited. With the Gradle distribution all
1,024 results matched in each declaration order and null checking
mode. The test read the global fee after each transaction and also
exercised a narrowed subject and a voided entry.

All 70 selected conformance cases passed on the Gradle distribution.
Gradle regenerated and verified the bootstrap. The compiler checks
and selected javac tests passed 171 tests, including the eight
documentation tests. MkDocs built the documentation in strict mode.

## Round 167: preserve nested nullability in mapper blocks

A Java catalog returned rows of nullable strings. Replacing the identity
expression with `row -> return row` in a stream mapper silently turned
the elements of each row into non-null strings. The checker had only
used expression bodies to bind the result type. It now records return
values while the branch's local types and null checks are in scope and
projects them onto the functional result type. Each mapper owns its
returns. A nested lambda does not contribute its return values.

Two paths can return different mutable lists. Joining their element
types on reads alone could let a caller store null in a shared list of
non-null strings. The checker follows local assignments and arguments
that share type variables with the returned value. A fresh copy can
adapt to the output type. A stored list keeps the permissions of its
original owner. A `Stream.flatMap` mapper can produce streams with
different element nullability because only the elements are taken out.
The same freedom does not apply to the contents of those elements.

Claude Code was unavailable. The direct Astra advisor found that an
early attempt applying the rule to all callbacks could grant writes
through a second callback sharing the result variable. Block inference
here is limited to the JDK stream mappers and the pipe adapters. Further
review and CLI probes exposed aliasing through local choices, stored
factories, null assertions, generic forwarding calls and repeated
parameters of one factory. The regression tests cover both orders of
a stored list and a copy. Multiple producers in a general function and
a direct `List.of` outside a block remain separate problems.

Astra also noted repeated visits when each local appeared twice in the
next call. An instrumented build at depths 6, 10 and 14 visited 253,
4,093 and 65,533 expressions. Checking a call's inputs once per return
reduced those counts to 30, 50 and 70. Forwarded values are still
checked in each destination type. Astra approved the final revision.

On a separate build, nine targeted javac methods and 64 conformance
cases passed. A Java caller exercised guarded reads and wrote to
independent copies. The original list still contained only `"abc"` for
both choices of the condition in both null checking modes.

The Gradle build passed 32 focused javac tests. With a JSpecify JAR
and a Java caller the previous CLI built five reads that threw null
pointer exceptions. The new CLI reported AXL102 at the same five
lines. Four safe results were unchanged. Returning a conditional
local alias of a strict list and a nullable one produced AXL102 on
the incompatible branch in both modes.

After integrating the changes from round 166, the same Gradle
selection and catalog programs passed again, including both alias
checks. The documentation built with MkDocs in strict mode.

## Round 168: evaluate a factory before a later try

In `describe(List.copyOf(xs), try append(xs))`, the copy included the
new element. Factories that use the target type had their own arguments
evaluated early, but the factory call stayed in the outer invocation.
A temporary declared with `var` can change a `List<Object>` into
`List<String>` and break that invocation.

The generator now saves the receiver and the copies in source order.
For an unambiguous local function it uses the parameter's declared type.
The javac model can also supply a public, concrete parameter type,
including for a call in the middle of a chain. The new default method
on `JavaClasses` returns no answer for models without this lookup.
Unresolved overloads, varargs and open type variables can still delay
a factory call. A typed local before the call makes the order explicit.

Claude Code was unavailable. The direct Astra advisor found cases with
Java callees, a type variable hiding a class, and labeled arguments.
A test of 1,600 intermediate calls also exposed redundant target
lookups. The original build took 1.01 seconds and the first working
revision took 6.73 seconds. Keeping the original calls by argument
list and looking up a type only for a factory to the left of a lift
brought this down to 1.06 seconds in the same probe. The regression
test counts lookups instead of imposing a timing limit. Astra approved
the revised implementation.

A Java history service in a separate JAR accepted two copies of the
current entries followed by the result of a save. The previous CLI
copied after saving on success and skipped the copy on failure. The
new distribution captured both snapshots before saving and called
the service only on success. The Java trace recorded one call to
the effectful factory even on the `Err` path. This passed in both
modes. The distribution also passed 72 conformance cases. A separate
translation probe completed chains of up to 10,000 calls with a final
`try` in an argument. Their generated Java had the same lengths as
the original build.

Gradle updated and verified the bootstrap. The compiler checks and
focused javac tests passed 179 tests. The documentation built in
strict mode.

## Round 169: check callbacks sharing a result type together

A chooser accepted a block returning a `List<String?>` followed by one
returning a shared `List<String>`. If it selected the second list, the
caller could add null and the original owner then failed reading the
string. Reversing the arguments made the checker reject the write.
The checker now groups callback results by the type variable in their
functional method and compares their nested nullability at the call.
A conflict can be reported on that call before the later write.

Claude Code was unavailable. The direct Astra advisor identified
three gaps in the first revision. A functional interface inheriting
its method could lose the result type. A callback that only throws
could hide an incompatible callback in the other branch. A `when`
inside an expression lambda could combine incompatible list types.
The revision resolves inherited signatures, retains the returning
arm and checks the values yielded by a switch. Astra approved the
revision after those changes.

An isolated run of the integrated checker passed ten targeted methods.
In each mode the driver checked 70 source lines with expected errors
and ran four positive programs. For a method reference NullAway can
report AXL100 first. The check is for direct result variables. It does
not infer arbitrary nested or wildcard result patterns.

The integrated distribution passed 74 conformance cases for callbacks,
lambdas, stream mappers and method references.
Gradle passed 55 targeted tests. In the original example both null
checking modes had produced a null pointer exception at line 16.
The integrated CLI now reports AXL102 at the chooser on line 10
in both modes. The documentation built in strict mode.

## Round 170: restore the interrupt flag for subclasses

A Java worker threw a subclass of `InterruptedException` on
cancellation. An Axolotl handler naming that subclass observed a
cleared interrupt flag. The generator had decided whether to
restore it by matching a short list of class names. A different
exception with the same simple name could also set the flag.

Handlers for `attempt` and `use` now check the caught object before
running user code. In a typed handler the check widens the reference
to `java.lang.Object` so that Java accepts the type test even for an
unrelated final exception. An untyped handler catches
`java.lang.Exception`. Passing an exception through without handling
it does not change the flag. Neither a wrapped cause nor a suppressed
exception is the object caught by the handler.

The generated check has no corresponding occurrence in the source.
The diagnostic mapper skips it when locating an argument inside the
handler. The regression points to column 55 instead of 5. The
diagnostic for a typed handler also recognizes the qualified default
catch.

Claude Code was unavailable. The direct Astra advisor found that a
package defining its own `Exception` and `InterruptedException` could
make an untyped catch incompatible with the generated test. The
qualified catch fixed the example. Astra approved the revision.

With a separate Java worker JAR, ten of 21 checks failed on the old
compiler in each mode. The new distribution passed all 21 with
NullAway on and off, including handlers that rethrow and a Java
override passing on a checked exception. The generated client also
compiled with `javac -Xlint:cast -Werror` and passed all 21 checks.
Gradle updated and verified the bootstrap. The compiler checks and
selected javac tests passed 184 tests, including the diagnostic
plugin tests. All 45 selected conformance cases passed.
Another 17 conformance cases passed, covering the remaining changed
fixtures. MkDocs built the documentation in strict mode.

## Round 171: keep shared elements safe in collection factories

An immutable outer list can still hold a mutable list. In
`List.of(strict, loose).get(0)` the compiler could give an existing
`List<String>` the element type of a `List<String?>`. Adding null to
that result made the next read through `strict` fail. Reversing the
arguments and selecting the other index had the same effect.

The checker now groups arguments by the type variable they fill in
a null-rejecting factory and checks the nested contracts together.
Map keys and values have separate groups. The existing root check
provides the argument's shape. If no argument has nullable type
arguments, the checker skips the extra traversal. A copy into a
fresh mutable list can still accept the common inferred type.

Claude Code was unavailable. The direct Astra advisor found that a
single argument could itself choose between incompatible lists. It
also found that a pipe mapper could treat an existing stream element
as a fresh value. The final patch checks the alternatives within
one argument and keeps the input contract through the pipe adapter.
Astra approved the revision.

The added checks cover direct type variables in factories such as
`List.of`, `Set.of` and `Map.of`. They do not cover every method
that can create a collection. In particular, `Arrays.asList` and the
nested entries passed to `Map.ofEntries` are outside this change.

The previous Gradle distribution compiled nine programs that then
threw null pointer exceptions. In each mode the revised compiler
reported AXL102 on all nine cases and on five more unsafe lines.
A Java client verified that independent copies could contain nulls
while the original lists remained unchanged. Both distributions
ran the safe program in both modes. Gradle verified the bootstrap
and passed 34 selected javac tests. An isolated run also passed
five tests with the changes to shared callback results.
All 21 selected collection, mapper and factory conformance cases
passed. The documentation built in strict mode.

## Round 172: handle exceptions from resource arguments

In `use (val input = open(try path()))`, the translator evaluated
`path()` before the Java try-with-resources statement. An exception
from that call escaped the handler. A checked exception caught by
the source program could even prevent the program from compiling.

When the opening expression needs preliminary statements and the
`use` has a handler, an outer Java try now encloses those statements
and the resource block. An `Err` still returns without opening the
resource. Java's try-with-resources continues to close a resource
that opened successfully and preserves suppressed exceptions.

Claude Code was unavailable. The direct Astra advisor found that
the diagnostic for a checked exception inside a `Runnable` could
incorrectly suggest changing the outer handler. The diagnostic now
uses the column on the generated line to distinguish a lambda body,
the call around it and a second argument on the same line. Astra
approved the revised implementation. An isolated run passed 20
conformance cases and 25 Java client checks in each mode.

Gradle regenerated and verified the bootstrap. The compiler checks
and focused javac tests passed 185 tests in all. The installed
distribution passed 50 conformance cases and repeated all 25
Java client checks in both modes. The lifted opening now produced
the same `Err` as the direct form. The three diagnostics for
exceptions in and around an inline lambda pointed to the right
handler or interface in both modes. MkDocs built in strict mode.

## Round 173: keep the first import's comments with it

Sorting moved a note about `TreeSet` to `ArrayList`. The formatter
started the sortable range at the first import token. It now includes
the comment lines directly above that token, stopping at a blank line
or code. The scan assigns lines to imports in a single forward pass.

Both new tests failed before the change. Across 768 permutations of
import order, comments, headers and line endings, 288 outputs had
misplaced comments. All 768 now match the expected text and remain
unchanged on a second pass. The installed CLI and the language
server over JSON-RPC produced the same result. A second formatting
request returned no edits. The formatted program printed `[a, b]`.

All 47 selected compiler, CLI and language server tests passed.
Claude Code was unavailable. The direct Astra advisor reviewed
the change and the test results and found no material issues.

## Round 174: compare floating point fields as numbers

A nullable `Double` holding NaN compared equal to `Double.NaN`
but unequal to a parameter holding the very same value. A local
initialized from a Java field had the same problem. The generator
now uses the field or method result type for floating point
comparisons, including boxed Java names. It uses the existing
`Nulls.same` for two known numbers of the same floating point
type when a box is involved. A value typed as `Object` keeps
object equality. Reference identity is unchanged.

The optional `JavaClasses.fieldType` query covers public fields
declared directly on a known owner. Javac, reflection and IntelliJ
implement it. Inherited fields and type variables still need a
typed local for reliable numeric comparison. The previous AXL102
for safe access to a nullable Java field through `Nulls.map` with
`--no-null-checks` is a separate issue.

Before the fix, 25 of 56 Java client checks gave the wrong answer
and one more comparison failed to compile. All 57 passed with Java
sources and with a jar in both null checking modes. Over 32,768
meter readings the previous compiler disagreed with Java on 1,363
changes both at a field read and through a local. Both forms and
the typed control now matched Java on every reading in each mode.

Claude Code was unavailable. The direct Astra advisor checked the
implementation and evidence and found no material issues. Gradle
regenerated and verified the bootstrap. The compiler checks and
selected javac tests passed 186 tests in an isolated build on
`25ea3393`. The installed CLI passed 66 conformance cases.
All 20 IntelliJ Java model tests passed. The IDE setup logged a
descriptor error for the unrelated Database Tools plugin. A
`JavaClasses` implementation compiled against the older jar ran
unchanged with the new interface. Typed locals for inherited and
generic fields passed in both modes. MkDocs built in strict mode.

## Round 175: preserve the meaning of counting loops during migration

After `axl fix`, changing `n` in the body of `for (i in n downTo 1)`
changed the output from 3, 2, 1 to 3, 1, -1. The rewrite read the start
again on every iteration. It also discarded a comment in the header.
A difference of extreme bounds could overflow during compilation.
A separate limit left the sixth nested loop for another invocation.

The warning and the automatic migration now use one plan. It checks
for simple decimal `Int` literals, a positive step and a distance and
count that fit. Headers with comments or line breaks stay in place.
For other bounds or steps the warning describes how to preserve
evaluation order and check the arithmetic. Each accepted pass removes
a deprecated form, so fixing can continue until no edits are accepted.
The checks that validate each set of edits still apply.

Claude Code was unavailable. The direct Astra advisor found that
changing the example counter in a remaining warning made the verifier
reject an outer rewrite. The six-level regression test confirmed the
failure. Reserving distinct names in source order keeps each remaining
warning stable, including a sibling with an empty body. Astra approved
the revision. All 169 selected Gradle tests and ten conformance cases
passed, including CLI and language server checks.

The installed tool preserved the original program byte for byte and
kept all 33 lines of output in a larger example covering aliases, side
effects, mixed widths and limits. Six and eight nested loops completed
in one invocation with all 64 and 256 output lines unchanged. The 114
literal loops at and near the limits of `Int` matched an independent
calculation before and after fixing. Every second `fix --check` was clean.
The 56 selected IntelliJ tests passed. The migration example in
the guide removed all three items in an installed CLI run. MkDocs
built in strict mode.

## Round 176: keep equality dispatch when applying fixes

A class had both `equals(Object?)` and `equals(Label)`. Changing
`Objects.equals(a, b)` to `a == b` selected the second method and
changed the program's answer from false to true. The static helper can
also skip an observable call when both operands are the same object.

The verifier now keeps the call form in its comparison of generated
Java. To accept a change of form for strings and boxed primitives, or
to establish that the short name refers to the JDK helper, it asks
javac to resolve the calls. That analysis runs only on demand and is
shared by files in a translation. It costs an extra analysis of the
module when needed. Missing units or attribution errors leave those
changes out. Rewrites producing identical Java still work.

Claude Code was unavailable. The direct Astra advisor found that
partial attribution could miss an inherited field named `Objects`.
The first version changed false to true both for a Java parent outside
its package directory and for an Axolotl parent behind a Java subclass.
Using the module's translated units and all its Java sources together
fixed both cases. Astra approved the revision.

All 175 selected Gradle tests passed. The installed CLI kept the five
counterexamples unchanged. On a mixed input it applied seven edits and
preserved all 221 bytes of output. A two-file example with nested loops
kept the overloaded comparison in place, changed both loops and two
other comparisons, and printed the same 16 lines. Each final
`fix --check` was clean.
MkDocs built in strict mode.

## Round 177: make the counting loop example self-contained

The documentation test compiled the loop in the migration guide
inside a function with no parameters. Both uses of `items` produced
AXL100. The example now declares a function that takes a mutable list
and removes entries starting at the end. The guide describes when the
subtraction and the number of iterations fit in an `Int`.

The `fix.md` case in `DocsExamplesTest` passed against the installed
compiler. A Java caller checked the order of every removal and the
final size for lists of 0, 1, 3 and 1,024 elements. MkDocs built in
strict mode. Claude Code was unavailable. The direct Astra advisor
approved the change and test evidence.

## Round 178: spend less time finding declarations and tree paths

In a flight recording of the compiler building itself, 1,622 of 4,553
CPU samples showed `NullChecker` looking up paths from the root of a
compilation unit. The checker now records paths by tree identity on
its existing walk for reassigned variables. It keeps the first path
to each node, consults javac for declarations outside the class and
discards the index after the analysis event. The extra live storage
is proportional to the size of the current class. In a second
recording only three of 1,942 samples showed any `TreePath.getPath`.
The sampling windows and total work varied between recordings.

The generator used to build strings for qualified names of unrelated
declarations. It now excludes other packages and non-types early
where only types of the same package count. A suffix mismatch rules
out a qualified name before concatenation. A match still requires the
same exact comparisons. Tests cover shadowing, ambiguous sibling
names, different imports in adjacent files and callbacks that refer
to declarations in a different file.

On JDK 21, translating 27 compiler files with a warm parse cache
took a median 2.05 CPU seconds instead of 3.65 and allocated 539 MB
instead of 2,004 MB. That measures translation up to the generated
sources and maps. All 54 files were byte-identical. Timing just the
checker on the generated `TypeInference.java` gave 231 ms instead of
986 ms with the same 15 diagnostics.

For two programs built with the CLI in process, the figures below are
medians of three measurements after two warmups, with one active
processor and tiered compilation limited to level one. The program
with 110 functions went from 3.21 to 2.42 CPU seconds and from 689 to
399 MB allocated. On the minimal-json port the first timing went
from 2.19 to 3.51 seconds. Repeating with two JVMs alternating order
for eight measured pairs after three warmups gave 2.27 and 2.33
seconds. That does not establish a speedup on this port. Allocations
fell from 336 to 303 MB in the alternating run. The allocation counter covers all
threads. It does not measure peak memory. Java, maps and class files
were byte-identical throughout.

Gradle regenerated the bootstrap, recompiled the compiler and
verified the result. All 144 compiler tests passed. The focused
cross-file test and the corrected counting loop example passed
against the installed CLI libraries. The two isolated changes passed
20 name-resolution and 78 nullability conformance cases respectively.
The longer javac test run was still running at commit time, with a
snapshot of the guide from before round 177. Its documentation tests
are also scheduled with the corrected guide. Claude Code was
unavailable. The direct Astra advisor approved both changes and the
integrated diff. The separate order-dependent diagnostic for
assignments to fields of an earlier file reproduced with and without
the path index.

## Round 179: keep callback contracts across files and JARs

A meter compared a nullable reading with `row?.amount`. With
`--no-null-checks` the checker reported AXL102 on the generated
lambda even though both the Java field and the result of the mapper
allowed null. In a separate example, moving an Axolotl class earlier
in the file order caused two AXL104 diagnostics on assignments of a
lambda and a method reference to its field.

On JDK 21 the model of a compiled `Function` can lose the qualifiers
on its wildcard bounds. The checker now reads the parameter from the
class file for both input and result checks on null-marked methods.
It uses the element contract for each callback in a varargs tail.
The qualifier on `@Nullable T` also matters when inferring `T` from
another argument. To identify the origin of a field the checker asks
javac for the declaring file. The earlier class may no longer have a
tree. Only a source file with a sibling line map qualifies as
generated code.

Claude Code was unavailable. The direct Astra advisor found a
difference for a fixed parameter before a varargs tail and a second
one for a nullable result inside the tail. The first attempt to
handle the fixed arguments missed two unsafe dereferences. The
revised checks cover both positions and parenthesized lambdas.
Astra approved the revisions and the separate source order fix.

Astra also approved the combined change. All 164 selected Gradle tests
and 85 conformance cases passed on the round's sources. The installed
CLI produced the same eight values from the meter for Java source
and JAR inputs, both with and without NullAway. Seven false positives
in calls to varargs methods disappeared. The seven invalid uses in
the same program still failed in each of the four configurations.
All eight sets of diagnostics for assignments to fields matched
the expected results. The positive program printed `one-two-none` in
both file orders and both modes. A separate execution test checked
364 combinations of inputs in each of four configurations. MkDocs
built in strict mode.

## Round 180: distinguish a function from a local argument in IntelliJ

In `label(label)` the first name calls a function and the second
reads a local. IntelliJ renamed both when asked to rename the local.
Renaming the function left its call behind, and renaming a parameter
left the old argument label in place. The first two results failed
with AXL100 and the third with AXL001.

Both resolution and the candidate list for a call now use the same
lookup. A local still takes precedence when reading a value. Calls
look for methods, accessors and functions. Qualified calls use their
existing lookup. Completion still deduplicates suggestions by name,
and this does not add navigation to inherited Java methods.

Both new rename tests failed before the change. With it all 37
selected IntelliJ tests passed, including overload resolution and
parameter information. The installed CLI ran the actual files from
the test IDE after each of the three renames and printed `<top>`
each time. Claude Code was unavailable. The direct Astra advisor
approved the change and identified the remaining limitations above.

## Round 181: remember class outputs across failed builds

A Java checkout application continued to apply a discount after its
Axolotl source was deleted. A failed build between the two successful
builds had discarded the line map for an unresolved draft. Cleanup
lost the association between the source and its classes. With a
duplicate class in two roots the same thing happened. The Java client
still compiled and charged 1,120 instead of 1,400. A clean build no
longer provided the discount.

The CLI now listens for javac's class generation events. It applies
source maps only to outputs reported for the generated source and
records each binary name and a checksum over the source path, output
path and final bytes. A failed translation retains the previous
checksums and the current source list. The next build can remove
unchanged outputs of deleted sources even without a line map. A
successful rebuild also removes obsolete nested classes, excluding
everything javac just wrote. An edited class or a class in a
different output directory does not match. The new callback on
`AxlBuild` is optional. Older manifests keep the previous map check.
The new records cannot recover ownership already lost by an older
compiler.

Claude Code was unavailable. The direct Astra advisor showed that
matching a filename and its `SourceFile` attribute could adopt a
preexisting Java nested class. The advisor also found that adding a
second source root during a failing build could lose an entry, and
that a successful edit removing a nested type lost its checksum.
All three regressions failed on the earlier candidates and passed
after the changes. Astra approved the revision.

The standalone checks covered 14 CLI tests, the source mapping
suite, four trace checks and 42 checks of Java consumers. All 13
classes of an example with private types, interfaces and enums
were accounted for and later removed in each mapping mode. Its
handwritten Java class remained. A separate example with a source
in `kiosk/` declaring `package billing` retained stale outputs both
before and after the change. The AXL014 warning identifies that
mismatch. It needs a separate mapping between source and package
paths.

All 145 selected Gradle tests passed, including the CLI and daemon,
source mapping, Java compilation and documentation. With the
installed CLI a direct Java import of the deleted class failed on
both incremental and clean outputs. A client loading five optional
classes saw all five discounts disappear. The two builds produced
identical Java, maps and bytecode, both with and without SMAP. MkDocs
built in strict mode.

The full Gradle check of round 172 at `25ea3393` completed during
this work. The first run failed to download Gradle 8.5 in the
compatibility test. After populating the wrapper cache, the complete
check passed with 5,856 tests passed and 76 skipped. This includes
all 47 Gradle plugin functional tests. Maven also passed 23 tests,
14 invoker projects and the generated archetype project. These totals
refer to that earlier revision.

## Round 182: choose numeric and list overloads without losing values

A price of `16_777_217` became `16_777_216` when the first overload
took a Float. The generator wrote a suffix before javac saw the Int
overload. A call by simple name differed from the qualified call in
42 of 196 comparisons with Java. In a separate example a list of
strings picked `Object...` or `String...` according to declaration
order. An Axolotl interface sent a list of nullable integers to its
string overload, which failed to compile.

For integer literals in calls by simple name, consider the parameters
that can take a number at that position. Add a suffix only on
agreement, taking methods of the class and inherited methods into
account. A call that relied on the first of two incompatible boxed
types can now give AXL100. Spell the type with `7L` or `7.0`. The
check does not eliminate overloads based on the other arguments.

For a spread list with a known element type and matching fixed
parameters, choose a compatible vararg component. Use the declared
array type so that a Java method taking `CharSequence...` can write
a StringBuilder. Keep nullable integers boxed. Java models can
restrict calls through a class to static methods. The default
implementation retains the previous behavior for integrations
without modifier information. The generated public signatures of
the user's code are unchanged.

Unknown list elements, erased types, different fixed parameters and
incomparable choices can still depend on declaration order. For
example, a call with an integer price and a spread list of tags can
still lose precision with `(Float, Object...)` and `(Int, String...)`.
An explicit wrapper with one signature avoids that case.

Independent Astra advisers reviewed the changes directly because
Claude Code was unavailable. The reviews caught signed zero, a
vararg of arrays, an instance method considered for a static call,
and unboxing a nullable element of a singleton list. Further
examples found collisions with inherited methods, including a
default method called without any varargs, and an inferred list
using an unrelated name from an outer scope. The advisers approved
the revisions. The binary fixture needed an explicit non-null
return annotation on both `boxedFirst` methods to satisfy strict
Java interop. The last review checked this change and its output.

Gradle regenerated and verified the bootstrap. All 144 compiler
tests and 52 selected javac tests passed, including the documentation
examples. The installed CLI matched Java on all 196 numeric cases in
four call forms, 28 inherited cases and the 30 outputs of the spread
program, with Java sources and JARs under both null check settings.
All 77 selected conformance cases passed.
All 57 selected IntelliJ tests passed. MkDocs built in strict mode.

The subsequent full Gradle check on this round's sources passed
in 40 minutes. The test reports contained 5,897 passes, 76 skips
and no failures or errors. The Maven plugin also passed 25 unit
tests, all 14 Invoker projects and the quickstart build. This run
predates the following rounds. Only the changelog and audit text
differed from the committed tree.

## Round 183: connect generated packages to source paths

Removing `kiosk/Offer.axl` left `billing/Offer.java`, its line map
and both classes in place. This happened even after round 181
because `package billing` produced a different path from the one
the cleanup code checked. AXL014 correctly warned about the mismatch,
and compilation succeeded.

Track the mapping in `.axl-build` for sources whose output path
differs. Retain mappings across failed builds. A successful package
change removes the old outputs once the other sources' new names
are known. A class still needs the recorded hash of its source path,
class path and contents. A common filename only narrows the search.
For earlier lists of binary names the corresponding line maps can
recover a misplaced source. With neither that information nor an
explicit mapping, the CLI cannot recover every forgotten output.
There is no scan to delete files by matching a filename alone.

The first three regression tests failed before the change. The
first attempt missed an earlier class list when two files of the
same name swapped packages. A direct Astra review, used because
Claude Code was unavailable, also found that a failed build could
give an output to a new source while leaving a nested class owned
by the previous source. Two more tests failed on that revision.
The CLI now checks the hashes for removed sources left without an
output. Both tests passed, as did all 21 focused CLI tests. Astra
approved the correction.

A Java checkout client built against the previous CLI first charged
1,120 and 1,400 for the two possible discount packages. After moving
the offer it charged 1,400 and 1,260. After deletion both charged
1,400. Edited Java and a separate Java class with a dollar sign in
its name survived the tests.

All 159 selected Gradle tests passed, including the CLI and its
daemon, SMAP, Java integration and the documentation examples.
The installed CLI reproduced the checkout results above and removed
all four outputs in the original AXL014 example. With and without
SMAP the clean and incremental builds had identical Java, maps and
bytecode after retiring five offers. Recompiling a client that
directly imported a retired offer failed on both builds. MkDocs
built in strict mode.

## Round 184: check the amount before choosing a vararg array

A price with a list of tags still rounded `16_777_217` down to
`16_777_216` after round 182. This time the declarations differed
in both fixed and variable parameters. Passing an Object array
eliminated the more specific `(Int, String...)` method. Simply
passing a String array was also wrong. With a Long amount Java
called `(Float, Object...)`, and writing an integer into what the
method received as an Object array raised ArrayStoreException.

For a non-null element type and reference varargs, check the
differing numeric positions before choosing the component. Keep a
more specific array only if its fixed parameters are also at least
as specific. A primitive literal as the only fixed argument can
widen before it can box. This matters for the same write through
`Object[]` with `(Integer, String...)` and `(float, Object...)`.
The first draft still failed this write. The second passed.

The checks use numeric literals and names with written primitive
types. Crossed choices, general boxing, unknown arguments and
erased signatures can still fall back to the original order. This
does not attempt to implement all of Java overload resolution.
Changing the array can change the selected overload. Generated
declarations and the runtime API are unchanged.

Astra reviewed the change directly because Claude Code was
unavailable. The adviser approved it within these limits and
pointed out that the earlier fallback still applies when only
a boxed parameter fits. The regression program also keeps the two
warnings for actual Long to Float conversions. Its original build
had two errors passing a list of objects to the overloads declared
in the opposite order.

Gradle updated and verified the bootstrap. All 144 compiler tests,
52 selected javac tests and 78 selected conformance cases passed.
The installed CLI agreed with the Java controls on all 27 calls
with Java sources and JARs under both null check settings. Previously
11 of 27 calls differed in each run. Two additional Java array
writes now succeed in all four runs. The two calls with the wider
list and the narrower overload declared first compiled and ran.
MkDocs built in strict mode.

An additional check on an early copy of round 178 finished during
this work. Only the old counting loop example failed among 278 tests.
With the example from round 177, all nine documentation tests and
144 compiler tests passed, as did bootstrap verification and
compilation of the compiler sources.

## Round 185: retranslate a package that loses a declaration

A checkout module declared a sealed `Offer` with `Flat` and `Percent`
in separate files. Moving `Percent` to a new package and dropping
its implementation of `Offer` without changing the path gave AXL014.
Gradle translated one file out of five and Maven one out of four.
Both left `permits Flat, Percent` in the old package, although
`core/Percent.java` was gone. javac failed. A clean build correctly
permitted only Flat and compiled.

The plugins already knew the new package from the source. Read the
previous package from the generated paths for modifications as well
as deletions. Gradle considers every previous output when two source
roots share a relative path. Maven also remembers the previous
package when it discards the output of a duplicate declaration.

A Maven version 3 state file could have all the current source hashes
and output paths alongside stale Java. A test that restored that pair
of Java and map files failed even with the new invalidation rule until
the state version changed. Version 4 forces one regeneration. In an
existing version 3 build it regenerated four files and the next run
regenerated none. An independent Astra adviser reviewed the plugin
changes directly because Claude Code was unavailable and approved
both the implementation and the additional recovery test.

After the change Gradle translated four of five files and Maven
three of four. In each project the incremental output matched the
clean output byte for byte and javac accepted both. Repeating the
Maven build translated no files. The duplicate declaration still
reported AXL015 and removing it restored the correct permits list.

Four focused Gradle TestKit tests passed. `:axl-maven-plugin:check`
passed all 27 unit tests, all 14 Invoker projects and the generated
quickstart project. The strict documentation build passed.

## Round 186: rename the implementation of one overload in IntelliJ

A formatter declared `render(Int)` and `render(String)`. Its class
implemented them in reverse order. Find Usages of the first method
included a call with a string. Renaming from either end could leave
the interface without an implementation and fail with AXL017.

The plugin now follows the overridden methods in the generated Java
view in both directions. A property can still implement a member
without parameters. The walk crosses intermediate interfaces that
inherit the member and stops on a cycle in an unfinished file.

An independent Astra adviser reviewed the patch directly because
Claude Code was unavailable. The reviews exposed cases where matching
the source types still changed a call. For `Store<Int>`, Java sees
`put(Integer)` alongside `put(long)`. The literal in `ints.put(1)`
widens to long, but forwarding an Integer selects the first method.
Reading a primitive field and calling its boxed accessor can also
select different overloads. The resolver now uses the generated
types of parameters, return values, fields and accessors where it
can recover them. Complex argument expressions can still leave the
overload unknown.

Six initial fixture tests exposed the grouping error. Further tests
covered boxing, intermediate interfaces, an editing cycle and nested
calls. An intermediate rename compiled yet changed six lines of
output. With the reviewed fix all twelve output lines matched the
original byte for byte. Astra approved the final revision. A broader
IntelliJ run passed 164 tests, including rename, overload resolution,
parameter info, documentation and the Java model.

## Round 187: resolve overloaded methods in the language server

With the formatter from round 186, the installed server returned all
four calls as references to `render(Int)`. Rename changed the wrong
implementation and left the program with AXL017. All nine new
refactoring tests failed on the earlier server.

For calls with overloaded names on Axolotl types, read the method
javac selected in the generated unit. Match repeated calls on the
same line by the order of their names, including nested calls.
Follow the declarations that override each other through generic
interfaces, keeping a field's accessor separate from other overloads.
If the arguments do not identify an overload, Rename can refuse the
edit. This also applies when translation moves calls between lines
and their targets cannot be recovered. A documentation link without
a signature still names a member by name alone.

Astra reviewed successive revisions directly because Claude Code
was unavailable. The reviews exposed ambiguous arguments and calls
where boxing or a private overload changed the result. In one
intermediate version a rename compiled and changed `long 1` into
`int 1`. A sibling class in the same file could use the same private
method. In another file only the public overload was accessible.
Check for overloads before excluding private methods, let javac
select the target and keep the accessibility check for the fallback.
Completion still hides private members outside the type.

Astra approved the final revision. All 34 refactoring and navigation
tests passed. The two edits in the cross-file example each preserved
the two lines of output. Replaying 38 edits across four other
programs reproduced the checked edits. The installed server answered
32 definition, reference and rename requests as expected. Its eight
edits of the formatter selected the correct groups. Running the
renames from the interface and the class preserved all four lines.
The full `:axl-lsp:check` passed all 304 tests. The strict
documentation build passed.

## Round 188: missing zones and dates in java.time

A calendar importer used `TemporalQueries.zoneId()` to read the zone
from a local date and time. Both `formatter.parse(text, query)` and
`query.queryFrom(start)` could put null in a `ZoneId` local. Strict
mode accepted both and the first call to `getId()` failed. Invalid
input to `parseUnresolved` failed on the next dereference too.
In all, eight examples compiled and threw NullPointerException.

Six results can be absent by contract. The JDK model now checks
them in both modes, including a query's missing result even when
the type argument of `TemporalQuery<ZoneId>` has no nullable marker.
The other two cases are specific to query-based parsing. Although
the Javadoc promises a result, JDK 21 passes a query's null result
through. Even `parseBest` stops after the first such query. Strict
mode now checks both calls. The model asks javac and IntelliJ for
the second parameter type to distinguish the `ParsePosition`
overload, which still returns a value or throws.

The independent Astra adviser reviewed the change directly because
Claude Code was unavailable. The first review identified a false
positive in the parameters of lambdas passed to the two parsers.
Both lambda bodies began to report AXL104. A temporal query always
receives a non-null accessor. Recording this input contract restored
the original output of both calls. Astra approved the revision.

On the final candidate 144 compiler tests, 36 selected javac tests,
23 IntelliJ tests and 61 conformance cases passed. The installed
CLI rejected all eight unsafe uses. The import with null handling
read the Berlin zone when present, used its configured UTC fallback
when absent and reported an invalid date. A separate free-time
calculator matched the Java implementation on 16 fixed cases and
128 generated comparisons under both UTC and Asia/Kathmandu.
The strict documentation build passed.

## Round 189: keep nullable components when matching a record

A warehouse dispatch program passed Java records to Axolotl and
used `Result` to distinguish missing inventory and invalid counts.
A smaller example compiled `r.value.trim()` in the `Ok` branch of
`Result<String?, String>` and threw on `Ok(null)`. The same problem
occurred with a nullable bin read through a Java record and with a
nullable field of a generic data class inside a second match.

The generated Java uses record patterns such as `case Ok(var r$1)`.
The checker knew about unknown Java values but dropped the nullable
marker of the component bound to that variable. It now matches the
record's supertype to the subject, applies the recovered arguments
to each accessor and records possible nulls separately from the
types of nested elements. The diagnostic names the original
accessor. No change to Java generation or the runtime was needed.

An independent Astra adviser reviewed the patch directly because
Claude Code was unavailable. Following that review, a second client
of the test JAR checks both missing and present fields. The record
reverses its interface's type parameters. Reading its non-null zone
is safe, its label has the nullability of the corresponding type
argument and its note is explicitly nullable. Both clients and the
other three new conformance cases passed. Astra approved the revision.

The installed CLI rejected all four unsafe bin reads, the original
example and the nested data class example with AXL102. All 36 routes
of the working application agreed with the Java implementation.
The 93 selected conformance cases, 40 javac module tests, 10
documentation tests and the strict documentation build passed.
One separate issue remains with a chain of safe calls on a nullable
list inside `Ok`. The default generator can still report AXL102
where an explicit local and null check work.

## Round 190: non-null receivers of safe calls

For `Result<List<String?>?, String>` the chain from round 189
failed in the default mode. The same code worked with inline Elvis
or a separate list parameter. The underlying NullAway diagnostic
pointed at the generated lambda parameter in `$n1.get(0)`.
The runtime only calls the mapper after checking the receiver for
null. State that fact on its input type in `Nulls.map`. The list
element and the result of the mapper may still be null.

On the old runtime the positive case failed and the negative case
reported an error on the generated parameter. The revised runtime
still reports AXL102 for either missing safe call and for returning
the nullable result without handling it. An independent Astra
adviser reviewed the change directly because Claude Code was
unavailable and approved it. Both the default and inline builds
ran with identical output on both runtime versions. The public
signatures, JVM descriptors and instructions printed by
`javap -public -s -c` matched. The new type annotation is needed at
compile time. All 40 runtime tests and 15 selected javac tests passed.
All 85 selected conformance cases and the strict documentation
build passed.

## Round 191: infer a callback result before the numeric fallback

A date query that read the day of the month worked through a local
`Int?`. Writing `?: -1` directly after the call gave AXL100 because
javac tried to choose an overload of `Nulls.or` before it knew the
result of the query. A Java helper returning the result of a parser
or null showed the same failure with `Integer::parseInt` and with
lambdas returning Int, Long, Float and Double.

The first version put the call in a temporary. Independent review by
Astra, used directly because Claude Code was unavailable, identified
two changes in the evaluation of an earlier argument. Both reproduced.
A method reference bound to a changed field gave 1 instead of 3.
An earlier generic factory lost its target type and gave
`List<Object>` instead of `List<String>`. A conditional branch
still failed to compile.

Using the existing `Nulls.typed` helper in place solved all three
cases. The next review found that it would box primitive results
such as byte. Both byte and short then failed with ambiguous calls.

Keep the temporary inside a Java switch expression at the original
call site. This also preserves the primitive type. Use it only when
the translator does not know the type of the call, an implicit
lambda or method reference needs inference and the integer fallback
is passed directly. A lazy fallback such as `-1L` still supplies a
target type to a generic call that needs it. The extra block in the
generated Java is a cost of preserving the evaluation order without
boxing the result or changing the runtime.

Gradle regenerated the bootstrap and verified it. All 144 compiler
tests and 66 targeted conformance cases passed. Both Elvis modes
gave the same 18 lines in the new case. An unsafe mapper that
dereferenced a nullable argument still gave AXL102 in both modes.
Seven sample programs compiled in each mode, including the original
calendar importer. The conditional, order and generic target cases
ran correctly. Checks of primitive byte, short, char, int and long
results matched the previous compiler. Astra approved the final
revision.
A further integration run passed 40 javac tests including the
documentation examples, and 83 IntelliJ tests. The strict
documentation build passed.

## Round 192: standalone Gradle tasks with configuration on demand

Running `:axl-cli:verifyBootstrap` with `--configure-on-demand` failed
before translation. The CLI read the compiler's source sets before its
Java plugin ran. Other tasks needed its compile classpath or grammar
task. In all, seven CLI tasks failed when requested separately.
`:benchmarks:translateBenchmarks` likewise looked up the runtime jar
too early. Configuring the supplying project first with its `help`
task made each failure disappear.

The CLI now declares the evaluation dependency on the compiler and
the benchmarks declare theirs on the runtime. This also configures
one more project for each module's own `help` task. The jar provider
stays inside the task registration so the configuration cache can
store the argument provider.

Both new Linux CI commands failed on the previous revision and
passed with the change. All 17 dry runs passed and reused the
configuration cache on a second run. Seven comparisons against
working invocations on the previous revision gave the same tasks
in the same order. The bootstrap and benchmark checks also passed
in dry runs with the configuration cache disabled.

On Java 21, `:axl-cli:verifyBootstrap`, `:axl-cli:compileCompilerSources`
and `:benchmarks:translateBenchmarks` each ran separately with
configuration on demand, then reused the configuration cache. All
three passed together with normal configuration. The strict docs
build passed. Claude Code was unavailable. Astra reviewed the
changes and evidence directly and found no material issues.

## Round 193: looking up currencies by code and by country

A CSV ledger grouped ten entries in USD, JPY, EUR and KWD. A Java
caller summed integer minor units and got the same amounts as the
Axolotl implementation using `BigDecimal` and `Map.merge`. Looking
up the currency for Antarctica was a different matter. On JDK 21
`Currency.getInstance(Locale.of("", "AQ"))` returned null. So did
`getCurrency()` on `DecimalFormatSymbols` with the invalid code ZZZ
and on a `DecimalFormat` using those symbols, even through a
`NumberFormat` reference. All four assignments to `Currency` passed
strict mode and failed when the program read the code.

Both javac and IntelliJ now consult the parameter type for the
two one-argument currency factories. A string code gives a currency
or throws. The locale overload can return null. Both null modes
check these results, including method references. The rules for
number formats use the class that declares the method.

Claude Code was unavailable. In a direct review Astra pointed out
that matching all overrides would flag a custom implementation
that promises `@NonNull`. Both modes reproduced that false positive.
The final version keeps AXL102 for the inherited method and accepts
the override. The test calls it and gets GBP. Astra approved the
revision.

The original four assignments now report AXL102 in both modes.
With explicit handling of missing currencies, the Java and
Axolotl ledgers agreed in both modes. The neighboring
`NumberFormat.parse(text, position)` check still gave AXL104 in
strict mode. All 71 targeted conformance cases, 144 compiler tests,
64 javac tests (including ten documentation tests) and 76 IntelliJ
tests passed. The strict documentation build passed.
The Money library in the Kotlin developer corpus passed its
nine tests against the new compiler, including the Java caller.

## Round 194: preserve overloaded imports during formatting

Sorting the imports in a price calculation changed 16,777,217 to
16,777,216. When the overloads came from different files, the first
import determined the array type for a spread argument and javac
could select the overload that took a float. A direct call with the
same tag kept the exact amount. In other examples formatting lost
a checked exception on a method reference or dropped a parameter
check for a Java caller. Translating one file in isolation cannot
see the other declarations.

The formatter sorts imports that share a simple name as one
group, under the first qualified name it encounters. A stable
sort keeps their order and their comments. The second parse now
compares imports by simple name so it rejects a change of order
within a group even if both translations are inconclusive.
This preserves the source order. It does not resolve overloads
or repair files that were already reordered.

The focused run passed all eight formatting tests. Its daemon
teardown failed because the existing assertion requires at least
two digits in the job count and the selected tests ran two jobs.
With that assertion unchanged, all 184 CLI tests and 146 compiler
tests passed. The strict documentation build passed. Claude Code
was unavailable. Astra reviewed the patch and evidence directly,
confirmed the cause of the teardown failure and approved the change.

Five programs built and ran before and after formatting and
passed a second formatting check. Their outputs matched the
originals, including the exact price, the selected string
overload and the result of the reader callback. The Java
parameter checks worked with both source and jar dependencies.

## Round 195: check parameters when an import can name the wrong validator

The full Gradle check of the round 191 commit `6badada5` finished
in 22 minutes 15 seconds. Across the Gradle XML reports 5,947
tests passed and 76 were skipped, with no failures or errors.
The Maven plugin also passed 27 tests, 14 Invoker cases and the
generated project's verification.

A Java caller passed null as a postal code. An imported validator
appeared to handle it, so the generator omitted its entry check.
Java actually selected a second class's more specific boolean
method, which silently returned false. Both the function and a
constructor were affected. A field import can bring in a method
too, since both forms use Java static imports.

The generator now keeps the check for competing imported owners
and when an enclosing type can inherit a method that hides the
import. The latter rule is conservative, even for an unrelated
supertype, because public signatures alone miss protected methods.
The exception message can change. Qualifying the validator keeps
its own message. Local declarations take precedence over a single
import of `Objects.requireNonNull`.

Claude Code was unavailable. In a direct review Astra identified
an implicit superclass case. A call of `equals(text)` reached
`Object.equals` even with no written supertype. The first revision
returned false for null. The final revision checks the parameter
and Astra approved the change.

All nine Java calls that accepted null now reject it. Disabling
parameter checks reproduced the original output. An explicit
validator retained its message. Both import orders worked when
building against Java sources and a jar. Gradle regenerated and
verified the bootstrap. All 146 compiler tests, 94 targeted
conformance cases and the strict documentation build passed.
JavaPoet, which imports its own parameter validators, passed
387 tests with one skipped under its existing test configuration.

## Round 196: spread a list across overloads in separate files

In a price calculation, the same call with two strings returned
16777217 when written out and 16777216 with `*tags`. The first
import chose an object array and the overload that rounded the
price to a float. A second program printed `spread objects 2` and
`direct strings 2`. Keeping imports in order in round 194 stopped
the formatter changing the answer. Writing the imports in the
other order could still change it.

The checker now compares the fixed parameters using the imports
of each declaration, including types inside lists. It finds the
file by declaration identity. Two functions can have identical
syntax and positions and mean different things by `Date`. This
also lets the existing numeric rules compare an integer and a
float prefix across files. An extra owner without a matching
Axolotl declaration can still prevent that comparison. Mixed
Java and Axolotl overloads need separate work.

Claude Code was unavailable. Direct review by Astra found two
regressions. A local enum called `Appendable` hid the name of the
Java interface in the generated array helper. The generator now
keeps the qualified name. Eight existing Java snapshots changed
only in that qualification. A private enum beside an interface
lives in `Config$Private`. The checker now uses that name too.
Both examples ran and Astra approved the third revision.

Both import orders preserved 16777217 and selected the string
overload. Gradle regenerated and verified the bootstrap. The 146
compiler tests and 120 targeted conformance cases passed, including
12 cases whose generated Java was checked during this round.
All 28 targeted javac tests, 84 IntelliJ tests and the strict
documentation build passed.

## Round 197: checked exceptions on a reference passed to an imported method

A row reader passed `Main::letter` to `first("abc", Main::letter)`.
Only the string overload accepted the arguments. Its callback
declared `IOException`. Importing another class's numeric overload
first made the compiler omit the exception and report AXL100
inside `letter`.

For static imports the compiler now looks up the static overloads
of each owner, including those brought in with a field. It can
exclude a signature when a literal at another fixed position
cannot reach that parameter by widening, boxing or a reference
conversion. Where the other argument is a name or a call, the
compiler requires the remaining interfaces to agree. A direct
call of the function still prevents inference. Qualifying the
owner can resolve an uncertain case.

Claude Code was unavailable. In a direct review Astra identified
a missing alternative when the reference is one of the varargs.
The first revision gave a callback an inappropriate `throws`
clause. The compiler now checks the component type there. A
nonthrowing callback again gives AXL100 on the read in the body.
Two references passed together to a throwing interface ran and
returned `yy`.

Astra approved the revision. Both import orders printed `a`
and the program built against a jar matched the run with Java
sources. All six negative callback cases gave the expected
AXL100 diagnostics. Gradle regenerated and verified the bootstrap.
The 146 compiler tests, 122 targeted conformance cases, 28 javac
tests, 84 IntelliJ tests and the strict documentation build passed.
The search for direct calls still counts an unrelated method with
the same name and a different number of parameters.

## Round 198: calls in resource handlers and statement attempts

An application reads a log, parses each line with `mapResult`
and totals the valid entries. The handler for a missing file
prints a report that can itself fail. With
`else e -> println(try note(e.toString()))`, the compiler stopped
with an internal exception. The same happened in a `throw`.
Several other handlers emitted Java that javac could not compile,
including a safe call to a method returning void.

The generator now uses ordinary statement generation inside
the Java `try` and `catch` blocks. Resource closing and interrupt
restoration still precede the handler. A failed `try` in a
`use` handler leaves the function before the call. The call
and handler of an `attempt` still reject an embedded `try`
with AXL006. Two Java snapshots lost three unnecessary copies
of local variables. Lambdas that need a copy still get one.

Claude Code was unavailable. Direct review by Astra found a
missing `new` in a qualified constructor before `?.` and a
missing conversion of a list to a Java array. The revised
generator handles ordinary and lifted constructor arguments,
including `java.io.File(try note(text))`. A discarded result
such as `trim()` now gets the same check as a standalone call.
A second review caught a line number error when a safe call
shared a line with the preceding step. Each segment now keeps
its own source line.

Astra approved the third revision. The AXL100 example moved from
the start of `attempt` at 6:5 to `trim` at 7:23. An exception
thrown by the called method pointed to the safe call on line 11.
The original log reader returned 10, a parse error for a damaged
entry and the reporting error for a missing file. Both illegal
uses of `try` in `attempt` still gave AXL006. Gradle regenerated
and verified the bootstrap. All 146 compiler tests passed.
The 216 targeted conformance cases included 86 programs using
safe calls. All passed, as did 21 SMAP tests, 14 javac tests
and the strict documentation build.

## Round 199: numeric comparisons after a map

A sales report filtered lines by their tax rate. Moving the field
read from `filter { it.tax == rate }` into `map { it.tax }`
changed the count for negative zero and for NaN. Even an identity
map changed the answer. In a comparison of nullable discounts,
taxes and amounts, 18 of 48 answers differed from Java using
unboxed numbers. Comparisons against numeric literals also
produced two false AXL102 diagnostics.

The generator already inferred the result of a one-expression
mapper for `sum`. It now makes that type available to the next
lambda. A mapper that declares a wider parameter, for example
`map { x: Object? -> x }`, keeps object equality. A written type
can also supply information missing after a `flatMap`. When the
compiler knows neither the source element type nor the mapper
parameter type, a later comparison may still need an annotation.

Claude Code was unavailable. In a direct review Astra found a
field that hid a lambda parameter during inference. A mapper
parameter called `rate` and the implicit `it` both reproduced
the problem. The generator now binds the parameter as a local
while inferring the body type and restores the previous binding.
The test checks comparisons in the pipeline and reads both
fields afterwards. Astra approved the revision.

With and without NullAway all 48 answers matched. Six comparisons
using wider types kept their previous results. Twelve unsafe
dereferences still gave AXL102 in each mode. Both comparisons
with literals compiled and ran. The 30-line conformance output
matched and Gradle regenerated and verified the bootstrap.
All 146 compiler tests, 138 targeted conformance cases, 40
runtime tests, 22 javac tests and the strict documentation
build passed.

## Round 200: package access on a static import

A Java library in the same package used a package-private
method to read a row. Passing `Main::letter` to it gave AXL100
in the body of `letter`, even though the callback allowed
`IOException`. Conversely, skipping a protected overload that
accepted a plain `Function` let the compiler add an unwarranted
`throws` and report the error at the reference.

The callback lookup now asks for the static methods available
from the importing package. The javac, reflection and IntelliJ
models check visibility in the declaring package, hidden
signatures and package access along the superclass chain.
A static method on an interface is available on the interface
itself. Other implementations of `JavaClasses` keep their
existing static lookup by default. Java still checks access
to the types and modules involved.

Claude Code was unavailable. An independent Astra agent
reviewed the change directly and found no blocking issue.
We clarified which method's declaring package matters in
the changelog.

With Java source and with a separate JAR, the example printed
`a`, `b` and `d`. A client in another package saw only the
public overload. The negative example gave AXL100 at the
read, with no added throws clause. Gradle regenerated and
verified the bootstrap. All 147 compiler tests, 45 targeted
conformance cases, 29 javac tests, 85 IntelliJ tests and
the strict documentation build passed.

The full Gradle check of the round 197 commit `7f84aecb`
finished in 23 minutes 20 seconds. The XML reports show
5,963 tests passed and 76 skipped, all skips in the library
ports. The Maven plugin passed 27 tests and all 14 Invoker
projects. The application generated from the archetype passed
its test. These counts precede rounds 198 and later.

## Round 201: spreading a list into a statically imported Java method

A program that imported both an Axolotl `select(Object...)`
and a Java `select(String...)` printed `objects 2` for a list
of words. The same two words passed separately, or the same
list passed to `Words.select`, printed `strings 2`. With only
the Java import the spread gave AXL001.

The checker now includes Java methods available through
`import fn` and `import val` in the comparison used to select
an array. It uses the declaring file's names and compares
fixed numeric parameters too. Members of the receiver can
hide static imports, including inherited interface methods
and Java methods with protected or package access. The
three class models now expose inherited signatures separately
from those available through a static import. An older
implementation of `JavaClasses` can still supply its ordinary
signatures by default.

Java signatures here are erased. With a nullable element
and the same fixed parameters, an Axolotl declaration that
explicitly accepts nulls can keep the call. Unknown imports,
plain arrays and incomparable fixed arguments can prevent
narrowing. The checker does not attempt full Java overload
resolution. The upgrade guide notes that recompiling a spread
can change which implementation runs.

Claude Code was unavailable. Independent direct reviews by
Astra led to two revisions. The first attempt passed a
`String[]` to an inherited Java method that wrote an integer,
giving `ArrayStoreException` in two programs. An unrelated
array overload could also make a nullable integer list select
a primitive array and fail with AXL102. A suspected new
ambiguity for `Object`, `Serializable` and `Cloneable` was
already present in the baseline.

The second review found that overloads in one file still
needed their previous choice with a fixed argument. A default
method of an Axolotl interface counted one `int[]` instead
of two numbers. Reflection also lost a public varargs method
behind a visibility bridge. The five programs now match
commit `605eee2e`. A visibility bridge preserves the
method and a bridge for a specialized
parameter hides the erased varargs declaration. Astra
approved the third version.

All three calls printed `strings 2`. In each case `javap`
showed the descriptor for `String[]`. The Java-only import
worked too. The fixtures also check a writable `CharSequence[]`,
the exact integer 16,777,217, an empty list, a nullable
element, a field import and package access.

Gradle regenerated and verified the bootstrap. All 149
compiler tests, 105 targeted conformance cases, 29 javac
tests, 85 IntelliJ tests and the strict documentation build
passed.

## Round 202: distinguishing callbacks from calls by argument count

A private `read(input, row)` passed to a Java row reader
could not call `input.read()`. Renaming the function to
`letter` was enough to make the same code work. The check
for direct calls recorded the name alone. A pipe stage
could likewise rule out a callback called `map`.

The reference visitor indexes targets by name once per
package or private file. A call must fit a declaration's
parameter count, including zero or more varargs. A built-in
pipe stage still visits its arguments and lambda. The
visitor now sees calls in data class initializers too.
The separate walk for methods used on private types keeps
all names, so a `withName` used in the same example is
still generated.

The javac pass for public functions now leaves private
methods alone. With the old pass over the new translation
a private zero-argument overload acquired the public
callback's `throws IOException` and the program incorrectly
ran. The test now reports AXL100 in the private body.

Claude Code was unavailable. An independent Astra agent
reviewed the changes directly. A second private overload
with the same number of parameters could still gain the
exception through the translator. The check now declines
inference for an ambiguous group on one owner. It still
works by name, so a collision can also prevent inference
elsewhere in the file or package. The upgrade guide explains
when to give the intended overload an explicit `@Throws`.
The review also reproduced two successive `throws` keywords
when a public callback already declared a narrower exception.
The javac pass now appends to the existing clause. Astra
approved both fixes.

The example ran with private, public and varargs methods,
a pipeline, a wither and an explicit exception declaration.
Three negative cases checked the exact positions of eleven
AXL100 diagnostics, including eight directly called functions.
Gradle regenerated and verified the bootstrap. All 149
compiler tests, 112 targeted conformance cases, 29 javac
tests, 85 IntelliJ tests and the strict documentation
build passed.

## Round 203: finding the sources a program runs

A billing program had an old Java class on its classpath
that returned a tax rate of 10. The local Axolotl version
returned 20. With `package pricing // migrated from Java`
in the local file, `axl check` succeeded and `axl build`
produced 20, but `axl run` silently printed 10. Without
the JAR the run failed with AXL100. A semicolon or a line
starting with `package` inside a block comment could also
select the wrong source tree.

The CLI and the language server now share a small header
reader using the Axolotl lexer. The CLI reads a stream up
to the first token following the name. A missing or incomplete
declaration leaves the file for the normal compiler diagnostics.
The reader handles comments, backticks and a leading byte order
mark. The rule for excluding other source trees is unchanged.
The separate heuristic for a note about errors in unrelated
Java sources is unchanged too.

We compared both paths with the compiler parser for 210 valid
headers, including a long block comment. They all agreed.
Five absent or incomplete declarations returned no package.
A separate CLI test checks malformed UTF-8. A vendored copy
is still excluded and named by `--verbose`.

Claude Code was unavailable. An independent Astra agent
reviewed the implementation and the four focused tests
directly and found no blocking issue.

The final run from a subdirectory in a path with a space
printed 20 with the old JAR and without it. All eight results
matched a build from the project root, including both
additional package variants. Gradle verified the bootstrap.
All 188 CLI tests, 304 language server tests, 149 compiler
tests and the strict documentation build passed.

## Round 204: following method references through a rename

A billing program added a local tax of 20 to a total of 120
read through `invoice::total`. Renaming the local from
`total` to `net` changed the method reference too. The
program still built and printed 120. Renaming the field
itself left the old reference behind and failed with AXL100.

The language server now uses the method javac selected for
the functional interface. References have their own entries
in the call index, separate from calls with no arguments.
Definitions, hovers and renames follow fields, withers,
overloads and top-level functions. An unresolved reference
can prevent a rename of its possible target.

Claude Code was unavailable. An independent Astra agent
reviewed the changes and tests directly. We reproduced four
findings. A line break after `::` and a closing parenthesis
on the next line could each shift a reference to the next
receiver. The index now matches occurrences by source order
and checks the mapped lines. An interface's private holder
now leads back to its file. Finally, two declarations on
one line can change order in Java. When their targets cannot
be distinguished the server refuses the edit. Astra approved
the fifth revision.

We applied the edits returned over the protocol and ran the
programs. Both billing renames preserved 140. Six separate
field renames across the two multiline examples preserved
6. Renaming `Config.decorate` updated the declaration, call
and reference and preserved the output. Both ambiguous edits
on one line were refused. All 313 language server tests
passed, including 27 refactoring tests. The strict
documentation build passed.

## Round 205: keeping the element type of an empty branch

The compiler itself needed an explicit `List<Callee>` on a
local that chose between a previous conditional and
`List.of()`. In a task list the same pattern gave AXL100
when returning the chosen list or reading a task's name in
a loop. Passing a function call directly worked. An example
using regions and prices reproduced five more errors with
sets, maps, streams and `Collections.emptyList()`.

The generator remembers matching written types of both
branches within the current block. An empty JDK factory can
use this type as a target, including when the first choice
is inline. The intermediate local keeps Java's `var`.
Incompatible element types, generic functions, a local
named `List` and explicit factory arguments retain the
previous inference. A mutable local that needs unrelated
element types can declare `List<*>`.

Claude Code was unavailable. A direct Astra review found
that a local declared in a `when` arm could lend its type
to a field after the arm. That program originally printed
3 but failed with AXL100 on the first patch. Restoring the
written types alongside inferred choices fixed the scope
and the program again printed 3. Astra approved the revision.

All 154 selected conformance cases passed. The unsafe
nullable element read still gives AXL102. Gradle updated
and verified the bootstrap, and all 149 compiler tests
passed. We removed the annotation on `callees` in a copy
of the compiler and built it again. All 27 generated Java
files matched the checked bootstrap byte for byte.
The 29 selected javac tests, 85 IntelliJ tests and strict
documentation build passed.

## Round 206: nulls in JDK factories and optional values

A preferences reader mapped two settings to `Optional::of`.
A missing signature threw at run time. We reproduced five
crashes from stream elements in both checking modes. A Java
box that stored null in its own `ofNullable` failed too.
Conversely, a nullable nickname mapped through `Optional`
and followed by `orElse("anonymous")` gave a spurious
AXL102.

The checker follows the JDK factories through method
references, including the collection or map passed to a
`copyOf` reference. That check covers the argument itself.
It does not inspect nested elements of a copy. A null
returned by the mapper of an optional now means absence.
A list inside it retains its element qualifiers. The
`ofNullable` rule applies to Java Optional and Stream.

Claude Code was unavailable. A direct Astra review found
that a Java callback with eleven arguments passed the last
one to `List::of` unchecked. We reproduced a null pointer
exception there. Every expanded parameter now uses the
factory's varargs slot. The review also prompted a test of
an interface extending List with its own static `of`. The
old check rejected its legal null input. Direct calls,
references and immutable collection queries now agree on
the declaring class. Astra approved the third revision.

With a nullable parameter written on an Axolotl callback
interface, NullAway 0.14.2 can also fail in
`checkParamOverriding` on a varargs reference. This happened
before the change and reproduces in plain Java with two
parameters. We kept the checks enabled. Both factory
references now give AXL102 even in that case.

The six new conformance cases passed in both modes, as did
45 selected cases in the default mode. The CLI rejected
all six crashing examples in each mode. The safe programs
kept both settings and returned 9 for the length of the
fallback nickname. The user-defined factory accepted null
and its list reported that it contained null.
All 189 tests of the javac module outside the conformance
suite passed, as did the strict documentation build.

The separate full check at round 204 (`64fe7ada`) finished
with 5,994 Gradle tests passed, 76 skipped in the ports
and no failures. Maven passed 27 tests, 14 Invoker builds
and the project generated from the archetype.

## Round 207: argument labels on overloaded calls

A Java record held a subtotal of 100 and tax of 20. The
caller used the argument names of another constructor.
After a discount of 5, the net amount came out as 15.
The compiler now checks the names against the constructor
javac selected and points to the first wrong label with
AXL001. With the values in the right order, the result
was 95.

Only calls that need overload resolution or can inherit an
overload require this extra check. The argument positions
are tracked in memory through record accessor completion.
The check needs source for the selected declaration. It
skips inherited methods available only as class files.

Claude Code was unavailable. A direct Astra review raised
two cases where javac could see a different declaration.
An Axolotl interface example already failed with AXL017,
but the Java superclass example reproduced the bug on
both an implicit and an explicit receiver. Both now give
AXL001. Gradle supplies generated sources for main code
used in tests and for dependencies on other projects.
Astra approved the second revision and recommended
documenting the limit for binary dependencies.

All 71 selected conformance cases and 149 compiler tests
passed. The bootstrap matched. A Gradle TestKit case
checked both source paths, including parameter renames
that preserved the Java signatures. The CLI rejected both
bad builds on the same working tree and left no stale
Java or line map for the caller. The two correct builds
produced byte-identical Java and line maps. The strict
documentation build passed.

## Round 208: local 0.4.0 release

This is the minor release described in the upgrade guide.
It enables strict null checks by default and makes reference
identity explicit. The release uses the compatibility policy
for 0.x. We made no tag, publication or claim of 1.0
stability.

Before the change in build version, all eight retained
application audits passed. They checked 145 sensor readings,
gzip, 3,782 route distances, 340 HTTP replies, 640 commands
in H2 2.4.240, 27 child JVMs, 35 ZIP archives and 75 download
jobs. The typed callback audit ran 212 inputs in each mode.

The baseline for 0.3.0 was source commit
`e8a8454ae951fb5b17f5260004eaf1e3ae1a55ed`. This establishes
no identity for a published binary. We kept the client
bytecode unchanged and replaced the runtime. All 84 checks
passed with identical output. The observed public member
descriptors of 14 legacy classes remained available.
We repeated the application, callback and compatibility
audits with the CLI and runtime extracted from the
0.4.0 ZIP. All three audits passed again.

The pre-release corpus at `6a2f183f` passed 203 tests in all
nine applications. These include Spring Boot 3 and 4, gRPC,
Micronaut, Quarkus, picocli and Javalin. Across seven library
ports, 3,937 tests passed and 76 were skipped.

The CLI reported `axl 0.4.0` and ran an example using
`java.beans` from the ZIP and the Linux image. We checked
both bundled Maven repositories. In an isolated home,
`axl setup` installed 26 files from the ZIP. We ran
`install.sh` from the Linux archive in a fresh home and
verified the launcher and seven installed libraries and
plugins. We inspected package metadata, ownership and read
permissions in the amd64 Debian package and ran its extracted
launcher. We did not perform a system installation.

The editor archives passed integrity and version checks,
including the versions inside their server JARs. Packaging
the VS Code extension updated the license in the npm lockfile
to match its manifest. No dependency versions, integrity
values or sources changed. A repeated offline npm install
left the lockfile unchanged. The version guard passed
without a tag. The five guide tests passed. The generator
produced six five-page PDFs in English and Russian. We did
not build the Windows and macOS installers here.

The full Gradle check on Java 21 for 0.4.0 passed 6,008
tests, including the library ports above. The same 76 port
tests were skipped. The bootstrap matched the compiler
translation. Maven passed 27 tests, 14 Invoker projects and
the project generated by the archetype. Against the repository
installed by the ZIP, the multi-module Gradle sample passed
five tests and ran, and the Maven sample passed three tests
and built its JAR.

Claude Code was unavailable. A direct Astra advisor reviewed
the release patch, version alignment, upgrade instructions
and test evidence and approved the local release. The full
check completed successfully after that review. The strict
documentation build passed.

## Round 209: releasing dependency JARs and stopping Quarkus on Windows

The Windows check for the 0.4.0 draft reported 49 failures in
the javac module, a workspace teardown error and a timeout
waiting for Quarkus. We stopped the run after 69 minutes.
Earlier Windows jobs had reached the six-hour limit.
A focused run at the original sources reproduced five
failures, including a locked library JAR and a backslash
in the file name of a NoSuchFileException.

With JDK 21 on Linux, parsing and analyzing a stub against
a JAR left one descriptor for the JAR open after closing
the file manager. The compiler discovers plugins even
with `-proc:none`. An explicit empty processor path on
analysis tasks released the last descriptor. A regression
test supplies a dependency with a missing plugin provider.
The probe now infers the local type without loading that
provider. Normal compilation still has its processor path.

The small JUnit engine in the conformance fixture now prints
the missing path with portable separators. The Quarkus test
marks its dev JVM with a random property and uses the JDK's
`jps` to find it. Windows did not supply the command line to
ProcessHandle. Running the test on Windows confirmed that
the original and edited responses both arrived and the
build terminated.

The focused Windows run 50665014494 passed 20 tests. On
Linux, 15 selected tests passed, as did the four type probe
tests and bootstrap verification. We then changed the
Quarkus test to read the process list through a pipe, report
an unsuccessful stop and detect an early build exit. The
updated reload and termination test passed locally. A
separate attempt with an unconfigured TestKit home could
not resolve the Quarkus plugin. The successful run used
the same repository settings as the full build.

Claude Code was unavailable. Direct Astra review approved
the Windows trial and suggested reporting a failed request
to stop the test JVM.
Astra approved the revised implementation. The strict
documentation build passed. The full Windows run for the
final test harness follows this commit.
