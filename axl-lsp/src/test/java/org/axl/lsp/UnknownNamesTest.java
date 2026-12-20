package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.services.LanguageClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Names that nothing declares are reported while the text is typed, and only those. */
class UnknownNamesTest {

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

    private String open(String name, String text) throws Exception {
        Path file = project.resolve("src/main/axl/app/" + name);
        Files.writeString(file, text);
        workspace.update(file.toUri().toString(), text);
        return file.toUri().toString();
    }

    private List<String> unknown(String text) throws Exception {
        String uri = open("Main.axl", text);
        return UnknownNames.of(workspace.document(uri), Set.of("java", "app")).stream()
                .map(d -> d.line() + ":" + d.column() + " " + d.message()).toList();
    }

    @Test
    void reportsANameNothingDeclaresWithTheNameItIsOneLetterFrom() throws Exception {
        assertEquals(List.of("5:13 unknown name `jdbk`; did you mean `jdbc`?", "6:20 unknown name `totl`; did you mean `total`?"),
                unknown("""
                        package app

                        fn run(jdbc: String) -> Int {
                            val total = 1
                            val x = jdbk.length()
                            return total + totl
                        }
                        """));
    }

    @Test
    void givesTheAdviceOfTheBuildWhenNoNameIsClose() throws Exception {
        assertEquals(List.of("4:13 unknown name `zebra`; check the spelling or add an import"), unknown("""
                package app

                fn run() -> Int {
                    val y = zebra
                    return 1
                }
                """));
    }

    @Test
    void acceptsEveryNameTheFileDeclares() throws Exception {
        assertEquals(List.of(), unknown("""
                package app

                import java.util.List
                import fn java.lang.Math.max

                val limit: Int = 5

                data class Point(val x: Int, val y: Int) {
                    fn norm() -> Int = max(x, y)
                }

                class Counter(val start: Int) {
                    var count: Int = start

                    fn next() -> Int {
                        count += 1
                        return count + start
                    }
                }

                enum Color(val rgb: Int) { RED(1), GREEN(2) }

                fn run(items: List<Int>, flag: Boolean) -> Int {
                    val doubled = items |> map { it * 2 }
                    val sum = items |> map { n -> n + limit }
                    for (item in items) {
                        println(item)
                    }
                    for (i in 0 until 3) {
                        println(i)
                    }
                    val c = when (val found = items.size()) {
                        0 -> 0
                        else -> found
                    }
                    attempt Integer.parseInt("1") else e -> println(e)
                    return c + doubled.size() + sum.size() + (if (flag) 1 else 2)
                }

                fn main() {
                    println(args.length)
                    println(java.util.List.of(1).size())
                }
                """));
    }

    @Test
    void seesTheMembersOfSupertypesDeclaredInAxolotl() throws Exception {
        Files.writeString(project.resolve("src/main/axl/app/Named.axl"),
                "package app\n\ninterface Named {\n    val name: String\n    fn label() -> String = name\n}\n");
        assertEquals(List.of("8:36 unknown name `nmae`; did you mean `name`?"), unknown("""
                package app

                data class Base(val id: Int)

                class Person(val name: String) : Named {
                    fn greet() -> String = "hi " + name + label()

                    fn wrong() -> String = "hi " + nmae
                }
                """));
    }

    @Test
    void leavesTheMembersOfTheTypesThatImplementAnInterfaceToItsMethods() throws Exception {
        Files.writeString(project.resolve("src/main/axl/app/Circle.axl"),
                "package app\n\ndata class Circle(val radius: Double) : Shape\n");
        assertEquals(List.of("11:28 unknown name `radus`; did you mean `radius`?"), unknown("""
                package app

                sealed interface Shape {
                    fn area() -> Double {
                        if (this is Circle) {
                            return radius * radius
                        }
                        return 0.0
                    }

                    fn wrong() -> Double = radus
                }
                """));
    }

    @Test
    void leavesTheMembersOfJavaSupertypesAndUppercaseNamesAlone() throws Exception {
        assertEquals(List.of(), unknown("""
                package app

                class Worker : Thread() {
                    fn work() {
                        println(getName())
                        println(name)
                    }
                }

                class Task : Runnable {
                    fn run() {
                        println(priority)
                    }
                }

                fn run() = Math.max(1, 2) + Integer.MAX_VALUE
                """));
    }

    @Test
    void reportsWhileTypingAndLeavesTheCompiledLinesToJavac() throws Exception {
        String uri = open("Main.axl", "package app\n\nfn run() -> Int {\n    val total = 1\n    return total\n}\n");
        assertEquals(List.of(), published.get(uri));

        workspace.update(uri, "package app\n\nfn run() -> Int {\n    val total = 1\n    return totl\n}\n");

        assertEquals(1, published.get(uri).size());
        assertEquals("unknown name `totl`; did you mean `total`?", published.get(uri).getFirst().getMessage());
        assertEquals(4, published.get(uri).getFirst().getRange().getStart().getLine());
        assertTrue(published.get(uri).getFirst().getCode().getLeft().equals("AXL100"));

        workspace.saved(uri);

        assertEquals(1, published.get(uri).size());
        assertEquals("unknown name `totl`; did you mean `total`?", published.get(uri).getFirst().getMessage());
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
