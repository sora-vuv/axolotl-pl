# Axolotl

Axolotl is a small JVM language that translates to readable Java 21. It adds null safety checked at
compile time (`T?`, `?.`, `?:`, `!!`) and errors as values (`Result`, `attempt`, `try`), and
otherwise uses Java's types, libraries and tools.

## Демонстрация в IntelliJ IDEA

[![Запись работы Axolotl в IntelliJ IDEA, 1 минута 56 секунд](demo/Axolotl-IDEA.webp)](demo/Axolotl-IDEA.mp4)

[Открыть MP4 в исходном качестве](https://raw.githubusercontent.com/sora-vuv/axolotl-pl/main/demo/Axolotl-IDEA.mp4) · [Пример программы](samples/showcase/src/app/Main.axl) · [Повторить запуск](samples/showcase/README.md)

В записи показаны проверка nullable-типов, исправление ошибки AXL102, обработка ошибок через Result,
сборка для JVM, вызов из Java и проверка самосборки компилятора.
Анимация выше повторяет запись целиком с пониженной частотой кадров. В MP4 можно перематывать видео.
Если браузер предлагает скачать файл, откройте его в видеоплеере.

## Example

```axl
package app

fn parse(s: String) -> Result<Int, String> =
    attempt Integer.parseInt(s) else e -> "not a number: " + s

fn doubled(s: String) -> Result<Int, String> {
    val n = try parse(s)
    return Ok(n * 2)
}

fn main() {
    val name: String? = System.getProperty("user.name")
    println("Hello, " + (name?.trim() ?: "stranger"))
    println(doubled("21"))
}
```

Every `.axl` file becomes one Java class; Java code in the same module calls it directly and the
other way round. Errors, stack traces and breakpoints point to `.axl` lines.

## Installing

For this submission, [build from source](#building) with JDK 21. See [installation](docs/install.md) for Gradle, Maven and editor setup.

## Documentation

The documentation lives in [`docs`](docs/index.md) and is built with MkDocs
(`pip install mkdocs && mkdocs serve`). Start with [getting started](docs/getting-started.md).

## Building

Use a full JDK 21. To try [the showcase](samples/showcase/README.md) from the repository root
without installing any plugins or writing to the local Maven repository, run:

```sh
./gradlew :axl-cli:installDist
./axl-cli/build/install/axl/bin/axl --no-daemon run samples/showcase/src/app/Main.axl
```

On Windows use `.\gradlew.bat` and `.\axl-cli\build\install\axl\bin\axl.bat` in PowerShell.
The program prints one success and two errors as values, then exits successfully.

The [self-hosting check](docs/self-hosting.md) regenerates Java from the Axolotl parts of the
compiler and compares it with the checked-in bootstrap. Java and ANTLR remain part of the build.

`./gradlew check` tests the compiler, CLI, editor integrations and build plugins, including the Maven plugin
(through the Maven wrapper) and the Gradle plugin functional tests. `./gradlew publishToMavenLocal`
installs the runtime, the compiler and the Gradle plugin into `~/.m2/repository`; the Maven plugin
and the archetype are Maven projects, installed with `./mvnw install` as
[installation](docs/install.md#maven) shows. `./gradlew check` also builds the library ports of the corpus and runs their tests; `./gradlew corpus` adds the
applications (about 12 minutes; the first run downloads the frameworks).

| Directory | Contents |
|-----------|----------|
| `axl-runtime` | `Result`, `Ok`, `Err`, `Nulls`: the only runtime dependency. |
| `axl-compiler` | Parser, checks and Java generator. |
| `axl-compiler-javac` | Compilation with javac, Error Prone and NullAway; the `AxlDiagnostics` javac plugin. |
| `axl-smap` | Makes classes report `.axl` files and lines; JSR-45 SMAPs for debuggers and stack trace retracing. |
| `axl-cli` | The `axl` command. |
| `axl-gradle-plugin` | Gradle plugin `org.axl.lang`. |
| `axl-maven-plugin` | Maven plugin and the `axl-archetype-quickstart` archetype. |
| `axl-lsp`, `editors/vscode` | Language server and VS Code extension. |
| `axl-intellij` | IntelliJ IDEA plugin. |
| `tests/conformance` | Translation cases with expected Java, errors and output. |
| `samples` | Gradle and Maven example projects. |
| `corpus` | Ports of Java libraries and applications written in Axolotl, kept as a regression corpus ([corpus/README.md](corpus/README.md)). |

## License

Axolotl is licensed under the [Apache License, Version 2.0](LICENSE), like Kotlin.

## Credits

Axolotl was developed by Anton Kochergin (also credited as succubus-uwu) and the Axolotl contributors.
See the [development audits](docs/audits.md), [NOTICE](NOTICE) and [LICENSE](LICENSE).
