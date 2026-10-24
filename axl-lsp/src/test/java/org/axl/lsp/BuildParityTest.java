package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.axl.javac.AxlBuild;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.services.LanguageClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The errors a save shows are the errors the build reports for the same module, on a small project like those of the
 * corpus (src/test/resources/shelf): a value whose type only javac knows, a data class of another package read through it,
 * an unannotated Java source with a finding of Error Prone, and a null mistake.
 */
class BuildParityTest {

    @TempDir
    Path work;

    private Path project;
    private final Workspace workspace = new Workspace();
    private final Map<String, List<Diagnostic>> published = new ConcurrentHashMap<>();

    @BeforeEach
    void start() throws Exception {
        project = work.resolve("shelf");
        copy(Path.of(BuildParityTest.class.getResource("/shelf").toURI()), project);
        workspace.connect(new Client());
    }

    @AfterEach
    void stop() {
        workspace.close();
    }

    @Test
    void showsTheErrorsOfTheBuildAndNotMore() throws Exception {
        Set<String> shown = saveSeeder();

        assertEquals(build(false), shown);
        assertEquals(Set.of(
                "Seeder.axl:15:error: value `text` may be null: use `?.`, `?:` or check `if (text != null)`",
                "Seeder.axl:18:warning: `forgotten` is never used (Error Prone check UnusedMethod; "
                        + "@SuppressWarnings(\"UnusedMethod\") turns it off)"), shown);
    }

    @Test
    void checksTheJavaOnlyWhenTheBuildDoes() throws Exception {
        Files.writeString(project.resolve("axl.json"),
                "{\"sourceRoots\": [\"src/main/axl\"], \"javaSourceRoots\": [\"src/main/java\"], \"checkJava\": true}");

        Set<String> shown = saveSeeder();

        assertEquals(build(true), shown);
        assertTrue(shown.stream().anyMatch(d -> d.startsWith("Legacy.java:5:error")), shown.toString());
    }

    @Test
    void runsNoErrorProneWhenTheBuildDoesNot() throws Exception {
        Files.writeString(project.resolve("axl.json"),
                "{\"sourceRoots\": [\"src/main/axl\"], \"javaSourceRoots\": [\"src/main/java\"], \"nullAway\": false}");

        Set<String> shown = saveSeeder();

        assertEquals(build(false, false), shown);
        assertFalse(shown.stream().anyMatch(d -> d.contains("never used")), shown.toString());
    }

    @Test
    void treatsTestCodeAsErrorProneDoes() throws Exception {
        Path source = project.resolve("src/main/axl/shelf/app/Totals.axl");
        Files.writeString(source, "package shelf.app\n\nimport java.util.List\n\nfn page(xs: List<Int>, a: Int, b: Int) -> List<Int> {\n"
                + "    val items = xs |> skip(a * b) |> limit(a)\n    return items\n}\n");
        Path description = project.resolve("axl.json");
        String json = "{\"sourceRoots\": [\"src/main/axl\"], \"javaSourceRoots\": [\"src/main/java\"], \"testCode\": %s}";

        Files.writeString(description, json.formatted("false"));
        assertTrue(save(source).stream().anyMatch(d -> d.startsWith("Totals.axl:6:warning: this `Int` calculation may overflow")));

        Files.writeString(description, json.formatted("true"));
        Set<String> shown = save(source);
        assertFalse(shown.stream().anyMatch(d -> d.contains("may overflow")), shown.toString());
    }

    @Test
    void leavesTheMessagesOfTheTranslatorToAClientThatShowsThem() throws Exception {
        Path odd = Files.createDirectories(project.resolve("src/main/axl/other")).resolve("Odd.axl");
        Files.writeString(odd, "package shelf.app\n\nfn odd() -> Int = 1\n");

        Set<String> all = saveSeeder();
        assertTrue(all.stream().anyMatch(d -> d.startsWith("Odd.axl:1:warning")), all.toString());

        workspace.publishTranslatorDiagnostics(false);
        Set<String> javacOnly = saveSeeder();

        assertFalse(javacOnly.stream().anyMatch(d -> d.startsWith("Odd.axl")), javacOnly.toString());
        assertTrue(javacOnly.stream().anyMatch(d -> d.startsWith("Seeder.axl:15:error")), javacOnly.toString());
    }

    private Set<String> saveSeeder() throws Exception {
        return save(project.resolve("src/main/axl/shelf/app/Seeder.axl"));
    }

    /** What the server shows for every file after the document is opened and saved, as lines of file, line, severity and message. */
    private Set<String> save(Path file) throws Exception {
        published.clear();
        workspace.open(List.of(project));
        String uri = file.toUri().toString();
        workspace.update(uri, Files.readString(file));
        workspace.saved(uri);
        Set<String> result = new TreeSet<>();
        published.forEach((u, diagnostics) -> diagnostics.forEach(d -> result.add(line(path(u), d.getRange().getStart().getLine() + 1,
                d.getSeverity() == DiagnosticSeverity.Error, d.getMessage()))));
        return result;
    }

    private Set<String> build(boolean checkJava) throws Exception {
        return build(checkJava, true);
    }

    private Set<String> build(boolean checkJava, boolean nullChecks) throws Exception {
        Path source = project.resolve("src/main");
        var result = new AxlBuild(List.of(source.resolve("axl"), source.resolve("java")), work.resolve("gen"), work.resolve("classes"))
                .checkJava(checkJava).nullChecks(nullChecks).run();
        Set<String> lines = new TreeSet<>();
        result.diagnostics().forEach(d -> lines.add(line(path(d.file()), d.line(), d.isError(), d.message())));
        return lines;
    }

    private static String line(String file, int line, boolean error, String message) {
        return file + ":" + line + ":" + (error ? "error" : "warning") + ": " + message;
    }

    /** The name of a file as the assertions give it, without its directory. */
    private static String path(String name) {
        return (name.startsWith("file:") ? Path.of(URI.create(name)) : Path.of(name)).getFileName().toString();
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path file : files.toList()) {
                Path target = to.resolve(from.relativize(file).toString());
                if (Files.isDirectory(file)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(file, target);
                }
            }
        }
    }

    private final class Client implements LanguageClient {
        @Override
        public void publishDiagnostics(PublishDiagnosticsParams params) {
            published.put(params.getUri(), params.getDiagnostics());
        }

        @Override
        public void telemetryEvent(Object object) {
        }

        @Override
        public void showMessage(MessageParams params) {
        }

        @Override
        public CompletableFuture<MessageActionItem> showMessageRequest(ShowMessageRequestParams params) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void logMessage(MessageParams params) {
        }
    }
}
