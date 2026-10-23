package org.axl.compiler.fix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class CanonicalTest {

    private static String of(String java) {
        return Canonical.of(java, false);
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
    void spellsObjectsEqualsAsACallOfEquals() {
        assertEquals(of("a.equals(b)"), of("Objects.equals(a, b)"));
        assertEquals(of("a.equals(b)"), of("java.util.Objects.equals(a, b)"));
        assertEquals(of("!a.equals(b)"), of("!java.util.Objects.equals(a, b)"));
        assertEquals(of("x.equals(f(a, b))"), of("Objects.equals(x, f(a, b))"));
        assertEquals(of("a.b().equals(c)"), of("java.util.Objects.equals(a.b(), c)"));
    }

    @Test
    void spellsNestedCalls() {
        assertEquals(of("a.equals(b.equals(c))"), of("Objects.equals(a, Objects.equals(b, c))"));
        assertEquals(of("a.equals(b) && c.equals(d)"), of("java.util.Objects.equals(a, b) && Objects.equals(c, d)"));
    }

    @Test
    void parenthesizesTheReceiverOnRequest() {
        assertEquals(Canonical.of("(x ? y : z).equals(b)", false), Canonical.of("Objects.equals(x ? y : z, b)", true));
        assertNotEquals(Canonical.of("(x ? y : z).equals(b)", false), Canonical.of("Objects.equals(x ? y : z, b)", false));
    }

    @Test
    void doesNotSpellOtherCalls() {
        assertNotEquals(of("a.equals(b)"), of("a == b"));
        assertNotEquals(of("a.equals(b)"), of("Nulls.same(a, b)"));
        assertNotEquals(of("a.equals(b)"), of("other.Objects.equals(a, b)"));
        assertNotEquals(of("a.equals(b)"), of("Objects.equals(b, a)"));
        assertEquals(of("Objects.equals(a)"), of("Objects.equals(a)"));
    }
}
