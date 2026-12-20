package org.axl.compiler;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class TranslatorTest {

    private static final String PARSE = """
            package util

            fn parse(s: String) -> Result<Int, String> =
                attempt Integer.parseInt(s) else e -> "not a number: " + s

            fn doubled(s: String) -> Result<Int, String> {
                val n = try parse(s)
                return Ok(n * 2)
            }
            """;

    @Test
    void dependentBoundsKeepTheirOwnNullnessInEitherOrder() {
        String source = """
                package app
                import java.util.List
                data class Entry<Id, Key : Id>(val key: Key)
                data class Row<Key : Id, Id>(val keys: List<List<Key>>)
                data class OptionalRow<Id, Key : Id?>(val keys: List<List<Key>>)
                interface Index<Id> {
                    fn find<Key : Id>(key: Key) -> Int
                    fn code<Key : Id>(key: Key) -> Int = key.hashCode()
                }
                fn code<Id, Key : Id>(key: Key) -> Int = key.hashCode()
                fn reverse<Key : Id, Id>(key: Key) -> Int = key.hashCode()
                fn size<Id, Key : Id?>(key: Key) -> Int = key?.hashCode() ?: 0
                """;
        Translator.Result result = Translator.translate("app/Api.axl", "Api.axl", source);
        assertFalse(result.hasErrors(), result.diagnostics().toString());
        String java = result.unit().javaSource();
        assertEquals(6, java.lines().filter(line -> line.contains("Key extends @org.jspecify.annotations.NonNull Id")).count(), java);
        assertEquals(2, java.lines().filter(line -> line.contains("Key extends @Nullable Id")).count(), java);
        assertEquals(4, java.lines().filter(line -> line.contains("Nulls.param(key, \"key\");")).count(), java);
        assertTrue(java.contains("Nulls.nested(keys, \"keys\", Checks$Row.keys);"), java);
        assertTrue(java.contains("Nulls.elements(keys, \"keys\");"), java);
        Translator.Result unchecked = Translator.translate("app/Api.axl", "Api.axl", source, new Options(false, false));
        assertFalse(unchecked.hasErrors(), unchecked.diagnostics().toString());
        String withoutChecks = unchecked.unit().javaSource();
        assertFalse(withoutChecks.contains("Nulls.param("), withoutChecks);
        assertFalse(withoutChecks.contains("Nulls.nested("), withoutChecks);
        assertFalse(withoutChecks.contains("Nulls.elements("), withoutChecks);
        assertTrue(withoutChecks.contains("Key extends @org.jspecify.annotations.NonNull Id"), withoutChecks);
    }

    @Test
    void nestedChecksAreSharedAndShallowChecksStayInline() {
        String source = """
                package app
                import java.util.List
                data class Grid(val cells: List<List<String>>, val labels: List<List<Int>?>?,
                                val comments: List<List<String?>>)
                """;
        Translator.Result result = Translator.translate("app/Grid.axl", "Grid.axl", source);
        assertFalse(result.hasErrors(), result.diagnostics().toString());
        String java = result.unit().javaSource();
        assertEquals(1, java.lines().filter(line -> line.contains("private static final class Checks$Grid")).count(), java);
        assertEquals(2, java.lines().filter(line -> line.contains("static final Nulls.Check ")).count(), java);
        String constructor = java.substring(java.indexOf("public Grid {"));
        assertFalse(constructor.contains("Nulls.collectionOf("), java);
        assertTrue(constructor.contains("Nulls.nested(cells, \"cells\", Checks$Grid.cells);"), java);
        assertTrue(constructor.contains("Nulls.nested(labels, \"labels\", Checks$Grid.labels);"), java);
        assertTrue(constructor.contains("Nulls.elements(comments, \"comments\");"), java);
        Translator.Result unchecked = Translator.translate("app/Grid.axl", "Grid.axl", source, new Options(false, false));
        assertFalse(unchecked.hasErrors(), unchecked.diagnostics().toString());
        assertFalse(unchecked.unit().javaSource().contains("Checks$"), unchecked.unit().javaSource());
    }

    @Test
    void checksOnlyKnownNonNullPartsOfNestedDataClassFields() {
        String source = """
                package app
                import java.util.List
                import java.util.Map
                import java.util.Set

                data class View<T>(val rows: List<List<T>>, val unknown: List<List<*>>,
                                   val notes: Set<List<String?>?>?, val flags: java.util.List<java.util.Map<String, String?>>)
                data class Strict<T : Object>(val rows: List<List<T>>)
                data class Index(val keys: Map<Set<String>, List<Int>?>)
                """;
        Translator.Result checked = Translator.translate("app/Model.axl", "Model.axl", source);
        assertFalse(checked.hasErrors(), checked.diagnostics().toString());
        String java = checked.unit().javaSource();
        assertTrue(java.contains("Nulls.elements(rows, \"rows\");"), java);
        assertTrue(java.contains("Nulls.elements(unknown, \"unknown\");"), java);
        assertFalse(java.contains("\"notes\""), java);
        assertTrue(java.contains("Nulls.collectionOf(Nulls.mapOf(Nulls.REQUIRED, Nulls.ANY))"), java);
        assertTrue(java.contains("Nulls.collectionOf(Nulls.collectionOf(Nulls.REQUIRED))"), java);
        assertTrue(java.contains("Nulls.mapOf(Nulls.collectionOf(Nulls.REQUIRED), "
                + "Nulls.orNull(Nulls.collectionOf(Nulls.REQUIRED)))"), java);
        Translator.Result unchecked = Translator.translate("app/Model.axl", "Model.axl", source, new Options(false, false));
        assertFalse(unchecked.hasErrors(), unchecked.diagnostics().toString());
        assertFalse(unchecked.unit().javaSource().contains("Nulls."), unchecked.unit().javaSource());
    }

    @Test
    void qualifiedMethodWitnessesKeepNestedTypesAndComparisons() {
        Translator.Result result = Translator.translate("app/Main.axl", "Main.axl", """
                package app
                import java.util.Collections
                import java.util.List
                class Api { fn convert<T>() -> T? = null }
                fn plain() -> List<String> = Collections.emptyList<String>()
                fn safe(api: Api?) -> List<String?>? = api?.convert<List<String?>>()
                fn choose(a: Boolean, b: Boolean) -> Boolean = a && b
                fn compare(a: Int, b: Int, c: Int, d: Int) -> Boolean = choose(a < b, c > (d))
                """);
        assertFalse(result.hasErrors(), result.diagnostics().toString());
        String java = result.unit().javaSource();
        assertTrue(java.contains("Collections.<String>emptyList()"), java);
        assertTrue(java.contains(".<List<@Nullable String>>convert()"), java);
        assertTrue(java.contains("choose(a < b, c > (d))"), java);
    }

    @Test
    void methodWitnessesNeedQualifiedCallsAndStayOnTheCallLine() {
        Translator.Result bare = Translator.translate("Main.axl", "Main.axl", "fn f() = id<String>(\"x\")\n");
        assertTrue(bare.hasErrors());
        assertTrue(bare.diagnostics().stream().anyMatch(d -> d.message().contains("qualified call")), bare.diagnostics().toString());
        for (String call : List.of("Api.id<>(1)", "Api.id<*>(1)", "Api.id<String>\n(1)", "Api.id\n<String>(1)")) {
            Translator.Result result = Translator.translate("Main.axl", "Main.axl", "fn f() = " + call + "\n");
            assertTrue(result.hasErrors(), call);
        }
    }

    @Test
    void localTypeShadowsOnlyTheSimpleNameOfASibling() {
        var model = Translator.parse("app/Model.axl", "Model.axl", """
                package app
                data class Row(val id: Int)
                """).file();
        var remote = Translator.parse("other/Model.axl", "Model.axl", """
                package other
                data class Row(val price: Int)
                """).file();
        var result = Translator.translate("app/Main.axl", "Main.axl", """
                package app
                class Row(val id: Int)
                fn sum(local: Row, nearby: Model.Row, full: app.Model.Row, far: other.Model.Row) -> Int =
                    local.id + nearby.id + full.id + far.price
                """, Options.DEFAULT.withSiblings(List.of(remote, model)));
        assertFalse(result.hasErrors(), result.diagnostics().toString());
        String java = result.unit().javaSource();
        assertTrue(java.contains("local.id + nearby.id() + full.id() + far.price();"), java);
    }

    @Test
    void ambiguousSiblingTypesFollowTheImportForEachFile() {
        var records = Translator.parse("app/Records.axl", "Records.axl", """
                package app
                data class Item(val id: Int)
                """).file();
        var objects = Translator.parse("app/Objects.axl", "Objects.axl", """
                package app
                class Item(val id: Int)
                """).file();
        var options = Options.DEFAULT.withSiblings(List.of(objects, records));
        String source = """
                package app
                import app.%s.Item
                fn twice(item: Item) -> Int = item.id + item.id
                """;
        var first = Translator.translate("app/A.axl", "A.axl", source.formatted("Records"), options);
        var second = Translator.translate("app/B.axl", "B.axl", source.formatted("Objects"), options);
        assertFalse(first.hasErrors(), first.diagnostics().toString());
        assertFalse(second.hasErrors(), second.diagnostics().toString());
        assertTrue(first.unit().javaSource().contains("item.id() + item.id()"), first.unit().javaSource());
        assertTrue(second.unit().javaSource().contains("item.id + item.id;"), second.unit().javaSource());
    }

    @Test
    void outputIsDeterministic() {
        String first = Translator.translate("util/Parse.axl", "Parse.axl", PARSE).unit().javaSource();
        String second = Translator.translate("util/Parse.axl", "Parse.axl", PARSE).unit().javaSource();
        assertEquals(first, second);
    }

    @Test
    void primitiveSumFusionKeepsReferenceStagesBeforeTheFinalMap() {
        Translator.Result result = Translator.translate("app/Main.axl", "Main.axl", """
                package app
                import java.util.List

                fn total(xs: List<Int>) -> Int = xs
                    |> filter { it > 0 }
                    |> distinct
                    |> map { it + 1 }
                    |> sum

                fn reference(xs: List<Int>) -> Int = xs |> map { it * 2 } |> distinct |> sum
                """);
        assertFalse(result.hasErrors(), result.diagnostics().toString());
        String java = result.unit().javaSource();
        assertTrue(java.contains(".map(Nulls.asGiven(it -> it * 2))"), java);
        assertTrue(java.contains(".filter(it -> it > 0)"), java);
        assertTrue(java.contains(".distinct()"), java);
        assertTrue(java.contains(".mapToInt(it -> it + 1)"), java);
        assertTrue(java.contains(".distinct().mapToInt(Integer::intValue).sum()"), java);
        List<String> lines = java.lines().toList();
        assertEquals(7, result.unit().lineMap().axlLine(lines.indexOf("                .mapToInt(it -> it + 1)") + 1));
        assertEquals(8, result.unit().lineMap().axlLine(lines.indexOf("                .sum();") + 1));
    }

    @Test
    void nullableSumMapperStaysAReferenceStream() {
        Translator.Result result = Translator.translate("app/Main.axl", "Main.axl", """
                package app
                import java.util.List

                fn total(xs: List<Int?>) -> Int = xs |> map { it } |> sum
                """);
        assertFalse(result.hasErrors(), result.diagnostics().toString());
        String java = result.unit().javaSource();
        assertTrue(java.contains(".map(Nulls.asGiven(it -> it))"), java);
        assertFalse(java.contains(".mapToInt(it ->"), java);
    }

    @Test
    void primitiveSumUsesTheInferredResultOfEarlierMaps() {
        Translator.Result result = Translator.translate("app/Main.axl", "Main.axl", """
                package app
                import java.util.List

                fn total(xs: List<Int>) -> Long = xs |> map { it * 2 } |> filter { it > 0 }
                    |> map { it + 1 } |> map { it * 1000000000L } |> sum
                """);
        assertFalse(result.hasErrors(), result.diagnostics().toString());
        String java = result.unit().javaSource();
        assertTrue(java.contains(".map(Nulls.asGiven(it -> it * 2))"), java);
        assertTrue(java.contains(".mapToLong(it -> it * 1000000000L).sum()"), java);
    }

    @Test
    void arithmeticMapTailStaysOnPrimitivesAndWidensBetweenStages() {
        Translator.Result result = Translator.translate("app/Main.axl", "Main.axl", """
                package app
                import java.util.List

                fn total(xs: List<Int>) -> Double = xs |> map { it * 2 } |> map { it + 1 }
                    |> map { it * 3L } |> map { it * 0.5 } |> sum
                """);
        assertFalse(result.hasErrors(), result.diagnostics().toString());
        String java = result.unit().javaSource();
        assertTrue(java.contains(".mapToInt(it -> it * 2).map(it -> it + 1)"), java);
        assertTrue(java.contains(".mapToLong(it -> it * 3L).mapToDouble(it -> it * 0.5)"), java);
        assertFalse(java.contains(".map(Nulls.asGiven"), java);
    }

    @Test
    void objectOperationsKeepThePrecedingMapperBoxed() {
        Translator.Result result = Translator.translate("app/Main.axl", "Main.axl", """
                package app
                import java.util.List

                fn total(xs: List<Int>) -> Int = xs |> map { it * 2 } |> map { it.intValue() + 1 } |> sum
                """);
        assertFalse(result.hasErrors(), result.diagnostics().toString());
        assertTrue(result.unit().javaSource().contains(".map(Nulls.asGiven(it -> it * 2))"), result.unit().javaSource());
    }

    @Test
    void lineMapPointsTryExpansionAtItsLine() {
        GeneratedUnit unit = Translator.translate("util/Parse.axl", "Parse.axl", PARSE).unit();
        List<String> java = unit.javaSource().lines().toList();
        int tempLine = java.indexOf("        final var $t1 = parse(s);") + 1;
        assertEquals(7, unit.lineMap().axlLine(tempLine));
        assertEquals(7, unit.lineMap().axlLine(tempLine + 1));
        assertEquals(7, unit.lineMap().axlLine(tempLine + 2));
        assertEquals(8, unit.lineMap().axlLine(tempLine + 3));
        assertEquals(1, unit.lineMap().axlLine(1));
        assertEquals("util/Parse.axl", unit.lineMap().source());
        assertEquals(java.size(), unit.lineMap().javaLineCount());
    }

    @Test
    void lineMapPointsCountingLoopAtItsLine() {
        GeneratedUnit unit = Translator.translate("app/Walk.axl", "Walk.axl", """
                package app

                fn stride() -> Int = 2

                fn walk(d: Int) {
                    for (k in -d..d step stride()) {
                        println({ -> k })
                    }
                }
                """).unit();
        List<String> java = unit.javaSource().lines().toList();
        int first = java.indexOf("        final int $t1 = -d;") + 1;
        int loop = java.indexOf("        for (int k$1 = $t1; $t4; $t4 = k$1 != $t3, k$1 += $t2) {") + 1;
        assertTrue(first > 0 && loop == first + 5, unit.javaSource());
        for (int line = first; line <= loop + 1; line++) {
            assertEquals(6, unit.lineMap().axlLine(line));
        }
        assertEquals(7, unit.lineMap().axlLine(loop + 2));
        assertEquals(8, unit.lineMap().axlLine(loop + 3));
    }

    @Test
    void lineMapSurvivesJson() {
        LineMap map = new LineMap("a/B \"x\".axl", new int[] {1, 0, 3});
        LineMap read = LineMap.fromJson(map.toJson());
        assertEquals(map.source(), read.source());
        assertFalse(read.hasJavaHash());
        assertArrayEquals(new int[] {1, 0, 3}, new int[] {read.axlLine(1), read.axlLine(2), read.axlLine(3)});
    }

    @Test
    void generatedMapIdentifiesTheExactJavaBytes() {
        LineMap map = new LineMap("app/A.axl", new int[] {1, 0});
        byte[] java = {97, 98, 99};
        String json = map.forJava(java);
        assertTrue(json.contains("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
        LineMap read = LineMap.fromJson(json);
        assertTrue(read.hasJavaHash());
        assertTrue(read.matchesJava(java));
        assertFalse(read.matchesJava(new byte[]{97, 98, 99, 10}));
        assertEquals(json, read.toJson());
        assertEquals(1, read.nearestAxlLine(2));
    }

    @Test
    void nearestLineFallsBackToMappedLineAbove() {
        LineMap map = new LineMap("A.axl", new int[] {1, 0, 0, 4});
        assertEquals(1, map.nearestAxlLine(3));
        assertEquals(4, map.nearestAxlLine(9));
    }

    @Test
    void newlineEndsAStatementBeforeParenthesis() {
        Translator.Result result = Translator.translate("A.axl", "A.axl", """
                package p
                fn f() -> Int {
                    val a = 1
                    (a)
                    return a
                        - 1
                }
                """);
        // `(a)` and `- 1` are statements of their own, which do nothing.
        assertEquals(List.of(4, 6), result.diagnostics().stream().map(AxlDiagnostic::line).toList());
    }

    @Test
    void stringsLongerThanAJavaConstantAreRejected() {
        assertTrue(stringDiagnostics("a".repeat(65535)).isEmpty());
        assertTrue(stringDiagnostics("\\n".repeat(65535)).isEmpty());
        List<AxlDiagnostic> tooLong = stringDiagnostics("a".repeat(65536));
        assertEquals(1, tooLong.size());
        assertEquals(3, tooLong.get(0).line());
        assertEquals(13, tooLong.get(0).column());
        assertTrue(tooLong.get(0).message().startsWith("this string is too long for Java"), tooLong.get(0).message());
        assertEquals(1, stringDiagnostics("é".repeat(32768)).size());
    }

    private static List<AxlDiagnostic> stringDiagnostics(String text) {
        String source = "package p\nfn main() {\n    println(\"" + text + "\")\n}\n";
        return Translator.translate("A.axl", "A.axl", source).diagnostics();
    }

    @Test
    void nestedIfsParseQuickly() {
        StringBuilder chain = new StringBuilder("package p\nfn f(x: Int) {\n    if (x > 0) {\n        println(0)\n");
        StringBuilder nested = new StringBuilder("package p\nfn g(x: Int) {\n");
        for (int i = 1; i <= 30; i++) {
            chain.append("    } else if (x > ").append(i).append(") {\n        println(").append(i).append(")\n");
            nested.append("if (x > ").append(i).append(") {\n");
        }
        chain.append("    }\n}\n");
        nested.append("println(x)\n").append("}\n".repeat(30)).append("}\n");
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            assertTrue(Translator.translate("A.axl", "A.axl", chain.toString()).diagnostics().isEmpty());
            assertTrue(Translator.translate("B.axl", "B.axl", nested.toString()).diagnostics().isEmpty());
        });
    }

    @Test
    void longChainsOfOperatorsTranslateQuickly() {
        StringBuilder chain = new StringBuilder("package p\nfn main() {\n    val x = 1");
        chain.append(" + 1".repeat(30_000)).append("\n    println(x)\n}\n");
        assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
            Translator.Result result = Translator.translate("A.axl", "A.axl", chain.toString());
            assertTrue(result.diagnostics().isEmpty(), result.diagnostics().toString());
            assertTrue(result.unit().javaSource().contains("1 + 1 + 1 + 1"));
        });
    }

    @Test
    void aTrailingTryDoesNotLookUpFactoryTargetsAlongTheEntireChain() {
        String step = ".thenComparing(Function.identity(), String.CASE_INSENSITIVE_ORDER)";
        String source = """
                package app
                import java.util.Comparator
                import java.util.function.Function
                fn item() -> Result<String, String> = Ok("b")
                fn compare(order: Comparator<String>) -> Result<Int, String> =
                    Ok(order%s.compare("a", try item()))
                """.formatted(step.repeat(128));
        var classes = new JavaClasses() {
            int lookups;

            @Override public ClassShape shape(String name) { return ReflectedClasses.JDK.shape(name); }
            @Override public List<MethodShape> methods(String name) { return ReflectedClasses.JDK.methods(name); }

            @Override
            public String parameterType(String owner, String name, int arity, int index) {
                lookups++;
                return null;
            }
        };
        var result = Translator.translate("app/Main.axl", "app/Main.axl", source, Options.DEFAULT.withClasses(classes));
        assertTrue(result.diagnostics().isEmpty(), result.diagnostics().toString());
        assertTrue(result.unit().javaSource().contains(step));
        assertEquals(0, classes.lookups);
    }

    @Test
    void packageMismatchPointsAtThePackageName() {
        Translator.Result result = Translator.translate("other/A.axl", "other/A.axl", "package app\n\nfn f() -> Int = 1\n");
        AxlDiagnostic warning = result.diagnostics().getFirst();
        assertEquals(ErrorCode.PACKAGE_MISMATCH, warning.code());
        assertEquals(1, warning.line());
        assertEquals(9, warning.column());
    }
}
