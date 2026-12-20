package org.axl.quarkus.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.quarkus.deployment.dev.CompilationProvider;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.antlr.v4.runtime.ParserRuleContext;
import org.axl.javac.RuntimeClasspath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AxlCompilationProviderTest {

    @TempDir
    Path tmp;

    private CompilationProvider.Context context(Set<String> axlOptions) {
        Set<File> classpath = Stream.concat(RuntimeClasspath.entries().stream(), Stream.of(antlr()))
                .map(Path::toFile).collect(Collectors.toSet());
        return new CompilationProvider.Context("app", classpath, Set.of(), tmp.toFile(), tmp.resolve("src/main/axl").toFile(),
                tmp.resolve("classes").toFile(), "UTF-8", Map.of(AxlCompilationProvider.KEY, axlOptions), "21", null, null,
                List.of(), List.of(), null, Set.of(), List.of(), "true");
    }

    private static Path antlr() {
        try {
            return Path.of(ParserRuleContext.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private File write(String path, String text) throws Exception {
        Path file = tmp.resolve("src/main/axl").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        return file.toFile();
    }

    private Object call(String className, String method) throws Exception {
        try (var loader = new URLClassLoader(new URL[] {tmp.resolve("classes").toUri().toURL()}, getClass().getClassLoader())) {
            return loader.loadClass(className).getMethod(method).invoke(null);
        }
    }

    @Test
    void compilesTheChangedFilesWithTheOthersAsDeclarations() throws Exception {
        write("app/Names.axl", """
                package app

                fn greeting() -> String = "Hello"
                """);
        File main = write("app/Main.axl", """
                package app

                fn message() -> String = greeting() + ", world"
                """);
        File names = tmp.resolve("src/main/axl/app/Names.axl").toFile();
        try (var provider = new AxlCompilationProvider()) {
            provider.compile(Set.of(names), context(Set.of()));
            // Not compiled again: Main reads its declarations, and its class stays.
            Files.writeString(names.toPath(), "package app\n\nfn greeting() -> String = \"Hi\"\n");
            provider.compile(Set.of(main), context(Set.of()));
        }
        assertEquals("Hello, world", call("app.Main", "message"));
    }

    @Test
    void classesReportTheAxlLines() throws Exception {
        File file = write("app/Fail.axl", """
                package app

                // A comment line

                fn fail() -> Int {
                    return Integer.parseInt("x")
                }
                """);
        try (var provider = new AxlCompilationProvider()) {
            provider.compile(Set.of(file), context(Set.of()));
        }
        Throwable thrown = assertThrows(InvocationTargetException.class, () -> call("app.Fail", "fail")).getCause();
        StackTraceElement frame = List.of(thrown.getStackTrace()).stream().filter(e -> e.getClassName().equals("app.Fail"))
                .findFirst().orElseThrow();
        assertEquals("Fail.axl", frame.getFileName());
        assertEquals(6, frame.getLineNumber());
    }

    @Test
    void reportsTranslationAndJavacErrorsAtTheAxlLines() throws Exception {
        File unknown = write("app/Unknown.axl", "package app\n\nfn f() -> Int = missing()\n");
        File mismatch = write("app/Mismatch.axl", "package app\n\nfn g() -> Long = Integer.toString(1)\n");
        try (var provider = new AxlCompilationProvider()) {
            String translation = assertThrows(RuntimeException.class, () -> provider.compile(Set.of(unknown), context(Set.of())))
                    .getMessage();
            assertTrue(translation.contains(unknown + ":3:"), translation);
            String javac = assertThrows(RuntimeException.class, () -> provider.compile(Set.of(mismatch), context(Set.of())))
                    .getMessage();
            assertTrue(javac.contains(mismatch + ":3:"), javac);
            assertFalse(javac.contains(".java"), javac);
        }
    }

    @Test
    void readsTheBuildOptions() throws Exception {
        String unannotated = "package app\n\nimport org.antlr.v4.runtime.ParserRuleContext\nimport org.antlr.v4.runtime.Token\n\n"
                + "fn last(ctx: ParserRuleContext) -> Token = ctx.stop\n";
        File file = write("app/Props.axl", unannotated);
        try (var provider = new AxlCompilationProvider()) {
            assertThrows(RuntimeException.class, () -> provider.compile(Set.of(file), context(Set.of())));
            provider.compile(Set.of(file), context(Set.of("strictNull=false")));
            String unknown = assertThrows(IllegalArgumentException.class,
                    () -> provider.compile(Set.of(file), context(Set.of("strict=false")))).getMessage();
            assertTrue(unknown.contains("strict=false"), unknown);
        }
        assertTrue(Files.exists(tmp.resolve("classes/app/Props.class")));
    }
}
