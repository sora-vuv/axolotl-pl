package org.axl.compiler.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CountingRewriteTest {

    @Test
    void countsDownByTheDifference() {
        assertEquals("`for (j in 0..4) { val i = 5 - j; ... }`", CountingRewrite.of("i", "5", "downTo", "1", null));
        assertEquals("`for (j in 0..n) { val i = n - j; ... }`", CountingRewrite.of("i", "n", "downTo", "0", null));
        assertEquals("`for (j in 0..(n - 1)) { val i = n - j; ... }`", CountingRewrite.of("i", "n", "downTo", "1", null));
    }

    @Test
    void countsTheStepsOfAStep() {
        assertEquals("`for (j in 0 until (n + 1) / 2) { val i = j * 2; ... }`", CountingRewrite.of("i", "0", "until", "n", "2"));
        assertEquals("`for (j in 0 until (hi - lo + k) / k) { val i = lo + j * k; ... }`",
                CountingRewrite.of("i", "lo", "..", "hi", "k"));
        assertEquals("`for (j in 0 until (hi - lo + k - 1) / k) { val i = lo + j * k; ... }`",
                CountingRewrite.of("i", "lo", "until", "hi", "k"));
        assertEquals("`for (j in 0 until (a - b + k) / k) { val i = a - j * k; ... }`",
                CountingRewrite.of("i", "a", "downTo", "b", "k"));
    }

    @Test
    void doesNotReuseTheNameOfTheVariable() {
        assertEquals("`for (k in 0..4) { val j = 5 - k; ... }`", CountingRewrite.of("j", "5", "downTo", "1", null));
    }

    @Test
    void parenthesizesBoundsThatAreExpressions() {
        assertEquals("`for (j in 0 until ((n - 1) + 2) / 2) { val i = (n - 1) - j * 2; ... }`",
                CountingRewrite.of("i", "n - 1", "downTo", "0", "2"));
    }

    @Test
    void takesACallAsOneOperand() {
        assertEquals("`for (j in 0..(xs.size() - 1)) { val i = xs.size() - j; ... }`", CountingRewrite.of("i", "xs.size()", "downTo", "1", null));
        assertEquals("`for (j in 0 until (f(a, b) + 1) / 2) { val i = j * 2; ... }`", CountingRewrite.of("i", "0", "until", "f(a, b)", "2"));
        assertEquals("`for (j in 0 until ((f(a) + g(b)) + 1) / 2) { val i = j * 2; ... }`", CountingRewrite.of("i", "0", "until", "f(a) + g(b)", "2"));
    }

    @Test
    void givesTheHeaderAndTheFirstValueForAnotherCounter() {
        CountingRewrite.Plan plan = CountingRewrite.plan("i", "m", "n", "downTo", "0", "3");
        assertEquals("m in 0 until (n + 3) / 3", plan.header());
        assertEquals("n - m * 3", plan.value());
    }
}
