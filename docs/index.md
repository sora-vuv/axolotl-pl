# Axolotl

Axolotl compiles to Java 21. It checks nullable types at compile time and represents
recoverable errors with `Result`. You can call Java libraries from Axolotl and use the
generated classes from Java in the same module.

[Build your first project](getting-started.md) · [Explore the syntax](tour.md) · [Look up an error](errors.md)

## Reading a port number

This example reads a file using the Java standard library. It distinguishes a file that
cannot be read from a file that contains an invalid integer.

```axl
package app

import java.nio.file.Files
import java.nio.file.Path

fn readPort(file: Path) -> Result<Int, String> {
    val text = try attempt Files.readString(file) else e -> "cannot read " + file + ": " + e
    return attempt Integer.parseInt(text.trim()) else "not a number: " + text
}

fn main() {
    val port = readPort(Path.of("port.txt"))
    println(port)
    val name: String? = System.getProperty("user.name")
    println("Hello, " + (name?.trim() ?: "stranger"))
}
```

The first `attempt` converts an exception from `Files.readString` into an error value.
If reading fails, `try` returns that error from `readPort` immediately. Otherwise, the
second `attempt` parses the trimmed text. A file containing `8080` yields `Ok[value=8080]`.

## Where to go next

| Goal | Guides |
|---|---|
| Write a program | [Recipes](recipes.md), [language reference](language.md), [null safety](null-safety.md) |
| Set up a build | [Installation](install.md), [Gradle](gradle.md), [Maven](maven.md), [frameworks](frameworks.md) |
| Work in an editor | [IntelliJ IDEA](intellij.md), [language server](lsp.md), [debugging](debugging.md) |
| Move an existing project | [From Java](migration.md), [from Kotlin](kotlin.md), [back to Java](leaving.md) |
| Understand compatibility | [Stability](stability.md), [upgrade guide](upgrading.md), [FAQ](faq.md) |

## Repository map

| Directory | Responsibility |
|---|---|
| `axl-compiler` | Parses Axolotl, checks the syntax tree and [generates Java](expansion.md). The [bootstrap](self-hosting.md) lets you build the compiler from a fresh checkout. |
| `axl-compiler-javac` | Compiles Java with javac, Error Prone and NullAway. |
| `axl-smap` | Maps stack traces and debugger locations back to Axolotl source lines. |
| `axl-runtime` | Provides `Result`, `Ok`, `Err` and `Nulls`. |
| `axl-cli` | Implements the `axl` command. |
| `axl-gradle-plugin`, `axl-maven-plugin` | Integrate the compiler into Gradle and Maven builds. |
| `axl-lsp`, `editors/vscode`, `axl-intellij` | Provide the language server and editor plugins. |
| `samples`, `tests/conformance`, `corpus` | Contain example projects, language test cases and regression tests using libraries and applications. |

For design rationale, see [compiler decisions](decisions.md). For the evidence behind
specific fixes and language restrictions, see the [development audits](audits.md).
