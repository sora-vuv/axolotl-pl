package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.axl.compiler.Options;
import org.axl.compiler.Translator;
import org.axl.compiler.fix.Rewrites;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FixTest {

    private static final String DATA = """
            package app

            data class Item(val name: String, val size: Int)

            interface Named {
                val label: String
            }

            enum Color { RED, GREEN }
            """;

    private static List<Fix.FileResult> fix(Path tmp, Set<Integer> targets, String... files) throws IOException {
        return fix(tmp, targets, Options.DEFAULT, files);
    }

    private static List<Fix.FileResult> fix(Path tmp, Set<Integer> targets, Options options, String... files) throws IOException {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        List<Translation.Input> inputs = new ArrayList<>();
        for (int i = 0; i < files.length; i += 2) {
            Files.writeString(src.resolve(files[i]), files[i + 1]);
            inputs.add(new Translation.Input("app/" + files[i], "app/" + files[i], files[i + 1]));
        }
        var settings = new Fix.Settings(List.of(), List.of(tmp.resolve("src")), options, true, List.of());
        return Fix.run(inputs, targets, settings, Files.createDirectories(tmp.resolve("work")));
    }

    private static List<Fix.FileResult> fix(Path tmp, String main) throws IOException {
        return fix(tmp, Set.of(1), "Data.axl", DATA, "Main.axl", main);
    }

    @Test
    void rewritesWhatTheCompilerReadsAsIntended(@TempDir Path tmp) throws Exception {
        Fix.FileResult result = fix(tmp, """
                package app

                import java.util.Objects

                fn same(a: String, b: String?, c: String) -> Boolean {
                    if (!a.equals(c) && Objects.equals(b, a)) {
                        return a.equals(b)
                    }
                    return false
                }

                fn total(items: java.util.List<Item>, n: Named) -> Int {
                    var sum = 0
                    for (i in items.size() downTo 1) {
                        sum += items.get(i - 1).size()
                    }
                    return sum + n.label().length() + items.getFirst().name().length()
                }
                """).get(1);
        assertEquals("""
                package app

                import java.util.Objects

                fn same(a: String, b: String?, c: String) -> Boolean {
                    if (a != c && b == a) {
                        return a == b
                    }
                    return false
                }

                fn total(items: java.util.List<Item>, n: Named) -> Int {
                    var sum = 0
                    for (i in items.size() downTo 1) {
                        sum += items.get(i - 1).size
                    }
                    return sum + n.label.length() + items.getFirst().name.length()
                }
                """, result.text());
        assertEquals(Map.of(Rewrites.Kind.EQUALS, 2, Rewrites.Kind.OBJECTS, 1, Rewrites.Kind.READ, 3), result.applied());
        assertNull(result.failure());
        // `items.size()` is the method of the list, although a data class has a field of that name.
        assertEquals(List.of("READ 14"), result.refused().stream().map(r -> r.kind() + " " + r.line()).toList());
    }

    @Test
    void dropsTheDiamondWhereTheClassHasTypeParameters(@TempDir Path tmp) throws Exception {
        Fix.FileResult result = fix(tmp, Set.of(1), "Data.axl", DATA + "\ndata class Box<T>(val value: T)\n", "Main.axl", """
                package app

                import java.util.ArrayList
                import java.util.List

                fn names() -> List<String> = ArrayList<>()

                fn wrap(s: String) -> Box<String> = Box<>(s)
                """).get(1);
        assertEquals("""
                package app

                import java.util.ArrayList
                import java.util.List

                fn names() -> List<String> = ArrayList()

                fn wrap(s: String) -> Box<String> = Box(s)
                """, result.text());
        assertEquals(Map.of(Rewrites.Kind.DIAMOND, 2), result.applied());
        assertNull(result.failure());
    }

    @Test
    void readsComponentsOfJavaRecordsAsFields(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Point.java"), "package app;\npublic record Point(int x, String label) {\n    public int twice() { return 2 * x; }\n}\n");
        Path library = Files.createDirectories(tmp.resolve("library/lib"));
        Path libraryJava = library.resolve("Size.java");
        Files.writeString(libraryJava, "package lib;\npublic record Size(int width) {}\n");
        Path classes = Files.createDirectories(tmp.resolve("classes"));
        assertEquals(0, javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", classes.toString(), libraryJava.toString()));
        String main = """
                package app

                import lib.Size

                fn area(p: Point, s: Size) -> Int = p.x() * p.twice() + s.width() + p.label().length()
                """;
        Files.writeString(src.resolve("Main.axl"), main);
        var inputs = List.of(new Translation.Input("app/Main.axl", "app/Main.axl", main));
        var settings = new Fix.Settings(List.of(classes), List.of(tmp.resolve("src")), Options.DEFAULT, true, List.of());
        Fix.FileResult result = Fix.run(inputs, Set.of(0), settings, Files.createDirectories(tmp.resolve("work"))).get(0);
        assertEquals(main.replace("p.x()", "p.x").replace("s.width()", "s.width").replace("p.label()", "p.label"), result.text());
        assertEquals(Map.of(Rewrites.Kind.READ, 3), result.applied());
    }

    @Test
    void writesThreeSignsWhereEqualsComparesThis(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                class Version(val major: Int) {
                    fn equals(other: Object?) -> Boolean {
                        if (this == other) {
                            return true
                        }
                        return other is Version && major == other.major
                    }

                    fn hashCode() -> Int = major

                    fn same(that: Version, name: String) -> Boolean = this == that && name.equals("x")
                }
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(main.replace("this == other", "this === other").replace("this == that && name.equals(\"x\")",
                "this == that && name == \"x\""), result.text());
        assertEquals(Map.of(Rewrites.Kind.IDENTITY, 1, Rewrites.Kind.EQUALS, 1), result.applied());
        assertNull(result.failure());
    }

    @Test
    void putsBackAFileWhoseComparisonOfThisStillFails(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                class Version(val major: Int) {
                    fn equals(other: Object?) -> Boolean {
                        if (this == other) {
                            return true
                        }
                        val same = false
                        same = true
                        return same
                    }
                }
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(main, result.text());
        assertTrue(result.applied().isEmpty());
        assertFalse(result.errors().isEmpty());
    }

    @Test
    void leavesWhatTheCompilerWouldReadAnotherWay(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                fn f(c: Color, m: java.util.Map<String, String>, xs: java.util.List<Item>) -> Int {
                    val red = c.equals(Color.RED)
                    java.util.Collections.unmodifiableMap(m).forEach({ k, v -> println(k.equals(v)) })
                    return xs.size() + xs.getFirst().size()
                }
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(main.replace("xs.getFirst().size()", "xs.getFirst().size"), result.text());
        assertEquals(Map.of(Rewrites.Kind.READ, 1), result.applied());
        assertEquals(List.of("EQUALS 4", "EQUALS 5", "READ 6"), result.refused().stream().map(r -> r.kind() + " " + r.line()).toList());
        assertEquals("`==` would not call `equals` there: an enum constant is compared as Java's `==` does", result.refused().get(0).reason());
        assertEquals("`==` would not call `equals` there: the compiler does not know the types of `k` and `v`", result.refused().get(1).reason());
        assertEquals("the compiler does not read `xs.size` as a field there: `size` is not a field of the type of `xs`, or the "
                + "compiler does not know that type", result.refused().get(2).reason());
    }

    @Test
    void preservesOverloadsAndTheIdentityShortcutOfObjectsEquals(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                import java.util.Objects

                class Label(val text: String) {
                    fn hashCode() -> Int = text.hashCode()
                    fn equals(other: Object?) -> Boolean = other is Label && text == other.text
                    fn equals(other: Label) -> Boolean = text.equalsIgnoreCase(other.text)
                }

                class Counted {
                    fn hashCode() -> Int = 0
                    fn equals(other: Object?) -> Boolean {
                        println("called")
                        return other is Counted
                    }
                }

                fn f(a: Label, b: Label, x: Label?, c: Counted, d: Counted, s: String, t: String, item: Item) {
                    println(Objects.equals(a, b) && a.equals(b)) // the two calls can disagree
                    println(!java.util.Objects.equals(a, b))
                    println(Objects.equals(c, d))
                    println(Objects.equals(x, b))
                    println(Objects.equals(x /* keep */, b))
                    println(Objects.equals(s, t))
                    println(Objects.equals(a, b) && item.name().equals(s))
                }
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertNull(result.failure());
        assertEquals(main.replace("a.equals(b)", "a == b")
                .replace("Objects.equals(x, b)", "x == b")
                .replace("Objects.equals(s, t)", "s == t")
                .replace("item.name().equals(s)", "item.name == s"), result.text());
        assertEquals(Map.of(Rewrites.Kind.EQUALS, 2, Rewrites.Kind.OBJECTS, 2, Rewrites.Kind.READ, 1), result.applied());
        assertEquals(4, result.refused().size());
        assertEquals(0, fix(tmp, result.text()).get(1).count());
    }

    @Test
    void leavesAnImportedNameShadowedByAParameterAlone(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                import java.util.Objects

                class Contrary {
                    fn equals(a: String?, b: String) -> Boolean = false
                }

                fn f(Objects: Contrary, a: String?, b: String) -> Boolean = Objects.equals(a, b)
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(main, result.text());
        assertEquals(1, result.refused().size());
    }

    @Test
    void distinguishesAnInheritedFieldFromTheImportedType(@TempDir Path tmp) throws Exception {
        checkInheritedField(tmp, "src/app");
        checkInheritedField(tmp.resolve("flat"), "src");
    }

    private static void checkInheritedField(Path tmp, String directory) throws Exception {
        Path src = Files.createDirectories(tmp.resolve(directory));
        Files.writeString(src.resolve("Parent.java"), """
                package app;
                public class Parent {
                    public static final Contrary Objects = new Contrary();
                    public static class Contrary {
                        public boolean equals(Object a, Object b) { return false; }
                    }
                }
                """);
        String main = """
                package app

                import java.util.Objects

                class Child : Parent() {
                    fn f(a: String?, b: String) -> Boolean = Objects.equals(a, b)
                }

                fn safe(a: String?, b: String) -> Boolean = Objects.equals(a, b)
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(main.replace("fn safe(a: String?, b: String) -> Boolean = Objects.equals(a, b)",
                "fn safe(a: String?, b: String) -> Boolean = a == b"), result.text());
        assertEquals(1, result.refused().size());
    }

    @Test
    void followsAJavaSuperclassToAFieldInAnotherAxolotlFile(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Bridge.java"), "package app; public class Bridge extends Parent {}");
        String parent = """
                package app

                class Parent {
                    val Objects: Contrary = Contrary()
                }

                class Contrary {
                    fn equals(a: String?, b: String) -> Boolean = false
                }
                """;
        String main = """
                package app

                import java.util.Objects

                class Child : Bridge() {
                    fn f(a: String?, b: String) -> Boolean = Objects.equals(a, b)
                }

                fn safe(a: String?, b: String) -> Boolean = Objects.equals(a, b)
                """;
        Fix.FileResult result = fix(tmp, Set.of(1), Options.DEFAULT.withAllOpen(List.of("app.Parent")),
                "Parent.axl", parent, "Main.axl", main).get(1);
        assertEquals(main.replace("fn safe(a: String?, b: String) -> Boolean = Objects.equals(a, b)",
                "fn safe(a: String?, b: String) -> Boolean = a == b"), result.text());
        assertEquals(1, result.refused().size());
    }

    @Test
    void doesNotRelyOnARecoveredBindingWithAMissingSuperclass(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                import java.util.Objects

                class Child : Missing() {
                    fn f(a: String?, b: String) -> Boolean = Objects.equals(a, b)
                }
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(main, result.text());
        assertEquals(1, result.refused().size());
    }

    @Test
    void doesNotTurnBoxingAndArrayIdentityIntoOtherComparisons(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                import java.util.Objects

                fn f(n: Int, m: Long, x: Double, y: Double, a: ByteArray, b: ByteArray) {
                    println(Objects.equals(n, m))
                    println(Objects.equals(x, y))
                    println(Objects.equals(a, b))
                    println(java.util.Arrays.equals(a, b))
                }
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(main, result.text());
        assertEquals(3, result.refused().size());
    }

    @Test
    void saysInTheTermsOfTheCodeWhyAComparisonStaysJavas(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                fn f(c: Color, d: Double, e: Double, ln: Long?, i: Int, s: String, xs: java.util.List<Item>) {
                    println(c.equals(Color.RED))
                    println(d.equals(e))
                    println(java.util.Objects.equals(ln, 3))
                    println(s.equals(null))
                    println(i.equals(i))
                    println(java.util.Collections.emptyList().get(0).equals(java.util.Collections.emptyList().get(1)))
                }
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(main, result.text());
        assertEquals(List.of(
                "`==` would not call `equals` there: an enum constant is compared as Java's `==` does",
                "`==` would not call `equals` there: floating point numbers are compared as numbers: `NaN` is not equal to itself, "
                        + "and `0.0` equals `-0.0`",
                "`==` would not call `equals` there: an `Int` next to a `Long?` is written as a `Long` there, which `equals` does not do",
                "`==` would not call `equals` there: `null` is compared as Java's `==` does",
                "`==` would not call `equals` there: numbers that cannot be null are compared as numbers",
                "`==` would not call `equals` there: the compiler does not know the types of `java.util.Collections.emptyList().get(0)` and "
                        + "`java.util.Collections.emptyList().get(1)`"),
                result.refused().stream().map(Fix.Refusal::reason).toList());
        assertTrue(result.refused().stream().noneMatch(r -> r.reason().contains("Java would") || r.reason().contains("Nulls.")),
                result.refused().toString());
    }

    @Test
    void readsTheFieldsOfOkAndErrWhetherOrNotTheModuleDeclaresFieldsOfThoseNames(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                fn parse(s: String) -> Result<Item, String> {
                    if (s.isEmpty()) {
                        return Err("empty")
                    }
                    return Ok(Item(s, s.length()))
                }

                fn main() {
                    val q = parse("x")
                    if (q is Err) {
                        println(q.error())
                        return
                    }
                    println(q.value().size())
                }
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(main.replace("q.error()", "q.error").replace("q.value().size()", "q.value.size"), result.text());
        assertEquals(Map.of(Rewrites.Kind.READ, 3), result.applied());
        assertEquals(List.of(), result.refused());
    }

    @Test
    void rewritesTheComparisonOfTheResultsOfJavaMethodsWhoseTypeArgumentsTheReceiverTells(@TempDir Path tmp) throws Exception {
        Fix.FileResult result = fix(tmp, """
                package app

                fn f(m: java.util.Map<String, Int>, o: java.util.Optional<Int>) -> Boolean {
                    for (e in m.entrySet()) {
                        for (g in m.entrySet()) {
                            println(e.getValue().equals(g.getValue()))
                        }
                    }
                    return java.util.Optional.of(1000).get().equals(o.get())
                }
                """).get(1);
        assertEquals("""
                package app

                fn f(m: java.util.Map<String, Int>, o: java.util.Optional<Int>) -> Boolean {
                    for (e in m.entrySet()) {
                        for (g in m.entrySet()) {
                            println(e.getValue() == g.getValue())
                        }
                    }
                    return java.util.Optional.of(1000).get() == o.get()
                }
                """, result.text());
        assertEquals(Map.of(Rewrites.Kind.EQUALS, 2), result.applied());
        assertEquals(List.of(), result.refused());
    }

    @Test
    void rewritesTheComparisonOfTheParametersOfALambdaAJavaMethodTakes(@TempDir Path tmp) throws Exception {
        Fix.FileResult result = fix(tmp, """
                package app

                fn f(m: java.util.Map<String, String>, xs: java.util.List<Item>) -> Boolean {
                    m.forEach({ k, v -> println(k.equals(v)) })
                    return xs.stream().anyMatch({ a -> xs.stream().anyMatch({ b -> a.name().equals(b.name()) }) })
                }
                """).get(1);
        assertEquals("""
                package app

                fn f(m: java.util.Map<String, String>, xs: java.util.List<Item>) -> Boolean {
                    m.forEach({ k, v -> println(k == v) })
                    return xs.stream().anyMatch({ a -> xs.stream().anyMatch({ b -> a.name == b.name }) })
                }
                """, result.text());
        assertEquals(Map.of(Rewrites.Kind.EQUALS, 2, Rewrites.Kind.READ, 2), result.applied());
        assertEquals(List.of(), result.refused());
    }

    @Test
    void tellsTheSitesOfOneLineApart(@TempDir Path tmp) throws Exception {
        Fix.FileResult result = fix(tmp, """
                package app

                fn f(a: Item, b: Item, xs: java.util.List<Item>) -> Int = a.size() + xs.size() + b.size()
                """).get(1);
        assertTrue(result.text().contains("= a.size + xs.size() + b.size\n"), result.text());
        assertEquals(Map.of(Rewrites.Kind.READ, 2), result.applied());
        assertEquals(1, result.refused().size());
        assertEquals(3, result.refused().getFirst().line());
        String line = result.text().lines().toList().get(2);
        assertEquals(line.indexOf("xs.size()") + 4, result.refused().getFirst().column());
    }

    @Test
    void rewritesTheComparisonsAndReadsAroundANarrowedValueOfAnotherFilesType(@TempDir Path tmp) throws Exception {
        List<Fix.FileResult> results = fix(tmp, Set.of(3), "Decl.axl", """
                package app

                sealed interface Decl { val name: String }
                data class Impl(val name: String) : Decl
                """, "SourceFile.axl", """
                package app

                data class SourceFile(val className: String, val decls: java.util.List<Decl>)
                """, "Data.axl", DATA, "Checker.axl", """
                package app

                class Checker(val file: SourceFile) {
                    fn f() -> Boolean {
                        for (decl in file.decls()) {
                            if (decl is Decl.Impl && decl.name().equals(file.className())) {
                                return true
                            }
                        }
                        return false
                    }
                }
                """);
        Fix.FileResult result = results.get(3);
        // `Decl.Impl` is a type of another file, known as an imported one is, so `decl.name` is read as its field.
        assertTrue(result.text().contains("for (decl in file.decls) {"), result.text());
        assertTrue(result.text().contains("if (decl is Decl.Impl && decl.name == file.className) {"), result.text());
        assertEquals(Map.of(Rewrites.Kind.EQUALS, 1, Rewrites.Kind.READ, 3), result.applied());
        assertTrue(result.refused().isEmpty());
    }

    @Test
    void rewritesOnlyTheTargetsAndReadsTheOthersAsContext(@TempDir Path tmp) throws Exception {
        String other = """
                package app

                fn g(a: Item) -> Int = a.size()
                """;
        List<Fix.FileResult> results = fix(tmp, Set.of(2), "Data.axl", DATA, "Other.axl", other, "Main.axl", """
                package app

                fn f(a: Item) -> Int = a.size()
                """);
        assertEquals(other, results.get(1).text());
        assertEquals(Map.of(), results.get(1).applied());
        assertEquals("package app\n\nfn f(a: Item) -> Int = a.size\n", results.get(2).text());
    }

    @Test
    void leavesAFileWithErrorsAlone(@TempDir Path tmp) throws Exception {
        String broken = "package app\n\nfn f(a: Item) -> Int = a.size() +\n\nfn g(a: Item) -> Int = a.size()\n";
        List<Fix.FileResult> results = fix(tmp, Set.of(1, 2), "Data.axl", DATA, "Main.axl", broken, "Other.axl",
                "package app\n\nfn h(a: Item) -> Int = a.size()\n");
        assertEquals(broken, results.get(1).text());
        assertEquals(1, results.get(1).errors().size());
        assertEquals(Map.of(), results.get(1).applied());
        // The file around it is fixed, as far as the compiler can read the others.
        assertEquals(Map.of(), results.get(0).applied());
        assertEquals(Map.of(Rewrites.Kind.READ, 1), results.get(2).applied());
    }

    @Test
    void keepsLineEndsAndTheByteOrderMark(@TempDir Path tmp) throws Exception {
        String main = "﻿package app\r\n\r\nfn f(a: Item) -> Int = a.size()\r\n";
        assertEquals("﻿package app\r\n\r\nfn f(a: Item) -> Int = a.size\r\n", fix(tmp, main).get(1).text());
    }

    @Test
    void makesNoChangeToAFileWithNothingToRewrite(@TempDir Path tmp) throws Exception {
        String main = "package app\n\nfn f(a: Item) -> Int = a.size\n";
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(main, result.text());
        assertEquals(0, result.count());
        assertFalse(result.applied().containsValue(1));
    }

    @Test
    void fixesAFileAgainWithoutChangingIt(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                fn f(xs: java.util.List<Item>, y: String) -> Boolean {
                    return xs.stream().anyMatch({ it.name().equals(y) }) && xs.getFirst().name().equals(y)
                }
                """;
        Fix.FileResult once = fix(tmp, main).get(1);
        assertNotNull(once.text());
        assertTrue(once.count() >= 2, once.text());
        Fix.FileResult twice = fix(tmp.resolve("again"), once.text()).get(1);
        assertEquals(once.text(), twice.text());
        assertEquals(0, twice.count());
    }

    @Test
    void aRemainingLoopKeepsItsWarningWhenASiblingChanges(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                fn f() {
                    for (a in 1 downTo 0) { println(a) }
                    for (b in 1 downTo 0) {}
                }
                """;
        var result = fix(tmp, main).get(1);
        assertNull(result.failure());
        assertEquals(main.replace("a in 1 downTo 0) {", "j in 0..1) { val a = 1 - j;"), result.text());
        assertEquals(0, fix(tmp.resolve("again"), result.text()).get(1).count());
    }

    @Test
    void fixesAllNestedLoopsInOneRun(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                fn f() {
                    for (a in 1 downTo 0) {
                        for (b in 1 downTo 0) {
                            for (c in 1 downTo 0) {
                                for (d in 1 downTo 0) {
                                    for (e in 1 downTo 0) {
                                        for (f in 1 downTo 0) {
                                            println(a + b + c + d + e + f)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                """;
        Fix.FileResult once = fix(tmp, main).get(1);
        assertEquals(Map.of(Rewrites.Kind.COUNT, 6), once.applied(), once.text());
        assertFalse(once.text().contains("downTo"));
        Fix.FileResult twice = fix(tmp.resolve("again"), once.text()).get(1);
        assertEquals(once.text(), twice.text());
        assertEquals(0, twice.count());
    }

    @Test
    void keepsTheSingleReadOfAMutableLoopBound(@TempDir Path tmp) throws Exception {
        String main = """
                package app

                fn main() {
                    var n = 3
                    for (i in n downTo 1) {
                        println(i)
                        n -= 1
                    }
                    for (i in 3 downTo /* keep the first page */ 1) { println(i) }
                }
                """;
        Fix.FileResult result = fix(tmp, main).get(1);
        assertEquals(List.of(), result.errors());
        assertEquals(main, result.text());
        assertEquals(0, result.count());
    }

    @Test
    void refusesARewriteOfALoopWhoseCounterTheCodeUses(@TempDir Path tmp) throws Exception {
        Fix.FileResult result = fix(tmp, """
                package app

                fn f() -> Int {
                    var sum = 0
                    for (i in 5 downTo 0) {
                        val j = i * 2
                        sum += j
                    }
                    return sum
                }
                """).get(1);
        assertTrue(result.text().contains("for (k in 0..5) {\n        val i = 5 - k\n        val j = i * 2\n"), result.text());
    }

    /** The module as the compiler translates it, with a line added at the top of the Java of the files for which changes says so. */
    private static Fix.Translating unreliable(Path tmp, java.util.function.IntPredicate call, java.util.function.Predicate<String> changes) {
        int[] calls = {0};
        return (texts, output) -> {
            boolean goesWrong = call.test(++calls[0]);
            List<Translator.Result> results = Translation.run(texts, List.of(), Options.DEFAULT, RuntimeClasspath.entries(),
                    List.of(tmp.resolve("src")), output, true, List.of());
            List<Translator.Result> changed = new ArrayList<>();
            for (int i = 0; i < results.size(); i++) {
                Translator.Result result = results.get(i);
                changed.add(result.unit() == null || !goesWrong || !changes.test(texts.get(i).text()) ? result : new Translator.Result(
                        result.unit().withJavaSource("int changed = 0;\n" + result.unit().javaSource()), result.diagnostics(), result.draft()));
            }
            return changed;
        };
    }

    private static List<Fix.FileResult> fixWith(Path tmp, Fix.Translating translating, String main) throws IOException {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Data.axl"), DATA);
        List<Translation.Input> inputs = List.of(new Translation.Input("app/Data.axl", "app/Data.axl", DATA),
                new Translation.Input("app/Main.axl", "app/Main.axl", main));
        var settings = new Fix.Settings(List.of(), List.of(tmp.resolve("src")), Options.DEFAULT, true, List.of());
        return Fix.run(inputs, Set.of(1), settings, Files.createDirectories(tmp.resolve("work")), translating);
    }

    @Test
    void leavesAFileWhoseJavaChangesWhereNoRewriteIs(@TempDir Path tmp) throws Exception {
        String main = "package app\n\nfn f(a: Item, b: String) -> Boolean = a.name().equals(b)\n";
        Fix.FileResult result = fixWith(tmp, unreliable(tmp, call -> true, text -> !text.equals(main)), main).get(1);
        assertEquals(main, result.text());
        assertEquals(Map.of(), result.applied());
        assertEquals(2, result.refused().size());
        assertTrue(result.refused().getFirst().reason().startsWith("the compiler translates line"), result.refused().getFirst().reason());
    }

    @Test
    void leavesAFileWhoseRewritesDoNotHoldTogether(@TempDir Path tmp) throws Exception {
        String main = "package app\n\nfn f(a: Item, b: String) -> Boolean = a.name().equals(b)\n";
        // The rewrites hold in every test of them, except in the test of all that were made, which is the third and then every
        // second translation.
        Fix.FileResult result = fixWith(tmp, unreliable(tmp, call -> call >= 3 && call % 2 == 1, text -> !text.equals(main)), main).get(1);
        assertEquals(main, result.text());
        assertEquals(Map.of(), result.applied());
        assertNotNull(result.failure());
        assertTrue(result.failure().startsWith("the rewritten file is translated differently from the file"), result.failure());
    }
}
