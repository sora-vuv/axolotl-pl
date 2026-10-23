package org.axl.compiler.parse;

import java.util.regex.Pattern;

/**
 * The loop the warning about `downTo` and `step` shows: the same iterations as the counting `for`, with a body in which
 * `continue` and `break` mean what they meant. A `while` loop with the step at its end would skip the step on `continue`,
 * so the rewrite counts the iterations from 0 and computes the value from the count.
 */
public final class CountingRewrite {

    private static final Pattern NUMBER = Pattern.compile("-?\\d{1,17}");
    private static final Pattern ATOM = Pattern.compile("[\\w.]+(\\([^()]*\\)[\\w.]*)*");

    /**
     * A bound, a step or a count: a sum of an expression that is written, if there is one, and a number. The numbers of
     * the sums are added, so that `n downTo 0 step 2` has the count `(n + 2) / 2`.
     */
    private record Term(String base, long number) {

        static Term of(String source) {
            if (NUMBER.matcher(source).matches()) {
                return new Term(null, Long.parseLong(source));
            }
            return new Term(ATOM.matcher(source).matches() ? source : "(" + source + ")", 0);
        }

        static Term number(long number) {
            return new Term(null, number);
        }

        boolean is(long value) {
            return base == null && number == value;
        }

        String text() {
            if (base == null) {
                return Long.toString(number);
            }
            return number == 0 ? base : base + (number > 0 ? " + " : " - ") + Math.abs(number);
        }

        /** Whether the text can follow `..`, `until`, `*` or `/` as it is. */
        boolean atom() {
            return base == null ? number >= 0 : number == 0 && !sum(base);
        }

        String operand() {
            return atom() ? text() : "(" + text() + ")";
        }

        Term plus(Term other) {
            if (other.base == null) {
                return new Term(base, number + other.number);
            }
            return new Term(base == null ? other.base : base + " + " + other.base, number + other.number);
        }

        Term minus(Term other) {
            if (other.base == null) {
                return new Term(base, number - other.number);
            }
            String subtracted = sum(other.base) ? "(" + other.base + ")" : other.base;
            if (base == null && number != 0 && other.number == 0) {
                return new Term(number + " - " + subtracted, 0);
            }
            return new Term(base == null ? "-" + subtracted : base + " - " + subtracted, number - other.number);
        }

        Term times(Term other) {
            return other.is(1) ? this : new Term(operand() + " * " + other.operand(), 0);
        }

        Term dividedBy(Term other) {
            if (other.is(1)) {
                return this;
            }
            if (base == null && other.base == null && other.number != 0) {
                return number(number / other.number);
            }
            return new Term(operand() + " / " + other.operand(), 0);
        }
    }

    private CountingRewrite() {}

    /** Whether a sum or difference is written outside any parentheses. */
    private static boolean sum(String text) {
        int depth = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            depth += c == '(' ? 1 : c == ')' ? -1 : 0;
            if (depth == 0 && (c == '+' || c == '-') && i > 0 && text.charAt(i - 1) == ' ') {
                return true;
            }
        }
        return false;
    }

    /** The header of the counting loop and the value it declares first: `for (header) { val variable = value; ... }`. */
    public record Plan(String header, String value) {}

    /** The loop for the header `for (variable in start kind end step by)`; step is null when there is none. */
    static String of(String variable, String start, String kind, String end, String step) {
        Plan plan = plan(variable, variable.equals("j") ? "k" : "j", start, kind, end, step);
        return "`for (" + plan.header() + ") { val " + variable + " = " + plan.value() + "; ... }`";
    }

    /** The rewrite of the header with the loop counting in `counter`, a name the loop does not use. */
    public static Plan plan(String variable, String counter, String start, String kind, String end, String step) {
        Term from = Term.of(start);
        Term to = Term.of(end);
        Term by = step == null ? Term.number(1) : Term.of(step);
        Term index = Term.of(counter);
        boolean down = kind.equals("downTo");
        String header;
        if (down && by.is(1)) {
            header = counter + " in 0.." + (from.minus(to).atom() ? from.minus(to).text() : "(" + from.minus(to).text() + ")");
        } else {
            Term count = switch (kind) {
                case "downTo" -> from.minus(to).plus(by).dividedBy(by);
                case ".." -> to.minus(from).plus(by).dividedBy(by);
                default -> to.minus(from).plus(by.minus(Term.number(1))).dividedBy(by);
            };
            header = counter + " in 0 until " + count.text();
        }
        Term value = down ? from.minus(index.times(by)) : from.plus(index.times(by));
        return new Plan(header, value.text());
    }
}
