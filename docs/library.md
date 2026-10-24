# Publishing a library

A library written in Axolotl is an ordinary Java library: Java and Kotlin projects depend on its jar and never see
the `.axl` files. This page says how to publish one, what its users need, and which changes in a later version keep
their compiled code working.

## Build and publish

The Gradle plugin works with `java-library` and `maven-publish`; publishing needs nothing specific to Axolotl:

```kotlin
plugins {
    `java-library`
    `maven-publish`
    id("org.axl.lang") version "0.3.0"
}

java {
    withSourcesJar()
    withJavadocJar()
}

tasks.jar {
    manifest.attributes("Automatic-Module-Name" to "dev.example.retry")
}

publishing {
    publications {
        create<MavenPublication>("lib") { from(components["java"]) }
    }
}
```

The jar holds the compiled classes, and the sources jar holds the `.axl` files next to the generated Java. The
Javadoc comes from the doc comments (see [Doc comments](language.md#doc-comments)), and the compiler documents what it
generates itself, such as withers. Parameter names are compiled in (`-parameters`), so Kotlin callers and Java
frameworks see them.

## What users need

- **JDK 21.** The classes are Java 21 class files. A Gradle consumer on an older JDK gets a clear variant error; a
  Maven consumer gets `UnsupportedClassVersionError` at run time. Say so in the library's README.
- **`org.axl:axl-runtime`.** The published POM and Gradle module list it with scope compile. It is a few small classes
  that depend only on JSpecify's annotations: `Result`, `Ok`, `Err`, `ErrException`, and `Nulls` and `Attempts`, which
  the generated code calls. Code compiled by an Axolotl version needs that version's runtime or a later one. Until the
  runtime is on Maven Central, users add the repository that has it.
- **Nullness.** Signatures carry JSpecify annotations and every class is `@NullMarked`. Java users with NullAway in
  JSpecify mode, or a JSpecify-aware IDE, get errors for a null where the type does not allow one. Kotlin 2.1 and
  later reads the same annotations as Kotlin types (`String` and `String?`); Kotlin 2.0 ignores them. Public
  functions and constructors also check their parameters on entry (see
  [Java code calling Axolotl](language.md#java-code-calling-axolotl)), so a null from an unchecked caller fails at
  the boundary with the parameter's name.
- **Modules.** The runtime's module name is `axl.runtime`; the library's is the `Automatic-Module-Name` it sets.

## Reading a `Result` from Java and Kotlin

`Result` is a sealed interface of the records `Ok` and `Err`. Java 21 switches over it without `default`:

```java
String text = switch (RetryPolicy.parse(spec)) {
    case Ok<RetryPolicy, String>(var policy) -> "policy " + policy;
    case Err<RetryPolicy, String>(var error) -> "bad spec: " + error;
};
```

A caller that wants a plain value uses `getOrNull()` (null for an `Err`), `orElseThrow()` (the value, or the error
thrown: an unchecked exception as it is, anything else inside an `ErrException`), `getOrElse(fallback)` or
`fold(onOk, onErr)`. In Kotlin, import `axl.lang.Result` explicitly, since `Result` alone is `kotlin.Result`. `when`
needs no `else`, `value` and `error` are properties of the records, and a constructor call, `Ok<Int, String>(1)`,
needs both type arguments.

## The Java that callers see

| Axolotl | Java | Kotlin |
|---|---|---|
| top-level `fn run` in `Retry.axl` | static method of the final class `Retry` | `Retry.run(...)` |
| `data class` | record; fields are accessors, `p.maxAttempts()` | `p.maxAttempts` |
| `val` of a class | public final field | `limiter.burst` |
| `val` of an interface | method | `o.history()` |
| `sealed interface` with data classes | sealed interface and records | `when` without `else` |
| wither `withX` | method that returns a copy | the same |
| interface with one abstract method | functional interface | SAM conversion, `Backoff { 3L }` |
| `vararg parts: String` | `String... parts` | `vararg parts` |
| `vararg items: String`, `vararg items: Int` next to each other | `String...`, `Integer...` overloads; a null array is no values | the same |
| top-level `val X: Int = 3` | `public static final int X = 3` | `Retry.X` |
| `private` type or function | not visible outside the file | the same |
| `@Throws(IOException.class) fn write(...)` | `void write(...) throws IOException` | the same; Kotlin callers need not catch it |

Without `@Throws` a function declares no checked exceptions, and a Java `catch (IOException e)` around its call does
not compile ("never thrown"); annotate the functions that throw one on purpose. Adding or removing an exception in a
later version breaks Java callers that catch it.

Everything not `private` is public API: Axolotl has no package-private level. Put a helper that two files share in a
package whose name says it is internal, such as `dev.example.retry.internal`.

## Compatible and breaking changes

A change is binary compatible when code compiled against the old version runs against the new one. The rules are
Java's, applied to the Java each declaration becomes:

| Change | Code compiled against the old version |
|---|---|
| New function, overload, class or static factory | keeps working |
| New default method of an interface | keeps working |
| New field of a data class | `NoSuchMethodError` for every call of the old constructor, unless the data class keeps it (below) |
| New implementation of a sealed interface, new enum constant | an exhaustive `switch` or `when` throws `MatchException` or `NoWhenBranchMatchedException` when it meets the new case |
| New abstract method of an interface that users implement | `AbstractMethodError`; add a method with a body instead |
| New value of a top-level constant (`val X: Int = 3`, a `String` literal) | keeps the old value, since javac copies constants into the caller |
| Function moved to another file, file renamed | `NoSuchMethodError` or `NoClassDefFoundError`: the file's name is the class's name |
| Changed parameter or result type, a result that becomes nullable | breaks, as in Java |

Two changes keep compiled code working but break a recompile: a new overload can make `f(null)` ambiguous for Java
callers, and a new data class field breaks record patterns over the type, even with the old constructor kept.

A data class that may grow keeps its old constructor:

```axl
data class Policy(val attempts: Int, val delayMillis: Long, val timeoutMillis: Long) {
    constructor(attempts: Int, delayMillis: Long) = this(attempts, delayMillis, 0L)
}
```

A sealed interface or an enum that may grow says so in its doc comment, so that users keep an `else` branch. A value
that may change is better a function, `fn defaultAttempts() -> Int = 3`, than a constant.
