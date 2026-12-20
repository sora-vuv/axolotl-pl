# Reproducible application and runtime audits

These are focused development audits, separate from the full Gradle check and
application corpus. They retain the applications and verification code behind
rounds 60, 61, 64, 68, 70, 71, 76, 78, 82, 104, 116, 126, 130 and 133. Results and limits are summarized in
[the audit record](../docs/audits.md).

Use Python 3.10+ without `-O`, a JDK 21 and an installed CLI built from the
checkout being tested. No extra Python packages are required. All output paths
below are relative to the repository root; each must be a **new directory**.
The scripts refuse to overwrite existing evidence. They do not edit repository
sources, fetch Git history or publish artifacts. The application runner uses normal
strict checks; the callback audit explicitly compares default and supplemental
checking, keeping strict null mode enabled in both.

## Statistics, gzip, shortest paths and HTTP (rounds 60–61, 68, 70)

```sh
./gradlew :axl-cli:installDist
python3 audits/run.py --jdk "$JAVA_HOME" \
  --cli-home axl-cli/build/install/axl --output-dir build/audits/applications
```

The script builds all four retained Axolotl applications with normal strict checks,
generates deterministic fixtures, and runs their compiled classes. Sensor
statistics are compared with Python's independent statistics implementation;
gzip length/CRC32 are compared with `zlib`. Route distances use an independent
Bellman–Ford oracle with unbounded Python integers: 52 deterministic graphs,
101 source queries and 3,782 node distances, including zero-weight edges,
cycles, disconnected nodes, duplicate edges and totals beyond 32 bits.
The HTTP counter service binds an ephemeral port on `127.0.0.1` and uses JDK
virtual threads. An independent Python HTTP client checks 340 responses,
including 160 racing increments of one counter and the independent lifecycles
of 32 keys. It checks status, UTF-8 bodies, content length, method restrictions,
virtual-thread headers and clean shutdown. It contacts only the local service;
startup, requests and shutdown have timeouts, and a failed audit stops its server.
This is an HTTP correctness audit, not a throughput or production-hardening test.
Logs, generated Java, fixtures and
commands, source/class/jar hashes and JDK identity remain in the output directory.
A failed assertion or subprocess
stops the audit with a nonzero exit code. The expected text uses Unix newlines;
the application audit has been validated on Linux, not Windows.

## Optional JDBC transactions (round 71)

Add the H2 2.4.240 jar to replay the ledger audit alongside the four applications:

```sh
python3 audits/run.py --jdk "$JAVA_HOME" \
  --cli-home axl-cli/build/install/axl --jdbc-jar /path/to/h2-2.4.240.jar \
  --output-dir build/audits/applications-with-jdbc
```

The runner does not download the driver. The ledger uses standard JDBC with an
in-memory H2 database. A Python integer model predicts 640 commands, including
300 seeded transfers and 317 balance queries. Cases cover SQL NULL, empty and
Unicode memos, duplicate keys, negative balances, invalid amounts, missing
recipients, self-transfers and rollback after a debit when the credit fails.
Balances above 32 bits and credit overflow at the signed 64-bit limit are checked.
The fixture, expected output, actual output and driver hash are retained.
This checks one driver and sequential transactions, not concurrent isolation,
savepoints, database failover or connection pooling.

## Optional child-process lifecycle audit (round 76)

On POSIX systems, add `--processes` to include the process runner:

```sh
python3 audits/run.py --jdk "$JAVA_HOME" \
  --cli-home axl-cli/build/install/axl --processes \
  --output-dir build/audits/applications-with-processes
```

It compiles a small Java worker with the supplied JDK and launches it from an
Axolotl runner, with at most four children concurrently. Three batches of 16 jobs
check binary stdout/stderr and CRC32, nonzero exit, UTF-8 stdin and arguments,
paths with spaces/Unicode, failed startup, malformed jobs and timeouts while
stdin is blocked. All 27 children must terminate; each parent runs in its own
POSIX session, whose process group must be gone before cleanup. The verifier
kills only that isolated group if the run fails or exceeds its timeout.

