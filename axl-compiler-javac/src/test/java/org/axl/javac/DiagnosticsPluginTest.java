package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.tools.Diagnostic;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.Translator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DiagnosticsPluginTest {

    @Test
    void reportsJavacErrorsAtAxlPosition(@TempDir Path tmp) throws Exception {
        Diagnostic<?> error = firstError(tmp, """
                package app

                fn main() {
                    val greeting = "hi"
                    println(greeting.lenght())
                }
                """);
        assertEquals(tmp.resolve("my src/app/Main.axl").toUri(), ((javax.tools.FileObject) error.getSource()).toUri());
        assertEquals(5, error.getLineNumber());
        assertEquals(22, error.getColumnNumber());
        assertEquals("`greeting` of type `String` has no method `lenght()`; did you mean `length`? [AXL100]", error.getMessage(Locale.ROOT));
    }

    @Test
    void skipsTheInterruptCheckWhenLocatingAHandlerArgument(@TempDir Path tmp) throws Exception {
        Diagnostic<?> error = firstError(tmp, """
                package app

                class Cancelled : InterruptedException("cancelled")

                fn fail() -> String {
                    attempt println("ok") else e: Cancelled -> return e
                    return ""
                }
                """);
        assertEquals(6, error.getLineNumber());
        assertEquals(55, error.getColumnNumber());
    }

    @Test
    void usesTheSimplerErrorJavacWouldShow(@TempDir Path tmp) throws Exception {
        Diagnostic<?> error = firstError(tmp, """
                package app

                fn main() {
                    val xs = java.util.List.of(1, 2)
                    println(xs |> filter { it + 1 })
                }
                """);
        assertEquals("the lambda returns `Int`, but `Boolean` is expected [AXL100]", error.getMessage(Locale.ROOT));
    }

    @Test
    void countsLinesEndedByCarriageReturns(@TempDir Path tmp) throws Exception {
        Diagnostic<?> error = firstError(tmp, "package app\r\rfn main() {\r    println(\"x\".lenght())\r}\r");
        assertEquals(4, error.getLineNumber());
        assertEquals(17, error.getColumnNumber());
    }

    @Test
    void namesTheAxlFileInNotes(@TempDir Path tmp) throws Exception {
        JavaCompilation.Outcome outcome = compile(tmp, """
                package app

                import java.util.Date

                fn year() -> Int = Date().getYear()
                """);
        assertTrue(outcome.diagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.NOTE)
                .anyMatch(d -> d.getMessage(Locale.ROOT).contains("Main.axl uses or overrides a deprecated API")),
                outcome.diagnostics().toString());
    }

    @Test
    void keepsDifferentErrorsAtOnePosition(@TempDir Path tmp) throws Exception {
        JavaCompilation.Outcome outcome = compile(tmp, """
                package app

                fn p(s: String) -> Result<Int, Exception> = Ok(1)

                fn f(s: String) -> Result<Int, String> {
                    val a = try p(s) + try 5
                    return Ok(a)
                }
                """);
        assertEquals(2, outcome.diagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR).count(),
                outcome.diagnostics().toString());
    }

    @Test
    void reportsOneUnreportedExceptionOfACall(@TempDir Path tmp) throws Exception {
        JavaCompilation.Outcome outcome = compile(tmp, """
                package app

                import java.util.concurrent.CompletableFuture
                import java.util.concurrent.TimeUnit

                fn main() {
                    val f = CompletableFuture.supplyAsync({ -> 1 })
                    println(f.get(1L, TimeUnit.SECONDS))
                }
                """);
        List<String> errors = outcome.diagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
                .map(d -> d.getLineNumber() + ":" + d.getColumnNumber() + " " + d.getMessage(Locale.ROOT)).toList();
        assertEquals(List.of("8:15 this call can throw `InterruptedException`, which Axolotl functions cannot pass on; "
                + "wrap it in `attempt ... else ...` to turn it into a `Result`, or annotate the function with "
                + "`@Throws(InterruptedException.class)` to declare it [AXL100]"), errors);
    }

    @Test
    void reportsNullErrorsBeforeClassFilesAreWritten(@TempDir Path tmp) throws Exception {
        Diagnostic<?> error = firstError(tmp, """
                package app

                fn f(t: String?) {
                    val w: String = t
                    println(w)
                }
                """);
        assertTrue(error.getMessage(Locale.ROOT).contains("`w` is not nullable"), error.getMessage(Locale.ROOT));
        assertFalse(Files.exists(tmp.resolve("classes/app/Main.class")));
    }

    @Test
    void namesTheFileThatDeclaresATypeOfTheBuild(@TempDir Path tmp) throws Exception {
        Path sources = tmp.resolve("src");
        Path generated = tmp.resolve("gen");
        List<Path> javaFiles = new ArrayList<>();
        for (String[] file : List.of(
                new String[] {"model/Book.axl", "package model\n\ndata class Book(val title: String)\n\ndata class BookDraft(val title: String)\n"},
                new String[] {"app/Main.axl", "package app\n\nimport model.BookDraft\n\nfn draft() -> BookDraft = BookDraft(\"t\")\n"})) {
            Path axl = sources.resolve(file[0]);
            Files.createDirectories(axl.getParent());
            Files.writeString(axl, file[1]);
            javaFiles.add(Translator.translate(file[0], file[0], file[1]).unit().writeTo(generated));
        }
        var root = new DiagnosticsPlugin.Root(generated, sources);
        JavaCompilation.Outcome outcome = JavaCompilation.compile(javaFiles, RuntimeClasspath.entries(), tmp.resolve("classes"),
                List.of("-processorpath", System.getProperty("java.class.path"), DiagnosticsPlugin.option(List.of(root))), false);
        Diagnostic<?> error = outcome.diagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR).findFirst().orElseThrow();
        assertEquals("`BookDraft` is declared in model/Book.axl: `import model.Book.BookDraft` [AXL100]", error.getMessage(Locale.ROOT));
    }

    @Test
    void keepsDirectoriesWithAnEqualsSign(@TempDir Path tmp) {
        var root = new DiagnosticsPlugin.Root(tmp.resolve("a=1/gen"), tmp.resolve("a=1/src"));
        assertEquals(root, DiagnosticsPlugin.Root.parse(root.argument()));
    }

    private static Diagnostic<?> firstError(Path tmp, String text) throws Exception {
        JavaCompilation.Outcome outcome = compile(tmp, text);
        assertFalse(outcome.success());
        return outcome.diagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR).findFirst().orElseThrow();
    }

    private static JavaCompilation.Outcome compile(Path tmp, String text) throws Exception {
        Path sources = Files.createDirectories(tmp.resolve("my src/app"));
        Files.writeString(sources.resolve("Main.axl"), text);
        GeneratedUnit unit = Translator.translate("app/Main.axl", "app/Main.axl", text).unit();
        Path generated = tmp.resolve("gen");
        Path javaFile = unit.writeTo(generated);

        var root = new DiagnosticsPlugin.Root(generated, tmp.resolve("my src"));
        return JavaCompilation.compile(List.of(javaFile), RuntimeClasspath.entries(),
                tmp.resolve("classes"), List.of("-processorpath", System.getProperty("java.class.path"),
                        DiagnosticsPlugin.option(List.of(root))), false);
    }
}
