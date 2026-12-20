package org.axl.compiler.fix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RewritesTest {

    private static final Set<String> NAMES = Set.of("x", "name");

    private static List<Rewrites.Site> find(String body) {
        return Rewrites.find(wrap(body), NAMES);
    }

    private static String wrap(String body) {
        return "package app\n\nimport java.util.Objects\n\nfn f(a: String, b: String, p: P) -> Boolean {\n" + body + "\n}\n";
    }

    /** The body of f with every rewrite that can be made at once. */
    private static String rewrite(String body) {
        String text = wrap(body);
        String result = Rewrites.apply(text, Rewrites.find(text, NAMES));
        return result.substring("package app\n\nimport java.util.Objects\n\nfn f(a: String, b: String, p: P) -> Boolean {\n".length(),
                result.length() - "\n}\n".length());
    }

    @Test
    void dropsTheDiamondOfANewObject() {
        assertEquals("    return Box(a)", rewrite("    return Box<>(a)"));
        assertEquals("    return Pair(Box(a), java.util.ArrayList())", rewrite("    return Pair<>(Box<>(a), java.util.ArrayList<>())"));
        assertEquals("    return Box<String>(a)", rewrite("    return Box<String>(a)"));
        assertEquals("    return Box<>(a) {}", rewrite("    return Box<>(a) {}"));
        assertEquals(1, find("    return Box<>(a)").size());
    }

    @Test
    void rewritesAnEqualsCall() {
        assertEquals("    return a == b", rewrite("    return a.equals(b)"));
        assertEquals("    val same = a == \"x\"", rewrite("    val same = a.equals(\"x\")"));
        assertEquals("    return a.trim() == b.trim()", rewrite("    return a.trim().equals(b.trim())"));
    }

    @Test
    void rewritesANegatedEqualsCall() {
        assertEquals("    return a != b", rewrite("    return !a.equals(b)"));
        assertEquals("    return a != b && b != a", rewrite("    return !a.equals(b) && !b.equals(a)"));
    }

    @Test
    void parenthesizesWhatBindsTighterThanTheComparisonItBecomes() {
        assertEquals("    return (a == b) == true", rewrite("    return a.equals(b) == true"));
        assertEquals("    return (a != b) == true", rewrite("    return !a.equals(b) == true"));
        assertEquals("    return !(a == b)", rewrite("    return !(a.equals(b))"));
        assertEquals("    return a == (b ?: a)", rewrite("    return a.equals(b ?: a)"));
        assertEquals("    return a == (b || a)", rewrite("    return a.equals(b || a)"));
        assertEquals("    return a == (try g())", rewrite("    return a.equals(try g())"));
        assertEquals("    return a == b + a", rewrite("    return a.equals(b + a)"));
        assertEquals("    return a == (if (p.x) b else a)", rewrite("    return a.equals(if (p.x) b else a)"));
        assertEquals("    return (a == b) ?: true", rewrite("    return a.equals(b) ?: true"));
    }

    @Test
    void leavesTheStatementsAroundACallAsTheyAre() {
        assertEquals("    if (a == b && !p.x) {\n        return a == \"y\"\n    }\n    return false",
                rewrite("    if (a.equals(b) && !p.x) {\n        return a.equals(\"y\")\n    }\n    return false"));
        assertEquals("    return foo(a == b, b)", rewrite("    return foo(a.equals(b), b)"));
        assertEquals("    return xs |> filter { it == a }", rewrite("    return xs |> filter { it.equals(a) }"));
    }

    @Test
    void rewritesObjectsEquals() {
        assertEquals("    return a == b", rewrite("    return Objects.equals(a, b)"));
        assertEquals("    return a != b", rewrite("    return !Objects.equals(a, b)"));
        assertEquals("    return a == b", rewrite("    return java.util.Objects.equals(a, b)"));
        assertEquals("    return a.trim() == (b ?: a)", rewrite("    return Objects.equals(a.trim(), b ?: a)"));
        assertEquals("    return (a || b) == b", rewrite("    return Objects.equals(a || b, b)"));
    }

    @Test
    void leavesObjectsEqualsAloneWithoutTheImportOfJavaUtil() {
        String text = "package app\n\nfn f(a: String, b: String) = Objects.equals(a, b)\n";
        assertEquals(List.of(), Rewrites.find(text, NAMES));
    }

    @Test
    void leavesAlonePlacesThatAreNotThatComparison() {
        for (String body : List.of(
                "    return a?.equals(b)",
                "    return p?.name.equals(b)",
                "    return a.equals(b, a)",
                "    return a.equals(label = b)",
                "    return a.equals()",
                "    return a.equals(*b)",
                "    return a.equal(b)",
                "    return Objects.equals(a)",
                "    return Objects.equals(a, b, a)",
                "    return Objects.hash(a, b)",
                "    return a.equals(b).not()")) {
            assertEquals(List.of(), find(body).stream().filter(s -> s.kind() != Rewrites.Kind.READ).toList(), body);
        }
    }

    @Test
    void leavesAlonePlacesWhoseLayoutAnEditWouldChange() {
        for (String body : List.of(
                "    return a.equals( /* same */ b)",
                "    return a.equals(\n        b)",
                "    return a.equals(b\n    )",
                "    return a.equals(b, )",
                "    return a\n        .equals(b)",
                "    return Objects.equals(a,\n        b)",
                "    return Objects.equals(a /* first */, b)",
                "    return Objects /* from java.util */.equals(a, b)",
                "    return ! /* same */ Objects.equals(a, b)",
                "    return !/* same */a.equals(b)")) {
            assertEquals(List.of(), find(body), body);
        }
    }

    @Test
    void rewritesACallWhoseArgumentSpansLines() {
        assertEquals("    return a == foo(\n        b)", rewrite("    return a.equals(foo(\n        b))"));
    }

    @Test
    void rewritesNestedCallsOnTheNextRun() {
        assertEquals("    return a.equals(b) == true", rewrite("    return a.equals(b).equals(true)"));
        String text = wrap("    return a.equals(b) == true");
        assertEquals(wrap("    return (a == b) == true"), Rewrites.apply(text, Rewrites.find(text, NAMES)));
    }

    @Test
    void rewritesAFieldRead() {
        assertEquals("    return p.x + p.name.length()", rewrite("    return p.x() + p.name().length()"));
        assertEquals("    return p?.x", rewrite("    return p?.x()"));
        assertEquals("    return foo().x", rewrite("    return foo().x()"));
        assertEquals("    return p.name.x.trim()", rewrite("    return p.name().x().trim()"));
    }

    @Test
    void leavesAloneCallsThatAreNotReadsOfAField() {
        for (String body : List.of(
                "    return p.size()",
                "    return p.x(1)",
                "    return p.x(*xs)",
                "    return x()",
                "    return p.x ()",
                "    return p.x( )",
                "    return p.x",
                "    return p::x")) {
            assertEquals(List.of(), find(body), body);
        }
    }

    @Test
    void rewritesAReadAndAComparisonTogether() {
        assertEquals("    return p.name == b", rewrite("    return p.name().equals(b)"));
        assertEquals("    return p.name != p.x.toString()", rewrite("    return !p.name().equals(p.x().toString())"));
    }

    @Test
    void reportsWhereARewriteStartsAndWhichLinesItsStatementSpans() {
        List<Rewrites.Site> sites = find("    val s = a\n        .trim()\n    return a.equals(b)\n        && p.x() > 1");
        assertEquals(2, sites.size());
        Rewrites.Site equals = sites.get(0);
        assertEquals(Rewrites.Kind.EQUALS, equals.kind());
        assertEquals(8, equals.line());
        assertEquals(12, equals.column());
        assertEquals(8, equals.firstLine());
        assertEquals(8, equals.lastLine());
        Rewrites.Site read = sites.get(1);
        assertEquals(Rewrites.Kind.READ, read.kind());
        assertEquals(9, read.line());
        assertEquals(8, read.firstLine());
        assertEquals(9, read.lastLine());
        assertEquals(8, read.outerLine());
    }

    @Test
    void rewritesCountingLoops() {
        assertEquals("""
                    for (j in 0..4) {
                        val i = 5 - j
                        use(i)
                    }""", rewrite("""
                    for (i in 5 downTo 1) {
                        use(i)
                    }"""));
        assertEquals("""
                    for (j in 0 until 3) {
                        val i = j * 2
                        use(i)
                    }""", rewrite("""
                    for (i in 0..5 step 2) {
                        use(i)
                    }"""));
    }

    @Test
    void countsInAnUnusedNameAndKeepsTheIndentOfTheBody() {
        assertEquals("""
                    for (k in 0..5) {
                      val j = 5 - k
                      // each
                      use(j, i)
                    }""", rewrite("""
                    for (j in 5 downTo 0) {
                      // each
                      use(j, i)
                    }"""));
        assertEquals("""
                    for (j in 0..5) {
                        val i = 5 - j
                    }""", rewrite("""
                    for (i in 5 downTo 0) {
                    }"""));
    }

    @Test
    void findsAFreshCounterWhenAllTheShortNamesAreTaken() {
        String body = "use(i, j, k, l, m, n, p, q, j2)";
        assertEquals("    for (j3 in 0..5) { val i = 5 - j3; " + body + " }",
                rewrite("    for (i in 5 downTo 0) { " + body + " }"));
    }

    @Test
    void leavesALoopInsideALoopForTheNextRun() {
        List<Rewrites.Site> sites = find("    for (i in 5 downTo 0) {\n        for (j in 0..6 step 2) {\n            use(j)\n        }\n    }");
        assertEquals(1, sites.size());
    }

    @Test
    void leavesCountingHeadersWithCommentsOrLineBreaksIntact() {
        for (String header : List.of("5 downTo /* first */ 1", "5 /* end */ downTo 1", "5 downTo 1 /* last */",
                "5 downTo\n        1", "5 downTo // first\n        1", "0..5 step /* stride */ 2")) {
            String loop = "    for (i in " + header + ") { use(i) }";
            assertEquals(loop, rewrite(loop));
        }
    }

    @Test
    void leavesCountsThatCouldRereadABoundOrOverflowAlone() {
        for (String header : List.of("n downTo 0", "box.size downTo 1", "read() downTo 0", "0..n step 2",
                "1..7 step k", "7 downTo 1 step f()", "2147483647 downTo -1", "0..2147483647 step 1",
                "0xFFFFFFFF downTo -1", "3L downTo 1L")) {
            String loop = "    for (i in " + header + ") { use(i) }";
            assertEquals(loop, rewrite(loop));
        }
    }

    @Test
    void leavesPlainCountingLoopsAlone() {
        assertEquals(List.of(), find("    for (i in 0 until n) {\n        use(i)\n    }\n    for (i in 1..n) {\n        use(i)\n    }"));
    }

    @Test
    void rewritesALoopWhoseBodyStartsOnTheLineOfTheBrace() {
        assertEquals("    for (j in 0..5) { val i = 5 - j; use(i) }", rewrite("    for (i in 5 downTo 0) { use(i) }"));
    }

    @Test
    void adjustsLineNumbersForTheLineALoopAdds() {
        String text = wrap("    for (i in 5 downTo 0) {\n        use(i)\n    }\n    return a.equals(b)");
        List<Rewrites.Site> sites = Rewrites.find(text, NAMES);
        assertEquals(2, sites.size());
        int loop = sites.get(0).line();
        assertEquals(loop, sites.get(0).insertedAfter());
        assertEquals(loop, Rewrites.original(sites, loop));
        assertEquals(loop, Rewrites.original(sites, loop + 1));
        assertEquals(loop + 1, Rewrites.original(sites, loop + 2));
        assertEquals(loop + 3, Rewrites.original(sites, loop + 4));
    }

    @Test
    void dropsARewriteWhoseEditsMeetThoseOfAnother() {
        // The outer call is found first; the inner one is left for the next run.
        List<Rewrites.Site> sites = find("    return a.equals(b.equals(a))");
        assertEquals(1, sites.size());
    }

    @Test
    void writesThreeSignsForThisInEquals() {
        String text = """
                package app

                class V(val n: Int) {
                    fn equals(other: Object?) -> Boolean {
                        if (this == other || other != this) {
                            return true
                        }
                        return other is V && n == other.n && !(this != other)
                    }

                    fn same(that: V) -> Boolean = this == that
                }

                fn equals(a: V) -> Boolean = a == a
                """;
        List<Rewrites.Site> sites = Rewrites.findIdentity(text);
        assertEquals(3, sites.size());
        assertEquals(text.replace("this == other", "this === other").replace("other != this", "other !== this")
                .replace("!(this != other)", "!(this !== other)"), Rewrites.apply(text, sites));
    }

    @Test
    void leavesComparisonsOfThisAloneOutsideEquals() {
        String text = "package app\n\nclass V(val n: Int) {\n    fn same(that: V) -> Boolean = this == that\n"
                + "    fn equals(a: Int, b: V) -> Boolean = this == b\n}\n";
        assertEquals(List.of(), Rewrites.findIdentity(text));
    }

    @Test
    void recognizesParenthesizedThisWithoutChangingItsCommentsOrOtherExpressions() {
        String text = """
                package app
                class V(val n: Int) {
                    fn equals(other: Object?) -> Boolean {
                        if (((this /* same object */)) == other) { return true }
                        if (other != (
                            this // still this
                        )) { return false }
                        return (this.n) == 1 || (this.hashCode()) == 1
                    }
                    fn hashCode() -> Int = n
                }
                """;
        List<Rewrites.Site> sites = Rewrites.findIdentity(text);
        assertEquals(2, sites.size());
        assertEquals(text.replace(")) == other", ")) === other").replace("other != (", "other !== ("),
                Rewrites.apply(text, sites));
    }

    @Test
    void worksOnTextWithCharactersBeyondTheBasicPlane() {
        String text = wrap("    val smile = \"😀\"\n    return a.equals(b)");
        assertEquals(text.replace("a.equals(b)", "a == b"), Rewrites.apply(text, Rewrites.find(text, NAMES)));
    }
}
