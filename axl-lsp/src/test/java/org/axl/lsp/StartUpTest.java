package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.ProgressParams;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.WorkDoneProgressBegin;
import org.eclipse.lsp4j.WorkDoneProgressCreateParams;
import org.eclipse.lsp4j.WorkDoneProgressEnd;
import org.eclipse.lsp4j.services.LanguageClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The first diagnostics of a file do not wait for the module to be read, and the client is told what takes long. */
class StartUpTest {

    @TempDir
    Path project;

    private final Workspace workspace = new Workspace();
    // In the order the client got them: "diagnostics: n", "begin: title", "end".
    private final List<String> events = new CopyOnWriteArrayList<>();
    private final List<Diagnostic> shown = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws Exception {
        Files.createDirectories(project.resolve("src/main/axl/app"));
        workspace.connect(new Client());
        workspace.open(List.of(project));
    }

    @AfterEach
    void stop() {
        workspace.close();
    }

    private String write(String name, String text) throws Exception {
        Path file = project.resolve("src/main/axl/app/" + name);
        Files.writeString(file, text);
        return file.toUri().toString();
    }

    @Test
    void publishesTheChecksOfTheFileBeforeTheModuleIsRead() throws Exception {
        write("Other.axl", "package app\n\nfn other() -> Int = 1\n");
        workspace.reportProgress(true);
        String uri = write("Main.axl", "package app\n\nfn main() {\n    val x = other()\n    val x = 2\n}\n");

        workspace.update(uri, Files.readString(project.resolve("src/main/axl/app/Main.axl")));

        assertEquals(List.of("diagnostics: 1", "begin: Axolotl: reading " + project.getFileName(), "end", "diagnostics: 1"), events);
        assertTrue(shown.getFirst().getMessage().contains("`x`"), shown.toString());
    }

    @Test
    void publishesSyntaxErrorsBeforeTheModuleIsRead() throws Exception {
        write("Other.axl", "package app\n\nfn other() -> Int = 1\n");
        workspace.reportProgress(true);
        String uri = write("Main.axl", "package app\n\nfn main() {\n    val x = (1 +\n}\n");

        workspace.update(uri, Files.readString(project.resolve("src/main/axl/app/Main.axl")));

        assertEquals("diagnostics: 1", events.getFirst());
        assertEquals("begin: Axolotl: reading " + project.getFileName(), events.get(1));
    }

    @Test
    void publishesOnceMoreOnlyForTheFirstFileOfAModule() throws Exception {
        workspace.reportProgress(true);
        String first = write("Main.axl", "package app\n\nfn main() {\n}\n");
        workspace.update(first, Files.readString(project.resolve("src/main/axl/app/Main.axl")));
        events.clear();

        workspace.update(first, "package app\n\nfn main() {\n    println(1)\n}\n");

        assertEquals(List.of("diagnostics: 0"), events);
    }

    @Test
    void reportsNoProgressToAClientThatDoesNotShowIt() throws Exception {
        String uri = write("Main.axl", "package app\n\nfn main() {\n}\n");

        workspace.update(uri, Files.readString(project.resolve("src/main/axl/app/Main.axl")));

        assertEquals(List.of("diagnostics: 0", "diagnostics: 0"), events);
    }

    @Test
    void answersALineOfTwentyThousandAdditionsInSeconds() throws Exception {
        String text = "package app\n\nfn main() {\n    val x = 1" + " + 1".repeat(20_000) + "\n    println(x)\n}\n";
        String uri = write("Main.axl", text);

        // On the thread of the workspace, whose stack is large; the translation took half a minute before it was linear.
        Hover hover = assertTimeoutPreemptively(Duration.ofSeconds(30), () -> workspace.submit(() -> {
            workspace.update(uri, text);
            return new Hovers(workspace).hover(uri, 3, 9);
        }).get());

        assertEquals(List.of("diagnostics: 0", "diagnostics: 0"), events);
        assertTrue(hover.getContents().getRight().getValue().contains("val x"), String.valueOf(hover));
    }

    private final class Client implements LanguageClient {
        @Override
        public void publishDiagnostics(PublishDiagnosticsParams params) {
            events.add("diagnostics: " + params.getDiagnostics().size());
            shown.clear();
            shown.addAll(params.getDiagnostics());
        }

        @Override
        public CompletableFuture<Void> createProgress(WorkDoneProgressCreateParams params) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void notifyProgress(ProgressParams params) {
            if (params.getValue().getLeft() instanceof WorkDoneProgressBegin begin) {
                events.add("begin: " + begin.getTitle());
            } else if (params.getValue().getLeft() instanceof WorkDoneProgressEnd) {
                events.add("end");
            }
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