Together with `--jdbc-jar`, this runs the six audits described above. It is validated
on Linux and requires POSIX process groups for cleanup and liveness checks.
It does not check arbitrary shell commands, pipelines, descendant process trees
or partially written output after a timeout. Child source/classes, their hashes,
commands, reports and expected byte counts/CRC32 remain in the evidence directory.

## Optional bounded ZIP inspection (round 78)

Add `--archives` to include the ZIP inspector:

```sh
python3 audits/run.py --jdk "$JAVA_HOME" \
  --cli-home axl-cli/build/install/axl --archives \
  --output-dir build/audits/applications-with-archives
```

The inspector reads stored/deflated entries without extracting files. It caps
entry count at 128, each uncompressed entry at 1 MiB and the uncompressed total
at 2 MiB, checking actual bytes as well as metadata. A portable lexical name
policy rejects absolute paths, backslashes, colons, dot segments, repeated
slashes and control characters. Exact duplicate names are rejected. Reports
sort names in Java String order and encode their UTF-8 bytes as Base64.

Python checks 16 valid archives (192 entries), including empty archives/files,
UTF-8 names, stored/deflated payloads and all three limit boundaries. Nineteen
invalid archives cover names, duplicates, size/count overflow, malformed/truncated
ZIP data, an altered central-directory CRC and a false small size that must not
bypass the actual byte limit. Missing files and usage are also checked. Lengths
and CRC32 are computed from fixture bytes independently of ZIP metadata. Errors
produce one error report, with no partial entry listing.

Combine `--archives`, `--jdbc-jar` and `--processes` to replay the seven audits above. This checks bounded inspection using JDK ZipFile, not an extractor,
filesystem containment/symlink handling, encryption, every ZIP feature or all
possible archive corruptions.

## Optional bounded HTTP downloads (round 82)

Add `--downloads` for a JDK HTTP client and an independent loopback Python server:

```sh
python3 audits/run.py --jdk "$JAVA_HOME" \
  --cli-home axl-cli/build/install/axl --downloads \
  --output-dir build/audits/applications-with-downloads
```

Three 25-job batches check source-order results, four parallel request workers,
virtual-thread body readers, empty/binary/UTF-8 bodies, HEAD, a one-hop redirect,
404 bodies, chunked transfer, raw gzip bytes, a 1 MiB byte boundary/overflow,
truncated content, refused connections, invalid jobs/URIs and separate header
and body-read timeouts. A four-party server barrier demonstrates concurrency.
Python predicts body lengths/CRC32 from its own fixture bytes, and checks that
all server-side client connections close after each batch. Logs, requests and
expected reports are retained.

The job format is `METHOD|timeoutMillis|URL` (`GET`/`HEAD`, 100–10,000 ms).
The request timeout covers waiting for headers; body reading runs with its own
same-sized budget and closes the stream on timeout to release the reader. The
byte cap applies to raw body bytes after transfer decoding; gzip is not
inflated. The fixture server binds only `127.0.0.1` and shuts down in cleanup.
This is an HTTP/1.1 correctness/lifecycle audit, not a benchmark or coverage of
TLS, HTTP/2, authentication, arbitrary redirects or every network failure.

Combine `--downloads`, `--archives`, `--jdbc-jar` and `--processes` to replay all
eight retained applications.

## Replacing a runtime beneath a precompiled client (round 64)

```sh
./gradlew :axl-runtime:jar
python3 audits/runtime-compat/verify.py --repo . --jdk "$JAVA_HOME" \
  --jspecify /path/to/jspecify-1.0.1.jar \
  --runtime axl-runtime/build/libs/axl-runtime-0.4.0.jar \
  --output-dir build/audits/runtime-compat
```

Use the actual current runtime version in the jar path after a version bump.
JSpecify is the ordinary runtime dependency already resolved by Gradle, usually
under `~/.gradle/caches/modules-2/files-2.1/org.jspecify/jspecify/`.
The Git object `e8a8454ae951fb5b17f5260004eaf1e3ae1a55ed` must exist locally
(a shallow clone may lack it). This is the **release-preparation source commit**
for 0.3.0, not a verified published tag or artifact.

