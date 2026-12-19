package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.services.LanguageClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Quick fixes for the diagnostics of the translator and of javac, applied to the text. */
class QuickFixesTest {

    @TempDir
    Path project;

    private final Workspace workspace = new Workspace();
    private final Map<String, List<Diagnostic>> published = new ConcurrentHashMap<>();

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

    /** The titles of the fixes of a file's diagnostics, after a save, and the text with all of them applied. */
    private List<String> fix(String text, String expected) throws Exception {
        Path file = project.resolve("src/main/axl/app/Main.axl");
        Files.writeString(file, text);
        String uri = file.toUri().toString();
        workspace.update(uri, text);
        workspace.saved(uri);
        List<CodeAction> fixes = new QuickFixes(workspace).fixes(uri, published.getOrDefault(uri, List.of()));
        List<TextEdit> edits = new ArrayList<>();
        // Two diagnostics of one missing import each offer the import.
        fixes.forEach(f -> f.getEdit().getChanges().get(uri).stream().filter(e -> !edits.contains(e)).forEach(edits::add));
        assertEquals(expected, apply(text, edits), published.get(uri).stream().map(Diagnostic::getMessage).toList().toString());
        return fixes.stream().map(CodeAction::getTitle).distinct().toList();
    }

    /** The edits do not overlap: they are applied from the last to the first. */
    private static String apply(String text, List<TextEdit> edits) {
        List<String> lines = new ArrayList<>(List.of(text.split("\n", -1)));
        List<TextEdit> ordered = new ArrayList<>(edits);
        ordered.sort(Comparator.<TextEdit>comparingInt(e -> e.getRange().getStart().getLine())
                .thenComparingInt(e -> e.getRange().getStart().getCharacter()).reversed());
        for (TextEdit edit : ordered) {
            int startLine = edit.getRange().getStart().getLine();
            int endLine = edit.getRange().getEnd().getLine();
            String before = lines.get(startLine).substring(0, edit.getRange().getStart().getCharacter());
            String after = lines.get(endLine).substring(edit.getRange().getEnd().getCharacter());
            List<String> replaced = List.of((before + edit.getNewText() + after).split("\n", -1));
            lines.subList(startLine, endLine + 1).clear();
            lines.addAll(startLine, replaced);
        }
        return String.join("\n", lines);
    }

    @Test
    void addsImportsAndWritesJavaAndKotlinHabitsTheAxolotlWay() throws Exception {
        List<String> titles = fix("""
                package app

                fn main() {
                    val xs = listOf(1, 2)
                    val m: ArrayList<String> = ArrayList()
                    val s: Strin = "a"
                    printn("x")
                    println(java.util.List.of(1).size)
                    val e: java.util.List<String> = emptyList()
                }
                """, """
                package app

                import java.util.ArrayList

                fn main() {
                    val xs = List.of(1, 2)
                    val m: ArrayList<String> = ArrayList()
                    val s: String = "a"
                    println("x")
                    println(java.util.List.of(1).size())
                    val e: java.util.List<String> = List.of()
                }
                """);
        assertEquals(List.of("Change to `List.of`", "Add `import java.util.ArrayList`", "Change to `String`", "Change to `println`",
                "Call `size()`"), titles);
    }

    @Test
    void ignoresImplicitImportsWhenPlacingAnImport() throws Exception {
        Files.writeString(project.resolve("src/main/axl/app/Util.axl"), "package app\n\nfn twice(x: Int) -> Int = x * 2\n");
        String header = "package app\n\n";
        String imports = header + "import java.util.List\nimport java.util.Map\n";
        String added = "import java.util.ArrayList\n\n";
        List<String> titles = List.of("Add `import java.util.ArrayList`");
        for (String value : List.of("2", "twice(2)")) {
            String body = """
                    fn main() {
                        println(%s)
                        val m: ArrayList<String> = ArrayList()
                        println(m)
                    }
                    """.formatted(value);
            assertEquals(titles, fix(header + body, header + added + body));
            assertEquals(titles, fix(imports + "\n" + body, imports + added + body));
        }
    }

