package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.RenameFile;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/** Find references and rename, on a workspace without the protocol around it. */
class RefactoringTest {

    private static final String SHAPES = """
            package app

            sealed interface Shape {
                val name: String
            }

            data class Circle(val name: String, val radius: Double) : Shape {
                fn area() -> Double = radius * radius * 3.14
            }

            data class Square(val name: String, val side: Double) : Shape

            fn describe(shape: Shape) -> String = shape.name() + "!"

            fn total(shapes: java.util.List<Circle>) -> Double {
                var sum = 0.0
                for (c in shapes) {
                    sum += c.area()
                }
                return sum
            }
            """;

    private static final String MAIN = """
            package app

            fn main() {
                val c = Circle("c", 1.0)
                println(describe(c) + c.name() + c.area())
                println(total(java.util.List.of(c)))
            }
            """;

    @TempDir
    Path project;

    private final Workspace workspace = new Workspace();

    @BeforeEach
    void start() throws Exception {
        Files.createDirectories(project.resolve("src/main/axl/app"));
        Files.createDirectories(project.resolve("src/test/axl/app"));
        workspace.open(List.of(project));
    }

    @AfterEach
    void stop() {
        workspace.close();
    }

    private Path write(String path, String text) throws Exception {
        Path file = project.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        return file;
    }

    private String open(String path, String text) throws Exception {
        String uri = write(path, text).toUri().toString();
        workspace.update(uri, text);
        return uri;
    }

    /** `file:line:character` of each location, the file by its name. */
    private static List<String> places(List<Location> locations) {
        return locations.stream().map(l -> Path.of(java.net.URI.create(l.getUri())).getFileName() + ":" + l.getRange().getStart().getLine()
                + ":" + l.getRange().getStart().getCharacter()).toList();
    }

    private List<String> references(String uri, int line, int character) {
        return places(new References(workspace).references(uri, line, character, true));
    }

    @Test
    void findsLocalsAndParametersInTheirFunction() throws Exception {
        String uri = open("src/main/axl/app/Shapes.axl", SHAPES);
        List<String> sum = List.of("Shapes.axl:15:8", "Shapes.axl:17:8", "Shapes.axl:19:11");
        assertEquals(sum, references(uri, 17, 9));
        assertEquals(sum, references(uri, 15, 9));
        assertEquals(sum.subList(1, 3), places(new References(workspace).references(uri, 15, 9, false)));
        assertEquals(List.of("Shapes.axl:12:12", "Shapes.axl:12:38"), references(uri, 12, 40));
    }

    @Test
    void findsTopLevelFunctionsAndTypesAcrossFilesAndFromTests() throws Exception {
        write("src/main/axl/app/Shapes.axl", SHAPES);
        String main = open("src/main/axl/app/Main.axl", MAIN);
        write("src/test/axl/app/ShapesTest.axl", """
                package app

                fn check() {
                    println(describe(Circle("t", 2.0)))
                }
                """);
        List<String> describe = references(main, 4, 14);
        assertEquals(List.of("Shapes.axl:12:3", "Main.axl:4:12", "ShapesTest.axl:3:12"), describe);
        List<String> circle = references(main, 3, 13);
        assertTrue(circle.containsAll(List.of("Shapes.axl:6:11", "Shapes.axl:14:32", "Main.axl:3:12", "ShapesTest.axl:3:21")),
                circle.toString());
        assertEquals("Shapes.axl:6:11", circle.getFirst());
    }

    @Test
    void findsMembersTogetherWithTheMembersTheyImplement() throws Exception {
        write("src/main/axl/app/Shapes.axl", SHAPES);
        String main = open("src/main/axl/app/Main.axl", MAIN);
        List<String> name = references(main, 4, 29);
        assertTrue(name.containsAll(List.of("Shapes.axl:3:8", "Shapes.axl:6:22", "Shapes.axl:10:22", "Shapes.axl:12:44",
                "Main.axl:4:28")), name.toString());
        assertEquals(List.of("Shapes.axl:7:7", "Main.axl:4:39", "Shapes.axl:17:17"), references(main, 4, 40));
    }

    private Renames renames(boolean renamesFiles) {
        Renames renames = new Renames(workspace);
        renames.renamesFiles(renamesFiles);
        return renames;
    }

    /** `file:line:character=text` of each edit, the file by its name. */
    private static List<String> edits(WorkspaceEdit edit) {
        List<String> result = new ArrayList<>();
        edit.getChanges().forEach((uri, list) -> list.forEach(e -> result.add(Path.of(java.net.URI.create(uri)).getFileName() + ":"
                + e.getRange().getStart().getLine() + ":" + e.getRange().getStart().getCharacter() + "=" + e.getNewText())));
        return result;
    }

    private String refusal(Executable rename) {
        return assertThrows(ResponseErrorException.class, rename).getMessage();
    }

