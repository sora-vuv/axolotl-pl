package org.axl.compiler.fix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.LineMap;
import org.axl.compiler.Translator;
import org.junit.jupiter.api.Test;

class VerificationTest {

    private static final String HEAD = """
            package app

            import java.util.List
            import java.util.Objects

            enum Color { RED, GREEN }

            data class Item(val name: String, val size: Int)

            """;

    private static Verification.Unit unit(String text) {
        Translator.Result result = Translator.translate("app/Main.axl", "app/Main.axl", text);
        return new Verification.Unit(result.unit() == null ? null : result.unit().javaSource(),
                result.unit() == null ? null : result.unit().lineMap(), result.diagnostics());
    }

    /** The verdict on all the rewrites of the file, or on those of the kinds given. */
    private static Verification.Verdict verdict(String body, Set<String> names) {
        String text = HEAD + body;
        List<Rewrites.Site> sites = Rewrites.find(text, names);
        return Verification.check(sites, unit(text), unit(Rewrites.apply(text, sites)));
    }

    @Test
    void acceptsAComparisonThatCompilesToEquals() {
        assertTrue(verdict("fn f(a: String, b: String) -> Boolean = a.equals(b)\n", Set.of()).passed());
        assertTrue(verdict("fn f(a: String, b: String) -> Boolean = !a.equals(b)\n", Set.of()).passed());
        assertTrue(verdict("fn f(a: Item, b: Item?) -> Boolean = a.equals(b)\n", Set.of()).passed());
    }

    @Test
    void acceptsAComparisonThatCompilesToObjectsEquals() {
        assertTrue(verdict("fn f(a: String, b: String?) -> Boolean = Objects.equals(b, a)\n", Set.of()).passed());
        assertTrue(verdict("fn f(a: String?, b: String) -> Boolean = Objects.equals(a, b)\n", Set.of()).passed());
        assertTrue(verdict("fn f(a: String?, b: String) -> Boolean = java.util.Objects.equals(a, b)\n", Set.of()).passed());
        assertTrue(verdict("fn f(a: String, b: String?) -> Boolean = a.equals(b)\n", Set.of()).passed());
    }

    @Test
    void refusesAComparisonThatStaysJavasForEnumConstants() {
        Verification.Verdict verdict = verdict("fn f(c: Color) -> Boolean = c.equals(Color.RED)\n", Set.of());
        assertEquals(Set.of(0), verdict.blamed().keySet());
        assertTrue(verdict.blamed().get(0).startsWith("`==` would not give the same comparison there"), verdict.blamed().get(0));
        assertFalse(verdict.blamed().get(0).contains("Color.RED"), "no quoted Java: " + verdict.blamed().get(0));
        assertEquals(List.of(), verdict.ambiguous());
        assertNull(verdict.unexplained());
    }

    @Test
    void refusesAComparisonThatStaysJavasForNullAndTypesItDoesNotKnow() {
        assertEquals(Set.of(0), verdict("fn f(a: String) -> Boolean = a.equals(null)\n", Set.of()).blamed().keySet());
        assertEquals(Set.of(0), verdict("fn f(m: java.util.Map<String, String>) {\n    m.forEach({ k, v -> println(k.equals(v)) })\n}\n",
                Set.of()).blamed().keySet());
    }

    @Test
    void refusesAComparisonThatWouldNotCompile() {
        Verification.Verdict verdict = verdict("fn f(a: String, n: Int) -> Boolean = a.equals(n)\n", Set.of());
        assertEquals(Set.of(0), verdict.blamed().keySet());
        assertTrue(verdict.blamed().get(0).contains("never equal"), verdict.blamed().get(0));
    }

    @Test
    void acceptsReadsOfFields() {
        assertTrue(verdict("fn f(a: Item) -> Int = a.size() + a.name().length()\n", Set.of("size", "name")).passed());
    }

