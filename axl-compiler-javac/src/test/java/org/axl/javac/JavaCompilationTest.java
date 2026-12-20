package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javax.tools.Diagnostic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JavaCompilationTest {

    @Test
    void reportsUnsupportedReleaseAsADiagnostic(@TempDir Path tmp) throws Exception {
        JavaCompilation.Outcome outcome = compile(tmp, List.of("--release", "999"));
        assertFalse(outcome.success());
        assertEquals(1, outcome.diagnostics().size());
        var diagnostic = outcome.diagnostics().getFirst();
        assertEquals(Diagnostic.Kind.ERROR, diagnostic.getKind());
        assertNull(diagnostic.getSource());
        assertEquals(Diagnostic.NOPOS, diagnostic.getLineNumber());
        String message = diagnostic.getMessage(Locale.ROOT);
        assertTrue(message.contains("999"), message);
        assertTrue(message.contains("complete JDK 21"), message);
        assertTrue(message.contains("JAVA_HOME"), message);
        var reported = AxlBuild.report(List.of(), outcome.diagnostics(), List.of(), Path::toString, List.of());
        assertEquals(1, reported.size());
        assertTrue(reported.getFirst().isError());
        assertEquals("javac", reported.getFirst().file());
        assertEquals(0, reported.getFirst().line());
        assertFalse(Files.exists(tmp.resolve("classes/Main.class")));
    }

    @Test
    void retainsInvalidOptionDetails(@TempDir Path tmp) throws Exception {
        JavaCompilation.Outcome outcome = compile(tmp, List.of("--not-an-axl-javac-option"));
        assertFalse(outcome.success());
        assertTrue(outcome.diagnostics().getFirst().getMessage(Locale.ROOT).contains("--not-an-axl-javac-option"));
    }

    private static JavaCompilation.Outcome compile(Path tmp, List<String> options) throws Exception {
        Path file = Files.writeString(tmp.resolve("Main.java"), "final class Main {}\n");
        return JavaCompilation.compile(List.of(file), List.of(), tmp.resolve("classes"), options, false);
    }
}
