package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Hover, definition, references, rename and completion on types written `Outer.Member`, annotated properties and comments. */
class NavigationTest {

    private static final String EXPR = """
            package app

            sealed interface Expr

            data class Num(val value: Int) : Expr

            data class Binary(val left: Expr, val op: String, val right: Expr) : Expr
            """;

    private static final String USES = """
            package app

            fn leftOf(b: Expr.Binary) -> Expr = b.left

            fn opOf(e: Expr) -> String {
                if (e is Expr.Binary) {
                    return e.op
                }
                return ""
            }

            fn build() -> Expr.Binary {
                val made = Expr.Binary(Num(1), "+", Num(2))
                println(made.right)
                return made
            }
            """;

    @TempDir
    Path project;

    private final Workspace workspace = new Workspace();

    @BeforeEach
    void start() throws Exception {
        Files.createDirectories(project.resolve("src/main/axl/app"));
        workspace.open(List.of(project));
    }

    @AfterEach
    void stop() {
        workspace.close();
    }

    private String open(String name, String text) throws Exception {
        Path file = project.resolve("src/main/axl/app/" + name);
        Files.writeString(file, text);
        String uri = file.toUri().toString();
        workspace.update(uri, text);
        return uri;
    }

    private String write(String path, String text) throws Exception {
        Path file = project.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        return file.toUri().toString();
    }

    /** The line and UTF-16 column of the `|` in a snippet of a text. */
    private static int[] at(String text, String snippet) {
        int offset = text.indexOf(snippet.replace("|", ""));
        assertTrue(offset >= 0, snippet);
        offset += snippet.indexOf('|');
        int line = (int) text.substring(0, offset).chars().filter(c -> c == '\n').count();
        return new int[] {line, offset - text.lastIndexOf('\n', offset - 1) - 1};
    }

    /** `File.axl:line:character` of the `|` in a snippet of a text. */
    private static String placeOf(String file, String text, String snippet) {
        int[] position = at(text, snippet);
        return file + ":" + position[0] + ":" + position[1];
    }

    private String hoverAt(String uri, String text, String snippet) {
        int[] position = at(text, snippet);
        Hover hover = new Hovers(workspace).hover(uri, position[0], position[1]);
        return hover == null ? "" : hover.getContents().getRight().getValue();
    }

    private List<String> definitionsAt(String uri, String text, String snippet) {
        int[] position = at(text, snippet);
        return places(new Definitions(workspace).definition(uri, position[0], position[1]));
    }

    private List<String> referencesAt(String uri, String text, String snippet) {
        int[] position = at(text, snippet);
        return places(new References(workspace).references(uri, position[0], position[1], true));
    }

    private List<CompletionItem> completionsAt(String uri, String text, String snippet) {
        int[] position = at(text, snippet);
        return new Completions(workspace).complete(uri, position[0], position[1]);
    }

    private List<String> labelsAt(String uri, String text, String snippet) {
        return completionsAt(uri, text, snippet).stream().map(CompletionItem::getLabel).toList();
    }

    private List<String> insertsAt(String uri, String text, String snippet) {
        return completionsAt(uri, text, snippet).stream().map(CompletionItem::getInsertText).toList();
    }

    private Renames renames() {
        Renames renames = new Renames(workspace);
        renames.renamesFiles(false);
        return renames;
    }

    private List<String> renamedAt(String uri, String text, String snippet, String newName) {
        int[] position = at(text, snippet);
        return edits(renames().rename(uri, position[0], position[1], newName)).stream().sorted().toList();
    }

    private String refusalAt(String uri, String text, String snippet, String newName) {
        int[] position = at(text, snippet);
        return assertThrows(ResponseErrorException.class, () -> renames().rename(uri, position[0], position[1], newName)).getMessage();
    }

    private static List<String> places(List<Location> locations) {
        return locations.stream().map(l -> Path.of(URI.create(l.getUri())).getFileName() + ":" + l.getRange().getStart().getLine()
                + ":" + l.getRange().getStart().getCharacter()).toList();
    }

    private static List<String> edits(WorkspaceEdit edit) {
        List<String> result = new ArrayList<>();
        edit.getChanges().forEach((uri, list) -> list.forEach(e -> result.add(Path.of(URI.create(uri)).getFileName() + ":"
                + e.getRange().getStart().getLine() + ":" + e.getRange().getStart().getCharacter() + "=" + e.getNewText())));
        return result;
    }