    @Test
    void refusesAReadThatIsAMethodCall() {
        Verification.Verdict verdict = verdict("fn f(a: Item, xs: List<Item>) -> Int {\n    val n = a.size()\n    return n + xs.size()\n}\n",
                Set.of("size"));
        assertEquals(Set.of(1), verdict.blamed().keySet());
        assertTrue(verdict.blamed().get(1).startsWith("it is not read as a field there"), verdict.blamed().get(1));
        assertEquals(List.of(), verdict.ambiguous());
    }

    @Test
    void namesTheSitesThatShareTheirJava() {
        // Two reads on a line, one of them a method: either may be to blame.
        Verification.Verdict verdict = verdict("fn f(a: Item, xs: List<Item>) -> Int = a.size() + xs.size()\n", Set.of("size"));
        assertEquals(Set.of(0, 1), verdict.blamed().keySet());
        assertEquals(List.of(List.of(0, 1)), verdict.ambiguous());
    }

    @Test
    void judgesAReadAndAComparisonOnTheSameLineTogether() {
        assertTrue(verdict("fn f(a: Item, b: String) -> Boolean = a.name().equals(b)\n", Set.of("name")).passed());
    }

    @Test
    void acceptsACountingLoopThatKeepsItsMeaning() {
        assertTrue(verdict("""
                fn f(n: Int) -> Int {
                    var s = 0
                    for (i in n downTo 0) {
                        s += i
                    }
                    return s + n
                }
                """, Set.of()).passed());
    }

    @Test
    void doesNotExplainJavaThatChangesWhereNoRewriteIs() {
        List<Rewrites.Site> sites = List.of(new Rewrites.Site(Rewrites.Kind.READ, "x", 2, 1, 0, 0, 2, 2, 2, 0, List.of()));
        LineMap map = new LineMap("app/Main.axl", new int[] {1, 2, 3, 4});
        Verification.Unit before = new Verification.Unit("a\nb\nc\nd", map, List.of());
        Verification.Unit after = new Verification.Unit("a\nb\nc\nchanged", map, List.of());
        Verification.Verdict verdict = Verification.check(sites, before, after);
        assertTrue(verdict.blamed().isEmpty());
        assertNotNull(verdict.unexplained());
        assertTrue(verdict.unexplained().startsWith("the compiler translates line 4 differently, where no rewrite is"), verdict.unexplained());
        assertFalse(verdict.passed());
    }

    @Test
    void judgesHunksOfTheSameSiteTogether() {
        List<Rewrites.Site> sites = List.of(new Rewrites.Site(Rewrites.Kind.OBJECTS, "", 1, 1, 0, 0, 1, 3, 1, 0, List.of()));
        LineMap map = new LineMap("app/Main.axl", new int[] {1, 1, 2, 3});
        String head = "import java.util.Objects;\n";
        Verification.Unit before = new Verification.Unit(head + "x = Objects.equals(a,\nb)\nz", map, List.of());
        Verification.Unit after = new Verification.Unit(head + "x = java.util.Objects.equals(a,\nb)\nz", map, List.of());
        assertTrue(Verification.check(sites, before, after).passed());
        Verification.Unit instance = new Verification.Unit(head + "x = a.equals(\nb)\nz", map, List.of());
        assertFalse(Verification.check(sites, instance, after).passed());
    }

    @Test
    void reportsATranslationThatFailsWithoutBlamingAnyone() {
        Verification.Unit before = new Verification.Unit("a", new LineMap("app/Main.axl", new int[] {1}), List.of());
        Verification.Unit after = new Verification.Unit(null, null, List.of(AxlDiagnostic.error("app/Main.axl", 9, 1,
                org.axl.compiler.ErrorCode.SYNTAX, "broken")));
        Verification.Verdict verdict = Verification.check(List.of(), before, after);
        assertEquals(Map.of(), verdict.blamed());
        assertNotNull(verdict.unexplained());
    }
}
