# Gradle plugin `org.axl.lang`

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        mavenLocal()          // until the plugin is published
        gradlePluginPortal()
    }
}
// The plugin adds the runtime, the javac plugin, Error Prone and NullAway as dependencies.
dependencyResolutionManagement {
    repositories {
        mavenLocal()
        mavenCentral()
    }
}

// build.gradle.kts
plugins {
    java
    id("org.axl.lang") version "0.3.0"
}
```

Put `.axl` files in `src/main/axl` and `src/test/axl`, next to `src/main/java`.

To take Axolotl from another Maven repository than `mavenLocal()`, such as a company repository or a directory, name it
in both blocks, for the plugin and for the libraries the plugin adds:

```kotlin
pluginManagement {
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri("https://repo.example.com/axolotl") } }
            filter { includeGroup("org.axl"); includeGroup("org.axl.lang") }
        }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri("https://repo.example.com/axolotl") } }
            filter { includeGroup("org.axl") }
        }
        mavenCentral()
    }
}
```
Gradle 8.5 or newer and Java 21 are required; the configuration cache is supported.

## What the plugin does

- Adds an `axl` source directory set to every source set (`sourceSets.main.axl`).
- Registers `generateAxl`, `generateTestAxl`, ... which translate `.axl` files into
  `build/generated/axl/<sourceSet>` (`.java` plus `.axlmap`). The task is cacheable and
  incremental. A change or removal in the Axolotl sources triggers translation of the affected
  package and any file with inferred top-level types or argument labels. A change of package in a
  source file affects both the previous package and the new one. This keeps the list of permitted
  implementations of a sealed interface up to date. Labels must still match
  the parameters in order, even if a call is in another package. The task reads the remaining
  files without rewriting them and deletes the outputs of removed files. A change of the Java
  sources, an option or a jar of the classpath translates every file again. So does a change in the
  declarations, annotations or parameter names of a class in a class directory of the classpath, such as the
  main classes for `test` or the classes of another project, or a class that is added or removed; a change
  only in the code of such a class does not. The task keeps a digest of those classes in
  `.axl-classpath-api` next to its output. The Gradle daemon keeps the parses of the files and what the
  translation read of the classpath and the Java sources between builds; they are read again when a jar or
  Java source changes, or a class changes its declarations. Each generated `.java` ends with a `// axlmap`
  line, a hash of its line map, so a change that only moves code to other `.axl` lines compiles the file
  again and its classes get the new lines.
- A source set reads the declarations of the `.axl` files of the source sets and projects it compiles
  against, as `test` does of `main`: a test can take apart a data class of the main sources or implement
  their interfaces, and is translated again when they change.
- Lets the forked compiler keep Error Prone, NullAway and AxlDiagnostics loaded between compilations
  (javac option `-XDaxl.sharedPlugins`). Gradle's compiler daemon would otherwise load and warm them up
  again for every compile task. They are kept while the jars of the processor path keep their sizes and
  times, at most four paths at a time. This changes neither the classes nor the messages and is not a
  task input. Not on Windows, where a jar kept open could not be replaced.
- Adds the generated directory to the Java sources, so `compileJava` compiles `.axl` and
  `.java` code together and both see each other. The classpath and the Java sources are inputs
  of the task only for the types of top-level values that call into them.
- Adds `org.axl:axl-runtime` to the `implementation` configuration of every source set (`api` too
  with `java-library`). In a multi-project build every project depends on the same artifact.
- Source sets other than `main`, such as `test`, custom source sets and JVM test suites, get the same
  `axl` directory (`src/<name>/axl`), a `generate<Name>Axl` task, the runtime and, with `smap`,
  `org.axl:axl-smap` in `runtimeOnly`, which rewrites stack traces of tests against classes built
  by older versions.
- Passes `-parameters` to every `JavaCompile`, as `axl build` does, so frameworks such as Jackson's
  ParameterNamesModule see the parameter names of constructors.
- With the `io.quarkus` plugin, passes the options of `generateAxl` (`strictNull`, `trustedPackages`, `allOpen`,
  `inlineElvis`, `paramChecks`) to `quarkusDev` as the compiler options named `axl`, which the `org.axl:axl-quarkus`
  extension reads in dev mode (see [Quarkus](frameworks.md#quarkus)).
- Applies `net.ltgt.errorprone` and turns on NullAway in JSpecify mode for every `JavaCompile`.
- Reports errors of `compileJava` in generated files at their `.axl` file and line.
- Rewrites compiled classes to report the `.axl` file and lines in every stack trace, and adds a
  JSR-45 SMAP for debuggers (see [debugging](debugging.md)).
- Registers `axlLspConfig`, which writes `build/axl/axl.json` for [the language server](lsp.md):
  a module for every source set, with its `.axl` and Java source directories, its compile
  classpath, `strictNull`, `trustedPackages` and `allOpen`. A source set that compiles against another, as `test` does against
  `main`, or against another project of the build, also gets that one's `.axl` directories, so the
  editor sees their edits before a build, and its Java directories as `javaSourcepath`, read where
  newer than its classes but compiled only by its own build. It is not part of the build; run it
  once and again when dependencies change.

- `strictNull` (on by default) and `trustedPackages` are defaults for every source set. A source set's generate task carries its own,
  which its compile task and axl.json follow:
  `tasks.named<org.axl.gradle.GenerateAxlTask>("generateTestAxl") { strictNull = false }`.

## Configuration

```kotlin
axl {
    addRuntime = true    // add org.axl:axl-runtime to implementation of every source set
    nullAway = true      // Error Prone + NullAway on compileJava
    checkJava = false    // Error Prone + NullAway on hand-written Java too; by default only on the Java translated from .axl
    javaRelease = 21     // --release, unless the task sets its own
    inlineElvis = false  // expand statement-level ?: without a lambda
    paramChecks = true   // check non-null parameters of public functions and constructors on entry; false leaves the checks out
    allOpen = listOf()   // annotations, besides Spring's and Micronaut's, whose classes stay open to framework subclasses, and classes to leave open
    trustedPackages = listOf()   // packages strict null mode trusts, such as "com.fasterxml.jackson"
    smap = true          // classes report .axl files and lines (stack traces, debuggers); false keeps the Java lines
    strictNull = true    // values from unannotated Java code may be null until checked; false trusts them, as NullAway does
}
```

By default the plugin passes Error Prone `-XepExcludedPaths` for everything outside `build/generated/axl/<sourceSet>`, so the
module's own Java keeps the warnings of plain javac. An `excludedPaths` set in `options.errorprone` replaces it.

## How errors reach the `.axl` file

The plugin adds `org.axl:axl-compiler-javac` to the annotation processor path and passes
`-Xplugin:AxlDiagnostics` to javac. That javac plugin intercepts every diagnostic in a
generated file, looks up the `.axlmap` next to it and reports the same message at the `.axl`
file and line instead, so Gradle, IDEs and CI logs all point to the `.axl` source:

```
/work/app/src/main/axl/app/Main.axl:7: error: value `missing` may be null: use `?.`, `?:` or check `if (missing != null)`
    println(missing.length())
    ^
```

Intercepting the task output was rejected: it does not work with the configuration cache
and does not reach IDEs, which read diagnostics from javac directly. The javac plugin uses
compiler internals, so `compileJava` runs in a forked JVM with the needed `--add-exports`;
Error Prone needs the same.