    private static void assertContains(String text, String part) {
        assertTrue(text.contains(part), text);
    }

    @Test
    void hoversGoesToAndCompletesMembersOfTypesWrittenWithTheirOwner() throws Exception {
        open("Expr.axl", EXPR);
        String uses = open("Uses.axl", USES);
        assertContains(hoverAt(uses, USES, "b.|left"), "val left: Expr");
        assertContains(hoverAt(uses, USES, "return e.|op"), "val op: String");
        assertContains(hoverAt(uses, USES, "made.|right"), "val right: Expr");
        assertEquals(List.of(placeOf("Expr.axl", EXPR, "val |left")), definitionsAt(uses, USES, "b.|left"));
        assertEquals(List.of(placeOf("Expr.axl", EXPR, "val |op")), definitionsAt(uses, USES, "e.|op"));
        assertEquals(List.of(placeOf("Expr.axl", EXPR, "val |right")), definitionsAt(uses, USES, "made.|right"));
        assertTrue(insertsAt(uses, USES, "b.|left").containsAll(List.of("left", "op", "right")));
        assertContains(hoverAt(uses, USES, "Expr.|Binary)"), "data class Binary(val left: Expr");
        assertContains(hoverAt(uses, USES, "|Expr.Binary)"), "sealed interface Expr");
        assertEquals(List.of(placeOf("Expr.axl", EXPR, "class |Binary")), definitionsAt(uses, USES, "Expr.|Binary)"));
        assertEquals(List.of(placeOf("Expr.axl", EXPR, "interface |Expr")), definitionsAt(uses, USES, "|Expr.Binary)"));
        assertEquals(List.of(placeOf("Expr.axl", EXPR, "class |Binary")), definitionsAt(uses, USES, "Expr.|Binary(Num"));
    }

    @Test
    void findsAndRenamesMembersOfTypesWrittenWithTheirOwner() throws Exception {
        String expr = open("Expr.axl", EXPR);
        open("Uses.axl", USES);
        List<String> left = List.of(placeOf("Expr.axl", EXPR, "val |left"), placeOf("Uses.axl", USES, "b.|left"));
        assertEquals(left, referencesAt(expr, EXPR, "val |left"));
        assertEquals(List.of(placeOf("Expr.axl", EXPR, "val |op"), placeOf("Uses.axl", USES, "e.|op")), referencesAt(expr, EXPR, "val |op"));
        assertEquals(left.stream().map(l -> l + "=lhs").sorted().toList(), renamedAt(expr, EXPR, "val |left", "lhs"));
    }

    @Test
    void refusesToRenameAMemberWhenAUseOfTheNameIsOnAValueOfUnknownType() throws Exception {
        String box = """
                package app

                data class Box(val length: Int)

                fn size(s: String, b: Box) -> Int = s.length() + b.length
                """;
        String uri = open("Box.axl", box);
        assertEquals(List.of(placeOf("Box.axl", box, "val |length") + "=count", placeOf("Box.axl", box, "b.|length") + "=count").stream()
                .sorted().toList(), renamedAt(uri, box, "val |length", "count"));
        String other = """
                package app

                fn lengthOf(thing: Mystery) -> Int = thing.length
                """;
        open("Other.axl", other);
        assertEquals("Cannot rename: `length` is also written at Other.axl:3 after a value whose type is not known, "
                + "which may be a use of this member", refusalAt(uri, box, "val |length", "count"));
    }

    @Test
    void doesNotTakeTheWordsOfJavaCommentsForUses() throws Exception {
        write("src/main/java/app/package-info.java", "/**\n * See Tasks.report: it prints the report with System.out.print.\n */\npackage app;\n");
        write("src/main/java/app/Plain.java", "package app;\n\nclass Plain {\n    // Tasks.report is called elsewhere\n    String note = \"Tasks.report\";\n}\n");
        workspace.open(List.of(project));
        String tasks = """
                package app

                fn report(text: String) {
                    println(text)
                }

                fn main() {
                    report("x")
                }
                """;
        String uri = open("Tasks.axl", tasks);
        assertEquals("Cannot rename: `report` may be used by Java code in Plain.java, which rename does not change",
                refusalAt(uri, tasks, "fn |report", "show"));
        Files.delete(project.resolve("src/main/java/app/Plain.java"));
        workspace.open(List.of(project));
        uri = open("Tasks.axl", tasks);
        assertEquals(List.of(placeOf("Tasks.axl", tasks, "fn |report") + "=show", placeOf("Tasks.axl", tasks, "    |report(\"x\")") + "=show")
                .stream().sorted().toList(), renamedAt(uri, tasks, "fn |report", "show"));
        write("src/main/java/app/Plain.java", "package app;\n\nclass Plain {\n    void go() { Tasks.report(\"y\"); }\n}\n");
        workspace.open(List.of(project));
        String reopened = open("Tasks.axl", tasks);
        assertEquals("Cannot rename: `report` may be used by Java code in Plain.java, which rename does not change",
                refusalAt(reopened, tasks, "fn |report", "show"));
    }

