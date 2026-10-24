package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.SignatureHelp;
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

    private CompletionList listAt(String uri, String text, String snippet) {
        int[] position = at(text, snippet);
        return new Completions(workspace).completion(uri, position[0], position[1]);
    }

    private CompletionItem itemAt(String uri, String text, String snippet, String label) {
        return listAt(uri, text, snippet).getItems().stream().filter(i -> i.getLabel().equals(label)).findFirst().orElse(null);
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
        assertTrue(insertsAt(uses, USES, "Expr.|Binary)").containsAll(List.of("Binary", "Num")));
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
        List<String> binary = List.of(placeOf("Expr.axl", EXPR, "class |Binary"), placeOf("Uses.axl", USES, "b: Expr.|Binary)"),
                placeOf("Uses.axl", USES, "is Expr.|Binary)"), placeOf("Uses.axl", USES, "-> Expr.|Binary {"),
                placeOf("Uses.axl", USES, "= Expr.|Binary(Num"));
        assertEquals(binary, referencesAt(expr, EXPR, "class |Binary"));
        assertEquals(binary.stream().map(l -> l + "=Infix").sorted().toList(), renamedAt(expr, EXPR, "class |Binary", "Infix"));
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

    @Test
    void takesTheLinksOfJavadocForUses() throws Exception {
        write("src/main/java/app/Notes.java", "package app;\n\n/**\n * Prints the report: Tasks.report and System.out.print.\n */\nclass Notes {\n}\n");
        workspace.open(List.of(project));
        String tasks = "package app\n\nfn report(text: String) {\n    println(text)\n}\n";
        String uri = open("Tasks.axl", tasks);
        assertEquals(List.of(placeOf("Tasks.axl", tasks, "fn |report") + "=show"), renamedAt(uri, tasks, "fn |report", "show"));

        for (String link : List.of("{@link Tasks#report(String)}", "{@linkplain Tasks#report}", "@see Tasks#report")) {
            write("src/main/java/app/Notes.java", "package app;\n\n/**\n * Prints the report: Tasks.report and System.out.print.\n * " + link
                    + "\n */\nclass Notes {\n}\n");
            workspace.open(List.of(project));
            uri = open("Tasks.axl", tasks);
            String refusal = refusalAt(uri, tasks, "fn |report", "show");
            assertEquals("Cannot rename: `report` may be used by Java code in Notes.java, which rename does not change", refusal, link);
        }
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

    private static final String JAVA = """
            package app

            import java.util.HashMap
            import java.util.List

            fn demo(names: List<String>, ids: HashMap<String, Int>, text: String) -> Int {
                val h = java.util.Objects.hashCode(text)
                val one = ids.get("a")
                val big = Integer.MAX_VALUE
                val lengths = names |> map { it.length() } |> sorted
                val flag: Boolean = true
                val entry: java.util.Map.Entry<String, Int>? = null
                return h + big
            }
            """;

    @Test
    void hoversJavaMembersJavaTypesAndPipeStages() throws Exception {
        String uri = open("Java.axl", JAVA);
        String hash = hoverAt(uri, JAVA, "Objects.|hashCode");
        assertContains(hash, "fn hashCode(");
        assertContains(hash, ") -> Int");
        assertContains(hash, "// java.util.Objects");
        String get = hoverAt(uri, JAVA, "ids.|get(");
        assertContains(get, "fn get(Object) -> Int");
        assertContains(get, "// java.util.HashMap");
        assertContains(hoverAt(uri, JAVA, "Integer.|MAX_VALUE"), "val MAX_VALUE: Int");
        String map = hoverAt(uri, JAVA, "|map { it.length() }");
        assertContains(map, "map { }: replaces each element");
        assertContains(map, "it: String");
        int sorted = JAVA.indexOf("sorted");
        int line = (int) JAVA.substring(0, sorted).chars().filter(c -> c == '\n').count();
        Hover stage = new Hovers(workspace).hover(uri, line, sorted - JAVA.lastIndexOf('\n', sorted) - 1 + 2);
        assertContains(stage.getContents().getRight().getValue(), "sorted, sorted(comparator)");
        assertContains(hoverAt(uri, JAVA, "text: |String"), "class String\n// java.lang.String");
        assertContains(hoverAt(uri, JAVA, "flag: |Boolean"), "class Boolean\n// java.lang.Boolean");
        assertContains(hoverAt(uri, JAVA, "java.util.Map.|Entry"), "interface Entry<K, V>\n// java.util.Map.Entry");
    }

    private static final String CALLS = """
            package app

            data class Point(val x: Int, val y: Int) {
                fn moved(dx: Int, dy: Int) -> Point = Point(x + dx, y + dy)
            }

            fn main() {
                val p = Point(1, 2)
                Asserts.check(p, p.moved(1, 2))
                Asserts.check(3, 4)
                Asserts.check("a", p.x)
                Asserts.check(p, p, "message")
                Asserts.join(", ", "a", "b", "c")
                Asserts.join(", ", 3)
                Asserts.check(Point(1, 2), Err(p.moved(1, 2)))
            }
            """;

    private String activeSignature(String text, String snippet) {
        String uri = workspace.document(project.resolve("src/main/axl/app/Calls.axl").toUri().toString()) == null ? null
                : project.resolve("src/main/axl/app/Calls.axl").toUri().toString();
        int[] position = at(text, snippet);
        SignatureHelp help = new SignatureHelps(workspace).help(uri, position[0], position[1]);
        return help.getSignatures().get(help.getActiveSignature()).getLabel();
    }

    @Test
    void picksTheOverloadOfASignatureByTheNumberAndTheTypesOfTheArguments() throws Exception {
        write("src/main/java/app/Asserts.java", """
                package app;

                public final class Asserts {
                    public static void check(short a, short b) {}
                    public static void check(long a, long b) {}
                    public static void check(Object a, Object b) {}
                    public static void check(Object a, Object b, String message) {}
                    public static String join(String separator, String... parts) { return ""; }
                    public static String join(String separator, int count) { return ""; }
                }
                """);
        workspace.open(List.of(project));
        open("Calls.axl", CALLS);
        assertEquals("check(a: Object, b: Object)", activeSignature(CALLS, "Asserts.check(p, |p.moved"));
        assertEquals("check(a: Object, b: Object)", activeSignature(CALLS, "check(Point(1, 2), |Err"));
        assertEquals("check(a: Long, b: Long)", activeSignature(CALLS, "check(3, |4)"));
        assertEquals("check(a: Object, b: Object)", activeSignature(CALLS, "check(\"a\", |p.x)"));
        assertEquals("check(a: Object, b: Object, message: String)", activeSignature(CALLS, "check(p, p, |\"message\")"));
        assertEquals("join(separator: String, count: Int) -> String", activeSignature(CALLS, "join(\", \", |3)"));
        assertEquals("join(separator: String, vararg parts: String) -> String", activeSignature(CALLS, "join(\", \", |\"a\""));
    }

    private static final String CHAIN = """
            package app

            fn check() {
                Checks.assertThat(Checks.response()).hasStatus(200).isEqualTo(1)
            }
            """;

    @Test
    void typesTheReceiversOfChainsThroughOverloadsAndSupertypes() throws Exception {
        write("src/main/java/app/Provider.java", "package app;\n\npublic interface Provider<A> {\n}\n");
        write("src/main/java/app/Response.java", "package app;\n\npublic final class Response implements Provider<ResponseAssert> {\n}\n");
        write("src/main/java/app/Assertion.java", "package app;\n\npublic class Assertion<SELF extends Assertion<SELF>> {\n"
                + "    public SELF isEqualTo(Object expected) { return null; }\n}\n");
        write("src/main/java/app/ResponseAssert.java", "package app;\n\npublic final class ResponseAssert extends Assertion<ResponseAssert> {\n"
                + "    public ResponseAssert hasStatus(int status) { return this; }\n}\n");
        write("src/main/java/app/Checks.java", "package app;\n\npublic final class Checks {\n"
                + "    public static <T> Assertion<?> assertThat(T actual) { return null; }\n"
                + "    public static <A> A assertThat(Provider<A> provider) { return null; }\n"
                + "    public static Response response() { return null; }\n}\n");
        workspace.open(List.of(project));
        String uri = open("Chain.axl", CHAIN);
        assertContains(hoverAt(uri, CHAIN, ".|hasStatus(200)"), "fn hasStatus(status: Int) -> ResponseAssert");
        assertContains(hoverAt(uri, CHAIN, ".|isEqualTo(1)"), "fn isEqualTo(expected: Object) -> ResponseAssert");
        int[] position = at(CHAIN, "isEqualTo(|1)");
        SignatureHelp help = new SignatureHelps(workspace).help(uri, position[0], position[1]);
        assertEquals("isEqualTo(expected: Object) -> ResponseAssert", help.getSignatures().get(help.getActiveSignature()).getLabel());
    }

    private static final String BOTH = """
            package app

            class Gate {
                var open: Int = 0

                fn open(extra: Int) -> Int = open + extra
            }

            fn use(g: Gate) -> Int = g.open + g.open(2)
            """;

    @Test
    void tellsAPropertyFromAMethodOfTheSameNameByTheCall() throws Exception {
        String uri = open("Gate.axl", BOTH);
        assertEquals(List.of(placeOf("Gate.axl", BOTH, "var |open"), placeOf("Gate.axl", BOTH, "-> Int = |open + extra"),
                placeOf("Gate.axl", BOTH, "g.|open +")), referencesAt(uri, BOTH, "var |open"));
        assertEquals(List.of(placeOf("Gate.axl", BOTH, "fn |open"), placeOf("Gate.axl", BOTH, "g.|open(2)")),
                referencesAt(uri, BOTH, "fn |open"));
        assertEquals(List.of(placeOf("Gate.axl", BOTH, "var |open")), definitionsAt(uri, BOTH, "g.|open +"));
        assertEquals(List.of(placeOf("Gate.axl", BOTH, "fn |open")), definitionsAt(uri, BOTH, "g.|open(2)"));
    }

    private static final String SHELF = """
            package app

            fn main() {
                val books = Bo
                val index = HashM
            }
            """;

    @Test
    void offersTheTypesOfThePackageAndTheLibrariesWithTheirImports() throws Exception {
        open("Book.axl", "package app\n\ndata class Book(val title: String)\n");
        write("src/main/java/app/Checked.java", "package app;\n\npublic final class Checked {\n}\n");
        write("src/main/axl/app/sub/Tool.axl", "package app.sub\n\ndata class Tool(val name: String)\n");
        workspace.open(List.of(project));
        String uri = open("Shelf.axl", SHELF);
        CompletionList names = listAt(uri, SHELF, "val books = Bo|");
        assertEquals("2Book", itemAt(uri, SHELF, "val books = Bo|", "Book").getSortText());
        assertNull(itemAt(uri, SHELF, "val books = Bo|", "Book").getAdditionalTextEdits());
        assertTrue(names.getItems().stream().anyMatch(i -> i.getLabel().equals("Checked")));
        assertTrue(names.isIncomplete());
        CompletionItem map = itemAt(uri, SHELF, "val index = HashM|", "HashMap");
        assertEquals("java.util.HashMap", map.getDetail());
        assertEquals("5HashMap", map.getSortText());
        assertEquals(1, map.getAdditionalTextEdits().size());
        assertEquals("\nimport java.util.HashMap\n", map.getAdditionalTextEdits().getFirst().getNewText());
        assertEquals(new Position(1, 0), map.getAdditionalTextEdits().getFirst().getRange().getStart());
        String typed = SHELF.replace("HashM", "Too");
        String toolUri = open("Shelf.axl", typed);
        assertEquals("\nimport app.sub.Tool\n", itemAt(toolUri, typed, "val index = Too|", "Tool").getAdditionalTextEdits().getFirst().getNewText());
    }

    @Test
    void placesTheImportAmongTheImportsAndOffersEachNameOnce() throws Exception {
        String text = """
                package app

                import java.util.ArrayList
                import java.util.List

                fn main() {
                    val a = HashM
                    val b = ArrayL
                }
                """;
        String uri = open("Imports.axl", text);
        CompletionItem map = itemAt(uri, text, "val a = HashM|", "HashMap");
        assertEquals(new Position(3, 0), map.getAdditionalTextEdits().getFirst().getRange().getStart());
        assertEquals("import java.util.HashMap\n", map.getAdditionalTextEdits().getFirst().getNewText());
        List<CompletionItem> lists = listAt(uri, text, "val b = ArrayL|").getItems().stream().filter(i -> i.getLabel().equals("ArrayList")).toList();
        assertEquals(1, lists.size());
        assertEquals("1ArrayList", lists.getFirst().getSortText());
        assertNull(lists.getFirst().getAdditionalTextEdits());
    }

    @Test
    void offersTypesWhereATypeIsWrittenAndRanksOwnMembersBeforeObjects() throws Exception {
        open("Book.axl", "package app\n\ndata class Book(val title: String)\n");
        String text = """
                package app

                fn read(b: Bo, m: HashM) -> String = b.ti
                """;
        String uri = open("Read.axl", text);
        assertEquals("2Book", itemAt(uri, text, "b: Bo|", "Book").getSortText());
        assertEquals("java.util.HashMap", itemAt(uri, text, "m: HashM|", "HashMap").getDetail());
        String members = """
                package app

                fn title(b: Book) -> String = b.ti
                """;
        String membersUri = open("Title.axl", members);
        List<CompletionItem> items = completionsAt(membersUri, members, "b.ti|");
        CompletionItem title = items.stream().filter(i -> "title".equals(i.getInsertText())).findFirst().orElseThrow();
        CompletionItem object = items.stream().filter(i -> "getClass".equals(i.getInsertText())).findFirst().orElseThrow();
        assertEquals("0title", title.getSortText());
        assertEquals("2getClass", object.getSortText());
    }

    @Test
    void offersMembersAfterAPrefixThatIsAKeyword() throws Exception {
        String valid = """
                package app

                data class Draft(val title: String) {
                    fn isReady() -> Boolean = true
                    fn asText() -> String = title
                }

                fn check(d: Draft, s: String) -> Boolean {
                    return d.isReady()
                }
                """;
        String uri = open("Draft.axl", valid);
        // The word that is being typed is a keyword, so the text does not parse until it goes on.
        String typed = valid.replace("    return d.isReady()", "    val a = d.is\n    val b = d.as\n    val c = s.is\n    return true");
        workspace.update(uri, typed);
        assertTrue(labelsAt(uri, typed, "d.is|").contains("isReady()"));
        assertTrue(labelsAt(uri, typed, "d.as|").contains("asText()"));
        assertTrue(labelsAt(uri, typed, "s.is|").containsAll(List.of("isEmpty()", "isBlank()")));
        assertFalse(labelsAt(uri, typed, "d.is|").contains("check(...)"));
        assertTrue(labelsAt(uri, typed, "d.is|").stream().noneMatch(label -> label.startsWith("fn") || label.equals("return")));
    }

    @Test
    void hoversTheSegmentsOfAnImport() throws Exception {
        open("Expr.axl", EXPR);
        String text = """
                package other

                import app.Expr.Binary
                import java.util.HashMap
                import fn java.util.Objects.hashCode

                fn use(b: Binary) -> Int = hashCode(b)
                """;
        String uri = write("src/main/axl/other/Use.axl", text);
        workspace.update(uri, text);
        assertContains(hoverAt(uri, text, "import app.|Expr.Binary"), "sealed interface Expr");
        assertContains(hoverAt(uri, text, "import app.Expr.|Binary"), "data class Binary(val left: Expr");
        assertContains(hoverAt(uri, text, "java.util.|HashMap"), "class HashMap<K, V>\n// java.util.HashMap");
        assertContains(hoverAt(uri, text, "Objects.|hashCode"), "hashCode(");
        assertTrue(!hoverAt(uri, text, "import |app.Expr").contains("```axl"));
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