    @Test
    void addsAnImportAfterTheWholeHeader() throws Exception {
        String body = "fn main() { println(ArrayList<String>()) }\n";
        String added = "import java.util.ArrayList\n";
        List<String> titles = List.of("Add `import java.util.ArrayList`");
        String pkg = "package app; // package\n";
        assertEquals(titles, fix(pkg + "\n" + body, pkg + "\n" + added + "\n" + body));
        String imports = "package app\n\nimport java.util.\n    List; // keep\n";
        assertEquals(titles, fix(imports + "\n" + body, imports + added + "\n" + body));
        String comment = "package app\n\nimport java.util.Map /* maps\n    and keys */\n";
        assertEquals(titles, fix(comment + "\n" + body, comment + added + "\n" + body));
        assertEquals(titles, fix("package app; " + body, "package app;\n\n" + added + " " + body));
        String doc = " /** Main\n     * entry point */\n";
        assertEquals(titles, fix("package app;" + doc + body, "package app;\n\n" + added + doc + body));
    }

    @Test
    void fixesTheSpellingOfAMethod() throws Exception {
        assertEquals(List.of("Change to `length`", "Change to `max`"), fix("""
                package app

                fn size(s: String) -> Int = s.lenght()

                fn biggest(a: Int, b: Int) -> Int = Math.mux(a, b)
                """, """
                package app

                fn size(s: String) -> Int = s.length()

                fn biggest(a: Int, b: Int) -> Int = Math.max(a, b)
                """));
    }

    @Test
    void fixesSyntaxHabits() throws Exception {
        assertEquals(List.of("Remove `new`"), fix("package app\n\nfn make() {\n    val b = new StringBuilder()\n}\n",
                "package app\n\nfn make() {\n    val b = StringBuilder()\n}\n"));
        assertEquals(List.of("Change to `fn`"), fix("package app\n\nfun helper() {\n}\n", "package app\n\nfn helper() {\n}\n"));
        assertEquals(List.of("Put the lambda inside the parentheses"), fix("""
                package app

                fn main() {
                    val xs = java.util.List.of(1)
                    xs.forEach { println(it) }
                }
                """, """
                package app

                fn main() {
                    val xs = java.util.List.of(1)
                    xs.forEach({ println(it) })
                }
                """));
    }

    @Test
    void addsNotNullAndQuestionMarks() throws Exception {
        List<String> titles = fix("""
                package app

                fn first() -> String {
                    val n: String? = System.getenv("X")
                    println(n.length())
                    return System.getenv("Y")
                }

                fn name(m: java.util.Map<String, String>) -> String {
                    val v: String? = m.get("k")
                    return v
                }
                """, """
                package app

                fn first() -> String {
                    val n: String? = System.getenv("X")
                    println(n!!.length())
                    return System.getenv("Y")!!
                }

                fn name(m: java.util.Map<String, String>) -> String? {
                    val v: String? = m.get("k")
                    return v
                }
                """);
        assertEquals(List.of("Add `!!` after `n`", "Add `!!` after the call of `getenv`", "Make the result type `String?`"), titles);
    }

    @Test
    void copiesAVarThatALambdaUsesToAVal() throws Exception {
        assertEquals(List.of("Copy `v` to a `val` before the statement"), fix("""
                package app

                fn main() {
                    var v = "x"
                    if (v.isEmpty()) {
                        println(v)
                    }
                    val r = java.util.List.of("a")
                        |> map { it + v + v.length() }
                    v = "y"
                    println(r)
                }
                """, """
                package app

                fn main() {
                    var v = "x"
                    if (v.isEmpty()) {
                        println(v)
                    }
                    val vCopy = v
                    val r = java.util.List.of("a")
                        |> map { it + vCopy + vCopy.length() }
                    v = "y"
                    println(r)
                }
                """));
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