    private static final String STORE = """
            package app

            /** An item. */
            data class Item(val name: String)

            /** Stores an {@link Item}, see {@link Item#name} and {@link Store#add}; not the word Item in prose. */
            class Store {
                fn add(item: Item) {
                }
            }
            """;

    @Test
    void renamesTheLinksOfDocCommentsAndLeavesOtherWords() throws Exception {
        String uri = open("Store.axl", STORE);
        assertEquals(List.of(placeOf("Store.axl", STORE, "class |Item"), placeOf("Store.axl", STORE, "{@link |Item}"),
                        placeOf("Store.axl", STORE, "{@link |Item#name}"), placeOf("Store.axl", STORE, "item: |Item")).stream()
                        .map(l -> l + "=Thing").sorted().toList(), renamedAt(uri, STORE, "class |Item", "Thing"));
        assertEquals(List.of(placeOf("Store.axl", STORE, "val |name"), placeOf("Store.axl", STORE, "Item#|name")).stream()
                .map(l -> l + "=title").sorted().toList(), renamedAt(uri, STORE, "val |name", "title"));
        assertEquals(List.of(placeOf("Store.axl", STORE, "fn |add"), placeOf("Store.axl", STORE, "Store#|add")).stream()
                .map(l -> l + "=put").sorted().toList(), renamedAt(uri, STORE, "fn |add", "put"));
        assertEquals(List.of(placeOf("Store.axl", STORE, "val |name"), placeOf("Store.axl", STORE, "Item#|name")),
                referencesAt(uri, STORE, "val |name"));
    }

    private static final String DTO = """
            package app

            data class Dto(
                @SuppressWarnings("unused") @Deprecated val title: String?,
                @Deprecated val born: Int?,
                @SuppressWarnings(value = "x") val value: String
            )

            fn show(d: Dto) -> String = d.title ?: "-"

            fn age(d: Dto) -> Int = d.born ?: 0

            fn value(d: Dto) -> String = d.value
            """;

    @Test
    void findsGoesToAndRenamesAnnotatedDataClassProperties() throws Exception {
        String uri = open("Dto.axl", DTO);
        List<String> title = List.of(placeOf("Dto.axl", DTO, "val |title"), placeOf("Dto.axl", DTO, "d.|title"));
        assertEquals(title, referencesAt(uri, DTO, "val |title"));
        assertEquals(title, referencesAt(uri, DTO, "d.|title"));
        assertEquals(List.of(placeOf("Dto.axl", DTO, "val |title")), definitionsAt(uri, DTO, "d.|title"));
        assertEquals(List.of(placeOf("Dto.axl", DTO, "val |born")), definitionsAt(uri, DTO, "d.|born"));
        assertEquals(title.stream().map(l -> l + "=name").sorted().toList(), renamedAt(uri, DTO, "val |title", "name"));
        assertEquals(List.of(placeOf("Dto.axl", DTO, "val |born") + "=year", placeOf("Dto.axl", DTO, "d.|born") + "=year").stream()
                .sorted().toList(), renamedAt(uri, DTO, "d.|born", "year"));
        assertContains(hoverAt(uri, DTO, "val |title"), "val title: String?");
        assertEquals(List.of(placeOf("Dto.axl", DTO, "val |value")), definitionsAt(uri, DTO, "d.|value"));
        assertEquals(List.of(placeOf("Dto.axl", DTO, "val |value"), placeOf("Dto.axl", DTO, "d.|value")),
                referencesAt(uri, DTO, "val |value"));
    }
}