The harness extracts that commit's runtime sources, compiles them, compiles the
legacy Java client against only those classes and JSpecify, and runs the same
client bytecode against each runtime. The current execution excludes old runtime
classes; the client checks every top-level runtime class's actual CodeSource.
Client hashes and output must stay identical. The harness also compares public
member names, descriptors and static status using `javap` for all old classes.
It retains logs, source/class hashes, classpaths and jar metadata in
`evidence.json`. It has no dependency on the old compiler or a network service.

This is a linkage and selected-behavior check, not a complete ABI verifier or
proof of every historical compiler output. Generic/annotation metadata,
reflection, serialization, module resolution and Java/Kotlin source compatibility
need separate checks. Deprecated Result delegates remain until at least 0.5.


## Explicit asynchronous Result callbacks (round 104)

```sh
python3 audits/callbacks.py --jdk "$JAVA_HOME" \
  --cli-home axl-cli/build/install/axl \
  --output-dir build/audits/typed-callbacks
```

This builds the retained `explicit_result_callbacks` conformance application in
default mode and with `--no-null-checks` (supplemental checking alone). Each mode
runs four deterministic batches with 212 inputs, using explicit generic arguments
on CompletableFuture factories, thenApply, thenCompose and handle. Python's
unbounded integers and ASCII parse rules predict each ordered result, signed Int
parse/multiply overflow, and exact counts of workers, transforms, flattening and
exception recovery. Domain Err propagation must skip later transform work.

A separate pair of controlled futures completes second before first while
retaining first/second result order, without timing assertions. handle checks a
normal value, a nullable completion and an exceptional completion. All batch
workers must be virtual threads, and their executor is closed. Commands, JDK
identity, source/CLI hashes, expected output and actual logs stay in the output
directory. This checks the listed callback paths and input corpus, not arbitrary
async scheduling, cancellation, timeouts or a complete replacement for NullAway.

## Direct Java callback consumers (round 116)

```sh
python3 audits/direct_callbacks.py --jdk "$JAVA_HOME" \
  --cli-home axl-cli/build/install/axl \
  --output-dir build/audits/direct-callbacks
```

Use a full JDK 21 or newer, an installed CLI containing its ordinary JSpecify
jar, and a new output directory. No Gradle invocation or network service is
required. The retained Java fixtures declare closed/dependent generic callback
bounds over String and nullable/non-null array inputs. Their Java consumers
invoke the callback with null. Unchecked fixture casts isolate the declaration
contracts; the exercised instantiations use Function, not arbitrary subclasses.

Seven cases produce 28 independent source/JAR and default/supplemental builds.
All sixteen strict callbacks must be rejected with only AXL102/AXL104 errors.
All six currently supported nullable-array cells must compile and execute with
exact `safe` output. Six conservative positives (binary/supplemental arrays and
the dependent String case) may either reject with those nullness diagnostics or
compile and execute safely. Thus future valid acceptance is permitted without
turning a setup failure, unrelated diagnostic or runtime failure into a pass.
Every accepted cell is executed, including newly accepted conservative cases.

The script compiles an actual annotated JAR separately from source-mode inputs,
retains javap metadata, and records setup/JAR/CLI/wrapper/runtime command results
and logs in `evidence.json`. It hashes fixtures, generated classes, the JAR and
all installed CLI files, and compares their hashes before and after the
run. A deliberately invalid callback can never pass merely because it compiles.
On round 115 the summary is 28 builds, 16 strict rejections, 6 successful safe
executions and 6 conservative rejections. This is a selected generic-bound
interop audit, not a replacement for NullAway or an exhaustive callback proof.

## Wildcard callback bounds (round 126)

```sh
python3 audits/wildcard_callbacks.py --jdk "$JAVA_HOME" \
  --cli-home axl-cli/build/install/axl \
  --output-dir build/audits/wildcard-callbacks
```

