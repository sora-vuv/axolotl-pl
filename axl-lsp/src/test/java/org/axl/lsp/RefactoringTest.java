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
    void keepsBoundReferencesSeparateFromLocalsInAnotherPackage() throws Exception {
        String invoice = open("src/main/axl/billing/Invoice.axl", """
                package billing

                data class Invoice(val total: Int, val net: Int)
                """);
        String main = open("src/main/axl/app/Main.axl", """
                package app

                import billing.Invoice
                import java.util.function.IntSupplier

                fn main() {
                    val invoice = Invoice(120, 100)
                    val total = 20
                    val read: IntSupplier = invoice::total
                    println(read.getAsInt() + total)
                }
                """);
        assertEquals(List.of("Invoice.axl:2:23"), places(new Definitions(workspace).definition(main, 8, 38)));
        assertEquals(List.of("Main.axl:7:8", "Main.axl:9:30"), references(main, 7, 9));
        assertEquals(List.of("Invoice.axl:2:23", "Main.axl:8:37"), references(main, 8, 38));
        assertEquals(List.of("Main.axl:7:8=net", "Main.axl:9:30=net"), edits(renames(false).rename(main, 7, 9, "net")));
        List<String> field = List.of("Invoice.axl:2:23=gross", "Main.axl:8:37=gross");
        assertEquals(field, edits(renames(false).rename(invoice, 2, 24, "gross")).stream().sorted().toList());
        assertEquals(field, edits(renames(false).rename(main, 8, 38, "gross")).stream().sorted().toList());
        assertTrue(refusal(() -> renames(false).rename(main, 8, 38, "net")).contains("has a member named `net`"));
    }

    @Test
    void followsUnboundAccessorsAndBoundWithersAlongsideOrdinaryAccesses() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                import java.util.function.IntFunction
                import java.util.function.ToIntFunction

                data class Invoice(val total: Int)
                fn printInvoice(invoice: Invoice) {
                    val read: ToIntFunction<Invoice> = Invoice::total
                    val copy: IntFunction<Invoice> = invoice::withTotal
                    val sum = invoice.total
                    println(read.applyAsInt(copy.apply(sum)))
                }
                """);
        assertEquals(List.of("Main.axl:5:23=gross", "Main.axl:7:48=gross", "Main.axl:8:46=withGross", "Main.axl:9:22=gross"),
                edits(renames(false).rename(uri, 8, 47, "withGross")));
        assertEquals(List.of("Main.axl:9:8=total", "Main.axl:10:39=total"), edits(renames(false).rename(uri, 9, 9, "total")));
    }

    @Test
    void matchesSplitReferencesByReceiverEvenWhenTheNextReceiverIsOnTheSameLine() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                import java.util.function.IntSupplier

                data class A(val total: Int)
                data class B(val total: Int)
                data class C(val total: Int)
                fn add(a: IntSupplier, b: IntSupplier, c: IntSupplier) -> Int = a.getAsInt() + b.getAsInt() + c.getAsInt()
                fn sum(a: A, b: B, c: C) -> Int = add(a::
                    total, b::
                    total, c
                    ::total)
                fn sample() -> Int = add(A(1
                    )::total, B(2
                    )::total, C(3
                    )::total)
                """);
        assertEquals(List.of("Main.axl:4:17"), places(new Definitions(workspace).definition(uri, 9, 5)));
        assertEquals(List.of("Main.axl:5:17"), places(new Definitions(workspace).definition(uri, 10, 5)));
        assertEquals(List.of("Main.axl:6:17"), places(new Definitions(workspace).definition(uri, 11, 7)));
        assertEquals(List.of("Main.axl:4:17"), places(new Definitions(workspace).definition(uri, 13, 8)));
        assertEquals(List.of("Main.axl:5:17"), places(new Definitions(workspace).definition(uri, 14, 8)));
        assertEquals(List.of("Main.axl:6:17"), places(new Definitions(workspace).definition(uri, 15, 8)));
        assertEquals(List.of("Main.axl:5:17=gross", "Main.axl:10:4=gross", "Main.axl:14:7=gross"),
                edits(renames(false).rename(uri, 5, 18, "gross")));
    }

    @Test
    void selectsOverloadedReferencesByFunctionalInterfaceAlongsideCalls() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                import java.util.function.IntSupplier
                import java.util.function.IntUnaryOperator

                data class Rate(val value: Int) {
                    fn value(extra: Int) -> Int = value + extra
                }
                fn add(a: IntSupplier, b: IntUnaryOperator, n: Int) -> Int = a.getAsInt() + b.applyAsInt(n)
                fn both(r: Rate) -> Int = add(r::value, r::value, r.value(2))
                """);
        assertEquals(List.of("Main.axl:6:7", "Main.axl:9:43", "Main.axl:9:52"), references(uri, 9, 44));
        assertEquals(List.of("Main.axl:6:7=adjust", "Main.axl:9:43=adjust", "Main.axl:9:52=adjust"),
                edits(renames(false).rename(uri, 9, 44, "adjust")));
        assertEquals(List.of("Main.axl:5:20"), places(new Definitions(workspace).definition(uri, 9, 34)));
    }

    @Test
    void distinguishesStaticReferencesAndUnrelatedJavaMethodsFromLocals() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                import java.util.function.IntSupplier
                import java.util.function.IntUnaryOperator

                fn length(n: Int) -> Int = n + 1
                fn length(s: String) -> Int = s.length()
                fn example(s: String) {
                    val size = 1
                    val read: IntSupplier = s::length
                    val bump: IntUnaryOperator = Main::length
                    println(bump.applyAsInt(size) + read.getAsInt())
                }
                """);
        assertEquals(List.of("Main.axl:5:3", "Main.axl:10:39"), references(uri, 10, 40));
        assertEquals(List.of("Main.axl:5:3=increment", "Main.axl:10:39=increment"),
                edits(renames(false).rename(uri, 5, 4, "increment")));
        assertEquals(List.of(), places(new Definitions(workspace).definition(uri, 9, 36)));
    }

    @Test
    void followsPrivateFunctionsHeldBesideAnInterface() throws Exception {
        String uri = open("src/main/axl/app/Config.axl", """
                package app
                import java.util.stream.Stream
                interface Config {}
                private data class Option(val name: String)
                private fn decorate(s: String) -> String = "[" + s + "]"
                fn example() -> String {
                    val values = Stream.of("a").map(Config::decorate).toList()
                    return values.getFirst() + Config.decorate("b")
                }
                """);
        assertEquals(List.of("Config.axl:4:11", "Config.axl:6:44", "Config.axl:7:38"), references(uri, 6, 45));
        assertEquals(List.of("Config.axl:4:11=wrap", "Config.axl:6:44=wrap", "Config.axl:7:38=wrap"),
                edits(renames(false).rename(uri, 4, 12, "wrap")));
    }

    @Test
    void followsAReferenceToAnOverloadInJavaSource() throws Exception {
        write("src/main/java/app/Tax.java", """
                package app;
                public class Tax {
                    public static int rate(int amount) { return amount / 5; }
                    public static double rate(double amount) { return amount / 5; }
                }
                """);
        workspace.open(List.of(project));
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                import java.util.function.IntUnaryOperator

                fn charge(rate: Int) -> Int {
                    val tax: IntUnaryOperator = Tax::rate
                    return tax.applyAsInt(rate)
                }
                """);
        assertEquals(List.of("Tax.java:2:22"), places(new Definitions(workspace).definition(uri, 5, 38)));
        String hover = new Hovers(workspace).hover(uri, 5, 38).getContents().getRight().getValue();
        assertTrue(hover.contains("fn rate(amount: Int) -> Int"), hover);
        assertEquals(List.of("Main.axl:4:10=price", "Main.axl:6:26=price"), edits(renames(false).rename(uri, 4, 11, "price")));
    }

    @Test
    void refusesReorderedReferencesFromDeclarationsSharingOneSourceLine() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app
                import java.util.function.IntSupplier
                data class A(val total: Int)
                data class B(val total: Int)
                fn fromA(a: A) -> IntSupplier = a::total; data class Main(val n: Int) { fn fromB(b: B) -> IntSupplier = b::total }
                """);
        assertEquals(List.of(), places(new Definitions(workspace).definition(uri, 4, 36)));
        assertEquals(List.of(), places(new Definitions(workspace).definition(uri, 4, 108)));
        for (int line : List.of(2, 3)) {
            assertEquals("Cannot rename: the target of the method reference at Main.axl:5 is not known",
                    refusal(() -> renames(false).rename(uri, line, 18, "gross")));
        }
    }

    @Test
    void refusesUnresolvedMethodReferencesWithoutTreatingThemAsLocalNames() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                import java.util.function.IntSupplier

                data class Rate(val value: Int)
                fn example(value: Int) {
                    val read: IntSupplier = missing::value
                    println(value + read.getAsInt())
                }
                """);
        assertEquals(List.of(), places(new Definitions(workspace).definition(uri, 6, 38)));
        assertEquals(List.of("Main.axl:5:11=amount", "Main.axl:7:12=amount"), edits(renames(false).rename(uri, 5, 12, "amount")));
        assertEquals("Cannot rename: the target of the method reference at Main.axl:7 is not known",
                refusal(() -> renames(false).rename(uri, 4, 21, "amount")));
    }

    @Test
    void findsAndRenamesOnlyTheChosenOverloadOnBothSidesOfAnInterface() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                interface Formatter {
                    fn render(n: Int) -> String
                    fn render(text: String) -> String
                }
                class Labels : Formatter {
                    fn render(text: String) -> String = text
                    fn render(n: Int) -> String = "" + n
                }
                fn printBoth(f: Formatter, labels: Labels) {
                    println(f.render(1))
                    println(f.render("a"))
                    println(labels.render(2))
                    println(labels.render("b"))
                }
                """);
        List<String> numbers = List.of("Main.axl:11:14", "Main.axl:13:19");
        assertEquals(numbers, places(new References(workspace).references(uri, 3, 8, false)));
        assertEquals(numbers, places(new References(workspace).references(uri, 13, 20, false)));
        assertEquals(List.of("Main.axl:3:7=number", "Main.axl:8:7=number", "Main.axl:11:14=number", "Main.axl:13:19=number"),
                edits(renames(false).rename(uri, 3, 8, "number")));
        assertEquals(List.of("Main.axl:4:7=describe", "Main.axl:7:7=describe", "Main.axl:12:14=describe", "Main.axl:14:19=describe"),
                edits(renames(false).rename(uri, 7, 8, "describe")));
        workspace.update(uri, "\n" + workspace.document(uri).text);
        assertEquals(List.of("Main.axl:12:14", "Main.axl:14:19"), places(new References(workspace).references(uri, 4, 8, false)));
    }

    @Test
    void followsGenericOverridesThroughAnIntermediateInterfaceAndKeepsOtherContractsSeparate() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                interface Formatter<T> {
                    fn render(value: T) -> String
                }
                interface Textual : Formatter<String>
                interface Numeric {
                    fn render(n: Int) -> String
                }
                class Labels : Textual, Numeric {
                    fn render(n: Int) -> String = "" + n
                    fn render(value: String) -> String = value
                }
                fn format(f: Textual) -> String = f.render("a")
                """);
        assertEquals(List.of("Main.axl:3:7=text", "Main.axl:11:7=text", "Main.axl:13:36=text"),
                edits(renames(false).rename(uri, 11, 8, "text")));
        assertEquals(List.of("Main.axl:7:7=number", "Main.axl:10:7=number"), edits(renames(false).rename(uri, 7, 8, "number")));
    }

    @Test
    void keepsAnInheritedOverloadSeparateFromTheAccessorOfADataClass() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                interface Named {
                    fn name(prefix: String) -> String = prefix + name()
                    fn name() -> String
                }
                data class Item(val name: String) : Named
                fn display(item: Item) -> String = item.name("a") + item.name
                """);
        assertEquals(List.of("Main.axl:3:7=displayName", "Main.axl:7:40=displayName"),
                edits(renames(false).rename(uri, 3, 8, "displayName")));
        assertEquals(List.of("Main.axl:3:49=title", "Main.axl:4:7=title", "Main.axl:6:20=title", "Main.axl:7:57=title"),
                edits(renames(false).rename(uri, 6, 21, "title")));
    }

    @Test
    void keepsADataClassMethodSeparateFromItsFieldOfTheSameName() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                interface Named {
                    fn name() -> String
                    fn name(prefix: String) -> String
                }
                data class Item(val name: String) : Named {
                    fn name(prefix: String) -> String = prefix + name
                }
                fn display(item: Item) -> String = item.name("a") + item.name
                """);
        assertEquals(List.of("Main.axl:4:7=displayName", "Main.axl:7:7=displayName", "Main.axl:9:40=displayName"),
                edits(renames(false).rename(uri, 4, 8, "displayName")));
    }

    @Test
    void refusesAmbiguousOverloadRenamesOnlyOnTheAffectedReceiver() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                interface Text {
                    fn render(s: String) -> String = s
                    fn render(n: Int) -> String
                }
                class Labels : Text {
                    fn render(n: Int) -> String = "" + n
                }
                class Other {
                    fn render(n: Int) -> String = "" + n
                }
                fn display(labels: Labels) -> String = labels.render(missing)
                """);
        String error = "Cannot rename: the overload of `render` at Main.axl:13 is not known";
        assertEquals(error, refusal(() -> renames(false).rename(uri, 3, 8, "text")));
        assertEquals(error, refusal(() -> renames(false).rename(uri, 7, 8, "number")));
        assertEquals(List.of("Main.axl:10:7=number"), edits(renames(false).rename(uri, 10, 8, "number")));
    }

    @Test
    void distinguishesOverloadsAndNestedCallsOnTheSameLine() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                interface Formatter { fn render(n: Int) -> String; fn render(s: String) -> String }
                class Labels : Formatter {
                    fn render(s: String) -> String = s
                    fn render(n: Int) -> String = "" + n
                }
                fn format(f: Formatter, x: Labels) -> String = x.render(f.render(1)) + f.render("a")
                """);
        assertEquals(List.of("Main.axl:2:25=number", "Main.axl:5:7=number", "Main.axl:7:58=number"),
                edits(renames(false).rename(uri, 2, 26, "number")));
        assertEquals(List.of("Main.axl:2:54=text", "Main.axl:4:7=text", "Main.axl:7:49=text",
                "Main.axl:7:73=text"),
                edits(renames(false).rename(uri, 7, 50, "text")));
    }

    @Test
    void usesTheOverloadJavacSelectedBeforeAndAfterBoxing() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                interface Store<T> {
                    fn put(value: T) -> String
                }
                class Ints : Store<Int> {
                    fn put(value: Long) -> String = "long " + value
                    fn put(value: Int) -> String = "int " + value
                    fn forward(n: Int) -> String = put(n)
                }
                class Mirror(val target: Ints) : Store<Int> {
                    fn put(value: Int) -> String = target.put(value)
                }
                fn format(ints: Ints, store: Store<Int>) -> String = ints.put(1) + store.put(2) + ints.put(3L)
                """);
        assertEquals(List.of("Main.axl:3:7=save", "Main.axl:7:7=save", "Main.axl:11:7=save",
                "Main.axl:11:42=save", "Main.axl:13:73=save"),
                edits(renames(false).rename(uri, 3, 8, "save")));
        assertEquals(List.of("Main.axl:6:7=wide", "Main.axl:8:35=wide", "Main.axl:13:58=wide",
                "Main.axl:13:87=wide"),
                edits(renames(false).rename(uri, 6, 8, "wide")));
    }

    @Test
    void resolvesPrivateOverloadsWithinTypesOfTheirFileWithoutOfferingThemOutside() throws Exception {
        String uri = open("src/main/axl/app/Main.axl", """
                package app

                interface Store<T> {
                    fn put(value: T) -> String
                }

                class Ints : Store<Int> {
                    private fn put(value: Long) -> String = "long " + value
                    fn put(value: Int) -> String = "int " + value
                    fn forward() -> String = this.put(1)
                    fn bare() -> String = put(2)
                }

                class Peer { fn forward(ints: Ints) -> String = ints.put(4) }

                fn main() {
                    val ints = Ints()
                    val store: Store<Int> = ints
                    println(store.put(3))
                    println(ints.forward())
                    println(ints.bare())
                    println(Peer().forward(ints))
                }
                """);
        List<String> hidden = List.of("Main.axl:7:15");
        assertEquals(hidden, places(new Definitions(workspace).definition(uri, 9, 35)));
        assertEquals(hidden, places(new Definitions(workspace).definition(uri, 10, 27)));
        assertEquals(hidden, places(new Definitions(workspace).definition(uri, 13, 54)));
        assertEquals(List.of("Main.axl:3:7=save", "Main.axl:8:7=save", "Main.axl:18:18=save"),
                edits(renames(false).rename(uri, 3, 8, "save")));
        assertEquals(List.of("Main.axl:7:15=wide", "Main.axl:9:34=wide", "Main.axl:10:26=wide", "Main.axl:13:53=wide"),
                edits(renames(false).rename(uri, 7, 16, "wide")));
        assertEquals(List.of("put(Integer value)"), new Completions(workspace).complete(uri, 19, 17).stream()
                .map(item -> item.getLabel()).filter(label -> label.startsWith("put(")).toList());
    }

    @Test
    void choosesTheAccessibleOverloadInAnotherFileEvenWhenThePrivateParameterLooksCloser() throws Exception {
        String types = open("src/main/axl/app/Types.axl", """
                package app

                interface Store {
                    fn put(n: Long) -> String
                }

                class Ints : Store {
                    fn put(n: Long) -> String = "long " + n
                    private fn put(n: Int) -> String = "int " + n
                    fn forward() -> String = put(2)
                }
                """);
        String main = open("src/main/axl/app/Main.axl", """
                package app

                fn run(x: Types.Ints) -> String = x.put(1)
                """);
        List<String> visible = List.of("Types.axl:7:7");
        assertEquals(visible, places(new Definitions(workspace).definition(main, 2, 37)));
        assertEquals(List.of("Main.axl:2:36=save", "Types.axl:3:7=save", "Types.axl:7:7=save"),
                edits(renames(false).rename(types, 3, 8, "save")).stream().sorted().toList());
        assertEquals(List.of("Types.axl:8:15=hidden", "Types.axl:9:29=hidden"),
                edits(renames(false).rename(types, 8, 16, "hidden")));
        workspace.update(main, workspace.document(main).text.replace("put(1)", "put(missing)"));
        assertEquals(visible, places(new Definitions(workspace).definition(main, 2, 37)));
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