    @Test
    void renamesLocalsAndMembersWithTheMembersTheyImplement() throws Exception {
        String shapes = open("src/main/axl/app/Shapes.axl", SHAPES);
        String main = open("src/main/axl/app/Main.axl", MAIN);
        assertEquals(List.of("Shapes.axl:15:8=amount", "Shapes.axl:17:8=amount", "Shapes.axl:19:11=amount"),
                edits(renames(false).rename(shapes, 17, 9, "amount")));
        assertEquals(List.of("Main.axl:4:28=label", "Shapes.axl:10:22=label", "Shapes.axl:12:44=label", "Shapes.axl:3:8=label",
                "Shapes.axl:6:22=label"), edits(renames(false).rename(main, 4, 29, "label")).stream().sorted().toList());
        assertEquals(List.of("Main.axl:3:8=`when`", "Main.axl:4:21=`when`", "Main.axl:4:26=`when`", "Main.axl:4:37=`when`",
                "Main.axl:5:36=`when`"), edits(renames(false).rename(main, 3, 8, "when")).stream().sorted().toList());
        assertEquals(new Range(new Position(4, 28), new Position(4, 32)), renames(false).prepare(main, 4, 30).getRange());
    }

    @Test
    void refusesNamesThatAreTakenOrNoNames() throws Exception {
        String shapes = open("src/main/axl/app/Shapes.axl", SHAPES);
        assertEquals("Cannot rename: `c` is used already where the name is, at Shapes.axl:17",
                refusal(() -> renames(false).rename(shapes, 15, 9, "c")));
        assertEquals("Cannot rename: `Circle` has a member named `radius` already",
                refusal(() -> renames(false).rename(shapes, 6, 23, "radius")));
        assertEquals("Cannot rename: `total` is used already where the name is, at Shapes.axl:13",
                refusal(() -> renames(false).rename(shapes, 12, 4, "total")));
        assertEquals("Cannot rename: `class` is a word of Java, which the generated code cannot use as a name",
                refusal(() -> renames(false).rename(shapes, 15, 9, "class")));
        assertEquals("Cannot rename: `a$b` is not a name: a name has letters, digits and `_`, and starts with a letter or `_`",
                refusal(() -> renames(false).rename(shapes, 15, 9, "a$b")));
        assertEquals("Cannot rename: put the cursor on a name to rename it", refusal(() -> renames(false).prepare(shapes, 15, 14)));
        assertEquals("Cannot rename: the declaration of `println` is not found in the project's Axolotl files",
                refusal(() -> renames(false).prepare(open("src/main/axl/app/Main.axl", MAIN), 4, 6)));
    }

    @Test
    void refusesMembersThatOverrideJavaAndNamesJavaCodeUses() throws Exception {
        String uri = open("src/main/axl/app/Tasks.axl", """
                package app

                class Job(val id: Int) : Runnable {
                    fn run() {
                        println(id)
                    }
                }

                data class Point(val x: Int) {
                    fn toString() -> String = "p"
                }

                fn start() {
                    Job(1).run()
                }
                """);
        assertEquals("Cannot rename: `run` of `Job` overrides the member of `java.lang.Runnable`, which renaming it would stop overriding",
                refusal(() -> renames(false).prepare(uri, 3, 8)));
        assertEquals("Cannot rename: `toString` of `Point` overrides the member of `java.lang.Object`, which renaming it would stop "
                + "overriding", refusal(() -> renames(false).prepare(uri, 9, 9)));
        assertEquals("Cannot rename: `hashCode` is a member of `java.lang.Object`, which `Job` would then override",
                refusal(() -> renames(false).rename(uri, 2, 15, "hashCode")));

        write("src/main/java/app/Starter.java", "package app;\n\nclass Starter {\n    void go() { Tasks.start(); }\n}\n");
        workspace.open(List.of(project));
        String reopened = open("src/main/axl/app/Tasks.axl", workspace.document(uri).text);
        assertEquals("Cannot rename: `start` may be used by Java code in Starter.java, which rename does not change",
                refusal(() -> renames(false).prepare(reopened, 12, 4)));
        assertEquals(List.of("Tasks.axl:2:14=key", "Tasks.axl:4:16=key"), edits(renames(false).rename(reopened, 2, 15, "key")));
    }

    private static final String PLAYERS = """
            package app

            data class Player(val room: String, val hp: Int)

            class Counter(val name: String, var step: Int)

            fn heal(p: Player, amount: Int) -> Player = p.withHp(hp = p.hp + amount)

            fn main() {
                val p = Player(room = "hall", hp = 3)
                val q = heal(p, amount = 2).withRoom("cellar")
                println(q.room + Counter(name = "c", step = 1).name)
            }
            """;

