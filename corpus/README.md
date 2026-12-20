# Corpus

Axolotl code written while trying the language on real libraries and applications, kept as a regression corpus: about
29,000 lines in 316 `.axl` files. Each project builds against the compiler, the libraries and the Gradle plugin of this
checkout, and its tests must pass.

## Ports of Java libraries

Each port replaces the central classes of a library with Axolotl and runs the library's own tests. The README of each
port lists what stays in Java, which upstream tests are adapted or excluded, and why; `upstream-tests.diff` holds the
test changes, to apply with `patch -p1` to the upstream tests of the commit.

| Directory | Upstream | Commit | License | Tests |
|---|---|---|---|---|
| [`ports/commons-cli`](ports/commons-cli/README.md) | [apache/commons-cli](https://github.com/apache/commons-cli) | `03ff1171` | Apache-2.0 | 927 pass, 61 skipped upstream |
| [`ports/java-diff-utils`](ports/java-diff-utils/README.md) | [java-diff-utils/java-diff-utils](https://github.com/java-diff-utils/java-diff-utils) | `07a37462` | Apache-2.0 | 164 pass, 3 skipped upstream |
| [`ports/commons-csv`](ports/commons-csv/README.md) | [apache/commons-csv](https://github.com/apache/commons-csv) | `b217f58f` | Apache-2.0 | 972 pass, 11 skipped upstream |
| [`ports/minimal-json`](ports/minimal-json/README.md) | [ralfstx/minimal-json](https://github.com/ralfstx/minimal-json) | `c091e698` | MIT | 454 pass |
| [`ports/jsemver`](ports/jsemver/README.md) | [zafarkhaja/jsemver](https://github.com/zafarkhaja/jsemver) | `75b5abe9` | MIT | 323 pass |
| [`ports/javapoet`](ports/javapoet/README.md) | [square/javapoet](https://github.com/square/javapoet) | `b9017a95` | Apache-2.0 | 387 pass, 1 skipped upstream |
| [`ports/java-jwt`](ports/java-jwt/README.md) | [auth0/java-jwt](https://github.com/auth0/java-jwt) | `1d589a4c` | MIT | 710 pass |

## Applications and programs

| Directory | What | Tests |
|---|---|---|
| [`apps/spring-boot3-bookshelf`](apps/spring-boot3-bookshelf/README.md) | REST service, Spring Boot 3.5, JDBC | 47 |
| [`apps/spring-boot4-bookshelf`](apps/spring-boot4-bookshelf/README.md) | the same on Spring Boot 4.1, Spring Data JDBC | 55 |
| [`apps/picocli-ledger`](apps/picocli-ledger/README.md) | command-line tool, picocli and Jackson | 18 |
| [`apps/micronaut-inventory`](apps/micronaut-inventory/README.md) | REST service, Micronaut 4.10, Micronaut Data | 20 |
| [`apps/javalin-tasks`](apps/javalin-tasks/README.md) | REST service, Javalin 6 and JDBI 3 | 26 |
| [`apps/quarkus-shop`](apps/quarkus-shop/README.md) | REST service, Quarkus 3.40, Panache | 10 |
| [`apps/grpc-library`](apps/grpc-library/README.md) | gRPC service, grpc-java and protobuf | 12 |
| [`apps/newcomer`](apps/newcomer/README.md) | three small programs written from the docs alone | 6, and 2 runs |
| [`apps/kotlin-dev`](apps/kotlin-dev/README.md) | three small programs written with Kotlin habits | 9, and 4 runs |

A run starts a program with fixed arguments or input and compares what it prints with a file next to it.

## Building

The ports are the subprojects of one Gradle build, `ports/settings.gradle.kts`; each application is a separate build.
They take the Gradle plugin `org.axl.lang` and the `org.axl` libraries only from `build/test-repo`, where the root
build publishes them for the functional tests of the plugin, in the version given by the property `axlVersion`.

- `./gradlew check` includes `:corpus:ports`, which publishes the artifacts and builds and tests the ports (about
  2 minutes when everything is rebuilt, a few seconds when nothing changed).
- `./gradlew corpus` builds and tests the ports and every application, one build at a time (about 12 minutes; the
  applications download Spring Boot, Micronaut, Quarkus, gRPC and their dependencies on the first run).
  `./gradlew :corpus:app-<directory>` builds one application, for example `:corpus:app-quarkus-shop`.
- With `--offline`, the nested builds are offline too; this works once one run has filled the Gradle cache.
- Once the artifacts are published, a build also runs directly, for example
  `./gradlew -p corpus/ports -PaxlVersion=0.4.0 :jsemver:test` or
  `./gradlew -p corpus/apps/quarkus-shop -PaxlVersion=0.4.0 build`, with the version of the root build.
- `./gradlew :corpus:clean` deletes the build directories of the corpus.

## Changing the corpus

The sources are the code as it was written, with the edits that later compilers asked for. When a compiler change
breaks a project, fix the compiler, or edit the code as a user would and say so in the project's README. A test that
cannot pass stays excluded in the project's `build.gradle.kts`, with the reason next to it and in the README.
