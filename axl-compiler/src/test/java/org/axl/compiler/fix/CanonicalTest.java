package org.axl.compiler.fix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CanonicalTest {

    private static List<String> of(String java) {
        return Canonical.calls(java, true);
    }

    @Test
    void ignoresWhiteSpaceAndComments() {
        assertEquals(of("a.equals(b)"), of("a . equals(\n  b) // same\n"));
        assertEquals(of("f(/* x */ 1)"), of("f(1)"));
    }

    @Test
    void keepsStringsWhole() {
        assertNotEquals(of("f(\"a b\")"), of("f(\"ab\")"));
        assertEquals(of("f(\"a\\\"b\", 'c')"), of("f( \"a\\\"b\" , 'c' )"));
        assertEquals(List.of("f", "(", "\"a ) b\"", ")"), Canonical.tokens("f(\"a ) b\")"));
    }

    @Test
    void allowsThePackageOnlyOnTheSameStaticCall() {
        assertEquals(of("Objects.equals(a, b)"), of("java.util.Objects.equals(a, b)"));
        assertEquals(of("!Objects.equals(x, f(a, b))"), of("!java.util.Objects.equals(x, f(a, b))"));
        assertEquals(of("Objects.equals(a, Objects.equals(b, c))"),
                of("java.util.Objects.equals(a, java.util.Objects.equals(b, c))"));
        assertNotEquals(of("Objects.equals(a, b)"), of("other.Objects.equals(a, b)"));
        assertNotEquals(of("Objects.equals(a, b)"), of("other.java.util.Objects.equals(a, b)"));
        assertNotEquals(of("Objects.equals(a, b)"), of("Objects.equals(b, a)"));
        assertNotEquals(of("Objects.hash(a)"), of("java.util.Objects.hash(a)"));
        assertNotEquals(Canonical.calls("Objects.equals(a, b)", false), Canonical.calls("java.util.Objects.equals(a, b)", false));
    }

    @Test
    void checksForShadowedNamesBeforeAllowingQualification() {
        String imported = "import java.util.Objects; ";
        assertTrue(Canonical.canQualify(imported + "return Objects.equals(a, b);"));
        assertFalse(Canonical.canQualify("return Objects.equals(a, b);"));
        assertFalse(Canonical.canQualify(imported + "void f(Label Objects) {}"));
        assertFalse(Canonical.canQualify(imported + "var java = other;"));
        assertFalse(Canonical.canQualify(imported + "class Test extends Base {}"));
        assertTrue(Canonical.canQualify(imported + "return Objects.equals(\"Objects\", b); // java"));
    }

    @Test
    void preservesWhichEqualsIsCalled() {
        assertNotEquals(of("a.equals(b)"), of("Objects.equals(a, b)"));
        assertNotEquals(of("!a.equals(b)"), of("!java.util.Objects.equals(a, b)"));
        assertNotEquals(of("a.b().equals(c)"), of("java.util.Objects.equals(a.b(), c)"));
        assertNotEquals(of("a.equals(b.equals(c))"), of("a.equals(Objects.equals(b, c))"));
        assertNotEquals(of("(x ? y : z).equals(b)"), of("Objects.equals(x ? y : z, b)"));
        assertNotEquals(of("a.equals(b)"), of("a == b"));
        assertNotEquals(of("a.equals(b)"), of("Nulls.same(a, b)"));
    }

    @Test
    void normalizesCallsWithKnownValueReceivers() {
        assertEquals(Canonical.values("a.equals(b)", false), Canonical.values("Objects.equals(a, b)", false));
        assertEquals(Canonical.values("!a.equals(b)", false), Canonical.values("!java.util.Objects.equals(a, b)", false));
        assertEquals(Canonical.values("(x ? y : z).equals(b)", false), Canonical.values("Objects.equals(x ? y : z, b)", true));
        assertNotEquals(Canonical.values("(x ? y : z).equals(b)", false), Canonical.values("Objects.equals(x ? y : z, b)", false));
        assertEquals(Canonical.values("a.equals(b.equals(c))", false), Canonical.values("Objects.equals(a, Objects.equals(b, c))", false));
    }
}
