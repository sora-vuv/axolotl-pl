package org.axl.compiler.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.Token;
import org.junit.jupiter.api.Test;

class HabitsTest {
    private static String hint(String text) {
        return SourceParser.parse("Main.axl", "Main", text).diagnostics().stream()
                .map(d -> d.message()).filter(m -> m.contains("cannot be the fallback of `?:`"))
                .findFirst().orElseThrow();
    }

    private static String stored(String name, String value, String jump) {
        String keyword = jump.startsWith("return") ? "return" : jump;
        return "`" + keyword + "` cannot be the fallback of `?:`; keep the value in a `val` and check that: `val "
                + name + " = " + value + "`, then `if (" + name + " == null) { " + jump + " }`";
    }

    @Test
    void returnInResourceHeaderStopsBeforeOuterParenthesisAndBlock() {
        assertEquals(stored("input", "zip.getInputStream(entry)", "return Err(\"missing\")"), hint("""
                fn read() {
                    use (val input = zip.getInputStream(entry) ?: return Err("missing")) { consume(input) }
                }
                """));
    }

    @Test
    void returnInArgumentKeepsNestedCommasButNotOtherArguments() {
        assertEquals(stored("v", "source()", "return Err(message(1, 2))"), hint("""
                fn read() { consume(source() ?: return Err(message(1, 2)), other()) }
                """));
    }

    @Test
    void jumpsStopBeforeFollowingStatementsAndBraces() {
        for (String jump : new String[] {"return 0", "return", "break", "continue"}) {
            assertEquals(stored("v", "source()", jump), hint("fn read() { val v = source() ?: " + jump + "; consume(v) }"));
        }
        assertEquals(stored("v", "source()", "return 0"), hint("fn read() { source() ?: return 0 }"));
    }

    @Test
    void multilineReturnCallsAndIfExpressionsKeepTheirCompleteValues() {
        String call = "return Err(\n        message(1, 2)\n    )";
        assertEquals(stored("v", "source()", call), hint("fn read() { consume(source() ?: " + call + ", other()) }"));
        String conditional = "return if (flag) { 1 } else { 2 }";
        assertEquals(stored("v", "source()", conditional), hint("fn read() { source() ?: " + conditional + " }"));
    }

    @Test
    void commentsAndStringDelimitersDoNotEndTheReturnValue() {
        String jump = "return Err(/* ) , } */ \"),}\")";
        assertEquals(stored("v", "source()", jump), hint("fn read() { consume(source() ?: " + jump + ", other()) }"));
    }

    @Test
    void findingTheReturnBoundaryPreservesTheOriginalTokenIndices() {
        var tokens = new CommonTokenStream(new AxolotlLexer(CharStreams.fromString(
                "fn read() { consume(source() ?: return Err(1, 2), other()) }")));
        tokens.fill();
        var all = tokens.getTokens();
        var before = all.stream().map(Token::getTokenIndex).toList();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getType() == AxolotlLexer.ELVIS) { Habits.of(all, i); }
        }
        assertEquals(before, all.stream().map(Token::getTokenIndex).toList());
    }

    @Test
    void incompleteReturnDoesNotInventARewrite() {
        for (String incomplete : new String[] {"Err(", "value.", "1 +"}) {
            String found = hint("fn read() { source() ?: return " + incomplete + " }");
            assertTrue(found.contains("`return` cannot be the fallback of `?:`"), found);
            assertTrue(found.contains("separate `if`"), found);
        }
    }
}