    /** `Players.axl:line:character` of the `|` in a snippet of PLAYERS. */
    private static String at(String snippet) {
        int offset = PLAYERS.indexOf(snippet.replace("|", "")) + snippet.indexOf('|');
        int line = (int) PLAYERS.substring(0, offset).chars().filter(c -> c == '\n').count();
        return "Players.axl:" + line + ":" + (offset - PLAYERS.lastIndexOf('\n', offset - 1) - 1);
    }

    private List<String> referencesAt(String uri, String snippet) {
        String[] place = at(snippet).split(":");
        return references(uri, Integer.parseInt(place[1]), Integer.parseInt(place[2]));
    }

    private List<String> renamed(String uri, String snippet, String newName) {
        String[] place = at(snippet).split(":");
        return edits(renames(false).rename(uri, Integer.parseInt(place[1]), Integer.parseInt(place[2]), newName)).stream().sorted().toList();
    }

    @Test
    void findsTheWithersAndLabelsOfAFieldAndTheLabelsOfAParameter() throws Exception {
        String uri = open("src/main/axl/app/Players.axl", PLAYERS);
        List<String> room = List.of(at("val |room"), at("Player(|room ="), at(".|withRoom"), at("q.|room"));
        assertEquals(room, referencesAt(uri, "val |room"));
        assertEquals(room, referencesAt(uri, ".with|Room"));
        assertEquals(room, referencesAt(uri, "Player(|room ="));
        assertEquals(List.of(at("Player, |amount"), at("p.hp + |amount"), at("heal(p, |amount")), referencesAt(uri, "heal(p, |amount"));
        assertEquals(List.of(at("var |step"), at("|step = 1")), referencesAt(uri, "|step = 1"));
    }

    @Test
    void renamesTheWithersAndLabelsOfAFieldAndTheLabelsOfAParameter() throws Exception {
        String uri = open("src/main/axl/app/Players.axl", PLAYERS);
        List<String> room = List.of(at("val |room") + "=place", at("Player(|room =") + "=place", at(".|withRoom") + "=withPlace",
                at("q.|room") + "=place");
        assertEquals(room.stream().sorted().toList(), renamed(uri, "val |room", "place"));
        assertEquals(room.stream().sorted().toList(), renamed(uri, ".with|Room", "withPlace"));
        assertEquals("Cannot rename: `withRoom` is the wither of the field `room`, which renaming it renames: give a name of `with` "
                + "and the new name of the field, such as `withPlace`", refusal(() -> renamed(uri, ".with|Room", "spot")));
        assertEquals(new Range(new Position(10, 32), new Position(10, 40)), renames(false).prepare(uri, 10, 34).getRange());
        assertEquals("withRoom", renames(false).prepare(uri, 10, 34).getPlaceholder());
        assertEquals(List.of(at("val |hp") + "=health", at("withHp(|hp =") + "=health", at("p.|hp +") + "=health",
                at(".|withHp") + "=withHealth", at("\"hall\", |hp =") + "=health").stream().sorted().toList(),
                renamed(uri, "withHp(|hp", "health"));
        assertEquals(List.of(at("Player, |amount") + "=bonus", at("p.hp + |amount") + "=bonus", at("heal(p, |amount") + "=bonus")
                .stream().sorted().toList(), renamed(uri, "Player, |amount", "bonus"));
        assertEquals(List.of(at("var |step") + "=stride", at("|step = 1") + "=stride").stream().sorted().toList(),
                renamed(uri, "|step = 1", "stride"));
    }

    @Test
    void renamesTheFileOfATypeNamedLikeIt() throws Exception {
        String uri = open("src/main/axl/app/Counter.axl", "package app\n\nclass Counter(var count: Int)\n");
        String main = open("src/main/axl/app/Main.axl", "package app\n\nfn main() {\n    println(Counter(1).count)\n}\n");
        assertEquals("Cannot rename: renaming `Counter` renames its file Counter.axl too, which this editor cannot do",
                refusal(() -> renames(false).prepare(main, 3, 13)));
        WorkspaceEdit edit = renames(true).rename(main, 3, 13, "Tally");
        List<String> changes = edit.getDocumentChanges().stream().map(c -> c.isLeft()
                ? Path.of(java.net.URI.create(c.getLeft().getTextDocument().getUri())).getFileName() + " "
                + c.getLeft().getEdits().stream().map(e -> e.getRange().getStart().getLine() + ":" + e.getRange().getStart().getCharacter())
                .toList()
                : "rename " + Path.of(java.net.URI.create(((RenameFile) c.getRight()).getOldUri())).getFileName() + " "
                + Path.of(java.net.URI.create(((RenameFile) c.getRight()).getNewUri())).getFileName()).toList();
        assertEquals(List.of("Counter.axl [2:6]", "Main.axl [3:12]", "rename Counter.axl Tally.axl"), changes.stream().sorted().toList());
        assertEquals(uri, ((RenameFile) edit.getDocumentChanges().getLast().getRight()).getOldUri());
    }
}
