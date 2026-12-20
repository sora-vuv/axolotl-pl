package org.axl.compiler.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class CountingRewriteTest {

    private static String pattern(String variable, String start, String kind, String end, String step) {
        String counter = variable.equals("j") ? "k" : "j";
        return CountingRewrite.plan(variable, counter, start, kind, end, step).example(variable);
    }

    @Test
    void onlySuggestsConcreteLoopsForSafeHeaders() {
        var result = SourceParser.parse("Main.axl", "Main", """
                package app

                fn f(n: Int) {
                    val j = n
                    for (i in 5 downTo 1) {}
                    for (i in read() downTo 1) {}
                    for (i in 0..5 step j) {}
                    for (i in 2147483647 downTo -1) {}
                    for (i in 3 downTo /* keep */ 1) {}
                    for (i in 5 downTo 0 step 2) {}
                }
                """);
        String bounds = "`downTo` is deprecated and will be removed; read both bounds once in order and count up with a "
                + "`for` loop. Check that the count fits before subtracting the bounds";
        assertEquals(List.of(
                "`downTo` is deprecated and will be removed; count up and compute the value, so that `continue` keeps working: "
                        + "`for (k in 0..4) { val i = 5 - k; ... }`",
                bounds,
                "`step` is deprecated and will be removed; read both bounds and the step once in order, check the step is positive "
                        + "and count up with a `for` loop. Check that the arithmetic fits",
                bounds, bounds,
                "`downTo` with `step` is deprecated and will be removed; count the steps and compute the value, so that "
                        + "`continue` keeps working: `for (l in 0 until 3) { val i = 5 - l * 2; ... }`"),
                result.diagnostics().stream().map(d -> d.message()).toList());
    }

    @Test
    void countsDownByTheDifference() {
        assertEquals("`for (j in 0..4) { val i = 5 - j; ... }`", pattern("i", "5", "downTo", "1", null));
        assertEquals("`for (j in 0..n) { val i = n - j; ... }`", pattern("i", "n", "downTo", "0", null));
        assertEquals("`for (j in 0..(n - 1)) { val i = n - j; ... }`", pattern("i", "n", "downTo", "1", null));
    }

    @Test
    void countsTheStepsOfAStep() {
        assertEquals("`for (j in 0 until (n + 1) / 2) { val i = j * 2; ... }`", pattern("i", "0", "until", "n", "2"));
        assertEquals("`for (j in 0 until (hi - lo + k) / k) { val i = lo + j * k; ... }`",
                pattern("i", "lo", "..", "hi", "k"));
        assertEquals("`for (j in 0 until (hi - lo + k - 1) / k) { val i = lo + j * k; ... }`",
                pattern("i", "lo", "until", "hi", "k"));
        assertEquals("`for (j in 0 until (a - b + k) / k) { val i = a - j * k; ... }`",
                pattern("i", "a", "downTo", "b", "k"));
    }

    @Test
    void doesNotReuseTheNameOfTheVariable() {
        assertEquals("`for (k in 0..4) { val j = 5 - k; ... }`", pattern("j", "5", "downTo", "1", null));
    }

    @Test
    void parenthesizesBoundsThatAreExpressions() {
        assertEquals("`for (j in 0 until ((n - 1) + 2) / 2) { val i = (n - 1) - j * 2; ... }`",
                pattern("i", "n - 1", "downTo", "0", "2"));
    }

    @Test
    void takesACallAsOneOperand() {
        assertEquals("`for (j in 0..(xs.size() - 1)) { val i = xs.size() - j; ... }`", pattern("i", "xs.size()", "downTo", "1", null));
        assertEquals("`for (j in 0 until (f(a, b) + 1) / 2) { val i = j * 2; ... }`", pattern("i", "0", "until", "f(a, b)", "2"));
        assertEquals("`for (j in 0 until ((f(a) + g(b)) + 1) / 2) { val i = j * 2; ... }`", pattern("i", "0", "until", "f(a) + g(b)", "2"));
    }

    @Test
    void givesTheHeaderAndTheFirstValueForAnotherCounter() {
        CountingRewrite.Plan plan = CountingRewrite.plan("i", "m", "n", "downTo", "0", "3");
        assertEquals("m in 0 until (n + 3) / 3", plan.header());
        assertEquals("n - m * 3", plan.value());
    }
}