This audit distinguishes a nullable wildcard upper bound from a nullable exact
result type and a misplaced annotation on the wildcard itself. Under
[JSpecify 1.0](https://jspecify.dev/docs/spec/#recognized-locations-for-type-use-annotations),
annotations on wildcard bounds are recognized; annotations on `?` have no
meaning. The Java fixtures use unchecked casts to isolate those declarations.
Safe executions check the specific inferred F, not the soundness of a factory
for all possible F. A nullable upper bound permits a narrower non-null F.

Nine scenarios produce 36 source/JAR and default/supplemental builds. Accepted
safe controls must execute with exact output; written F must work in all four
modes. Known nullable exact results must reject at a non-null boundary. Only
the specific old input-proof diagnostic is allowed for conservative JAR
supplemental refusals, and those are counted separately from result-root
proofs. Every error line must match the permitted diagnostic category.

Two deliberately bad Java factories exercise external contract violations.
One ignores its recognized non-null upper bound through an unchecked F cast;
the other breaks the narrower F selected for that call. Admitted executions
must reproduce an NPE at the expected consumer boundary. Such an observed NPE
is recorded as `external_unchecked_contract_npe`, never as a safe execution or
a compiler fix. A successful audit therefore includes these expected runtime
failure observations; consult the separate verdict counts in `evidence.json`.

The script requires Python 3.10+, a full JDK 21 or newer, an installed CLI with
one JSpecify JAR, and a new evidence directory. It invokes no Gradle or network
services. Logs retain every command and result, exact javap annotation paths,
fixture/JAR/class/wrapper/runtime artifacts and source/runner/33-file CLI hashes.
Processes have timeouts; setup errors, unrelated diagnostics, unexpected output
or changed inputs fail the audit. This is a selected interop boundary audit,
not an exhaustive null-safety test or a general JSpecify conformance claim.

## Java field contracts (round 130)

```sh
python3 audits/field_contracts.py --jdk "$JAVA_HOME" \
  --cli-home axl-cli/build/install/axl \
  --output-dir build/audits/field-contracts
```

Twenty-six scenarios produce 104 source/JAR and default/supplemental builds.
Scalar non-null reads include a nullable actual type argument, an inferred
alias, a NullMarked owner and Comparable<Self>; one-dimensional primitive
arrays have a separate positive control. Non-null stores reject null or a
nullable RHS for static, generic, marked, reference-array, List and callback
fields. Nullable, unknown and conflicting Nullable/NonNull fields keep their
permitted null stores. Nullable roots and direct nullable List/callback results
must reject. Unknown-root reads reject only in JAR mode; own Java source uses
the language's existing source trust policy.

Four compound positive scenarios retain conservative JAR supplemental checking:
reference-array length, List size, callback toString and size on a nongeneric
subclass of ArrayList. Each may reject only with the specific AXL104 Java-root
provenance diagnostic or compile and execute with exact `safe` output. Other
safe cells must compile. Every accepted build executes, including a newly
accepted conservative control. A strict negative that compiles always fails the
audit. Runtime exceptions are failures; this runner has no expected-NPE policy.

The standalone script requires Python 3.10+, a full JDK 21 or newer, one
JSpecify JAR in the installed CLI and a new output directory. It needs no
Gradle or network service. It creates an actual annotated JAR, verifies exact
per-field FIELD annotation paths (root, ARRAY and TYPE_ARGUMENT), and retains
commands, logs and fixture/JAR/class hashes. Runner, fixture and complete CLI
hashes must stay unchanged during execution. Processes have timeouts; every
error line must match its case's nullness category and subject. Unrelated
errors, compiler crashes, setup failures and unexpected runtime output fail.
This selected boundary audit does not cover all nested field contracts or
establish equivalence between the supplemental checker and NullAway.

## Array-field stores and runtime identities (rounds 133, 138, 140–142)

```sh
python3 audits/array_stores.py --jdk "$JAVA_HOME" \
  --cli-home axl-cli/build/install/axl \
  --output-dir build/audits/array-stores
```

142 scenarios produce 568 source/JAR and default/supplemental builds.
The original twenty-six scenarios remain intact. Thirty-two retain
runtime identity provenance from round 137, including qualified/unqualified
`Nulls.box`, `Nulls.typed(...).value()` and `Nulls.inferred(...).value()` with
unknown, explicitly non-null and explicitly nullable source elements.
Twenty-six more retain round 139's stable Typed/Inferred wrapper aliases,
including both spellings and the same four element-contract categories.
Forty-eight root-assertion scenarios cross Typed/Inferred, `!!`, `Nulls.sure`
and `Objects.requireNonNull`, receiver/initializer positions and those same
four categories. Ten further controls retain stacked assertions, resulting
array aliases, the two-argument Objects message overload, safe reassignment,
Present and foreign/same-package sanitizers.
Negative assignments require the specific AXL102 array-field write diagnostic;
root-null writes have their separate field-root diagnostic. Marked-owner default
checking may instead emit its precise earlier NullAway array type-mismatch
message. Every error line must match the case's permitted category. Accepted
strict negatives always fail the audit, even if execution would succeed.
UNKNOWN elements instead require the exact writer-local AXL104 diagnostic for
strict external JARs; owned Java sources retain their existing acceptance.
Both null-filled and safe-content UNKNOWN arrays exercise this contract rule.
Accepted null-filled owned-source controls return `safe` after the write;
they make no claim that dereferencing their elements would be safe.

Safe controls cover nullable targets, Nullable-over-NonNull priority, generic
T[] with a nullable actual T, marked owners, target-directed array covariance,
multidimensional reference and primitive rows, and primitive annotation misuse.
Every accepted cell runs both flag values, requiring exact `safe` output twice
and empty stderr. Runtime exceptions never count as successful observations in
this runner. Added controls cover array-result aliases, parenthesized and nested
identities, target-directed depth, a nullable destination, and three sanitizers:
a foreign accessor, a foreign factory returning the actual runtime Typed record,
and an `axl.lang` box lookalike. The sanitizers produce and dereference fresh
non-null contents, checking that names/package alone do not imply identity.
Wrapper controls cover chained aliases, wrapper-to-array aliases, stable var,
parentheses and nested wrappers. A foreign factory returning the actual runtime
Typed record must remain a safe sanitizer after aliasing. Reassignment to a
known safe wrapper and a Present wrapper retain their existing paths and
execute safe element reads. The asserted-wrapper receiver instead retains
UNKNOWN evidence after round 141: its safe-content UNKNOWN input requires
the strict-JAR AXL104, while the owned-source control executes its safe element
read. Asserting the wrapper root supplies no component proof.
Foreign and `axl.lang` same-name root sanitizers return fresh safe actual
Typed/Inferred records. Their callers dereference stored contents, so package
or method names must not make them transparent root assertions.
Unknown/bare target contracts and mutable-array alias invariance
are outside this selected explicit non-null store audit.

The Python 3.10+ runner needs a full JDK 21 or newer, one JSpecify JAR in an
installed CLI and a new output directory. It invokes no Gradle or network
service. It separately compiles the annotated fixture JAR and verifies exact
per-field root/ARRAY paths, including two array levels and generic T[] signatures,
the factory's nullable actual type argument and a nested NullMarked owner.
UNKNOWN source fields must have only their root NonNull annotation, no ARRAY
annotation, and a NullUnmarked declaration owner. Fixture compilation also uses
the installed Axl runtime JAR to exercise the actual Typed record accessor.
The root sanitizers must have exact runtime-record descriptors and generic
signatures returning String[] inside Typed/Inferred; METHOD_RETURN paths must
contain exactly the record-root, type-argument array-root and ARRAY element
NonNull annotations, with no added Nullable qualifiers.
It retains commands, logs and generated artifacts with fixture/JAR/class hashes.
Runner, fixture and all CLI file hashes must remain unchanged. Timeouts, setup
failures, unrelated/unformatted diagnostics, compiler crash markers, errors
reported with exit status zero and unexpected runtime output all fail closed.
