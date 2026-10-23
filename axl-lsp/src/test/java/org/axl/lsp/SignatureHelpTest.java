package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureInformation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The signatures of Axolotl functions, Java methods and constructors at a call. */
class SignatureHelpTest {

    private static final String MAIN = """
            package app

            data class Point(val x: Int, val y: Int) {
                fn moved(dx: Int, dy: Int) -> Point = Point(x + dx, y + dy)
            }

            fn pad(s: String) -> String = pad(s, 1)

            fn pad(s: String, width: Int) -> String = s + " ".repeat(width)

            fn main() {
                val p = Point(1, 2)
                println(pad("a", Tools.scale(p.moved(1, 2).x(), 3)))
                val b = StringBuilder("x").append("y", 0, 1)
                val q = p.withX(x = 3).moved(dx = 1, dy = 2)
            }
            """;

    @TempDir
    Path project;

    private final Workspace workspace = new Workspace();
    private String uri;

    @BeforeEach
    void start() throws Exception {
        Files.createDirectories(project.resolve("src/main/axl/app"));
        Files.createDirectories(project.resolve("src/main/java/app"));
        Files.writeString(project.resolve("src/main/java/app/Tools.java"), """
                package app;

                public final class Tools {
                    public static int scale(int value, int factor) { return value * factor; }
                }
                """);
        workspace.open(List.of(project));
        Path file = project.resolve("src/main/axl/app/Main.axl");
        Files.writeString(file, MAIN);
        uri = file.toUri().toString();
        workspace.update(uri, MAIN);
    }

    @AfterEach
    void stop() {
        workspace.close();
    }

    /** The labels of the signatures, the active one first, then its active parameter's text. */
    private List<String> help(int line, String before) {
        int character = MAIN.lines().toList().get(line).indexOf(before) + before.length();
        SignatureHelp help = new SignatureHelps(workspace).help(uri, line, character);
        if (help == null) {
            return null;
        }
        SignatureInformation active = help.getSignatures().get(help.getActiveSignature());
        var range = active.getParameters().get(help.getActiveParameter()).getLabel().getRight();
        return List.of(help.getSignatures().stream().map(SignatureInformation::getLabel).toList().toString(),
                active.getLabel(), active.getLabel().substring(range.getFirst(), range.getSecond()));
    }

    @Test
    void showsAxolotlFunctionsAndConstructorsAsWritten() throws Exception {
        assertEquals(List.of("[Point(x: Int, y: Int)]", "Point(x: Int, y: Int)", "y: Int"), help(11, "Point(1, "));
        assertEquals(List.of("[fn pad(s: String) -> String, fn pad(s: String, width: Int) -> String]",
                "fn pad(s: String, width: Int) -> String", "width: Int"), help(12, "pad(\"a\", "));
        assertEquals(List.of("[fn pad(s: String) -> String, fn pad(s: String, width: Int) -> String]",
                "fn pad(s: String) -> String", "s: String"), help(12, "pad("));
        assertEquals(List.of("[fn moved(dx: Int, dy: Int) -> Point]", "fn moved(dx: Int, dy: Int) -> Point", "dx: Int"),
                help(12, "p.moved("));
    }

    @Test
    void showsWithersAsFunctionsAndTheParameterOfALabeledArgument() throws Exception {
        assertEquals(List.of("[fn withX(x: Int) -> Point]", "fn withX(x: Int) -> Point", "x: Int"), help(14, "p.withX("));
        assertEquals(List.of("[fn moved(dx: Int, dy: Int) -> Point]", "fn moved(dx: Int, dy: Int) -> Point", "dy: Int"),
                help(14, "dx = 1, dy = "));
    }

    @Test
    void showsJavaMethodsWithTheParameterNamesJavacKnows() throws Exception {
        assertEquals(List.of("[scale(value: Int, factor: Int) -> Int]", "scale(value: Int, factor: Int) -> Int", "factor: Int"),
                help(12, "x(), "));
        List<String> append = help(13, ".append(\"y\", 0, ");
        assertEquals("append(CharSequence, Int, Int) -> StringBuilder", append.get(1));
        assertEquals("Int", append.get(2));
        assertEquals("StringBuilder(String)", help(13, "StringBuilder(").get(1).replace("String?", "String"));
        assertNull(help(10, "fn main("));
    }
}
