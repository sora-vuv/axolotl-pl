package org.axl.compiler.parse;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.antlr.v4.runtime.Token;

/**
 * Count up and compute the original value so that `continue` still advances the loop.
 * Only show a concrete replacement when we can also safely apply it.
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

        boolean decimalInt(String source) {
            return base == null && number > Integer.MIN_VALUE && number <= Integer.MAX_VALUE && text().equals(source);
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

    private static final List<String> COUNTERS = List.of("j", "k", "l", "m", "n", "p", "q");
    private final List<Token> tokens;
    private final Set<String> names = new HashSet<>();
    private int next;

    public CountingRewrite(List<Token> tokens) {
        this.tokens = tokens;
    }

    /**
     * Reserve a distinct counter for each eligible loop in source order. When a pass rewrites only
     * the outer loop, its name is then in the file and the inner loop keeps the same suggestion.
     */
    private String counter() {
        if (next == 0) {
            for (Token token : tokens) {
                if (token.getType() == AxolotlParser.IDENTIFIER) {
                    names.add(token.getText().replace("`", ""));
                }
            }
        }
        String name;
        do {
            name = next < COUNTERS.size() ? COUNTERS.get(next) : "j" + (next - COUNTERS.size() + 2);
            next++;
        } while (names.contains(name));
        return name;
    }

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
    public record Plan(String header, String value) {
        String example(String variable) {
            return "`for (" + header + ") { val " + variable + " = " + value + "; ... }`";
        }
    }

    /**
     * The suggested loop can read the start and step again, and its count can overflow. Apply it automatically only for
     * decimal Int literals whose distance and inclusive count fit. Adding a negative start can print its absolute value,
     * which would not fit for Integer.MIN_VALUE.
     */
    public Plan automatic(AxolotlParser.CountStatementContext count) {
        String kind = count.countKind().getText();
        if (!kind.equals("downTo") && count.countStep() == null) {
            return null;
        }
        Token close = count.RPAREN().getSymbol();
        if (count.getStart().getLine() != close.getLine()
                || tokens.subList(count.getStart().getTokenIndex(), close.getTokenIndex()).stream()
                        .anyMatch(t -> t.getType() == AxolotlParser.LINE_COMMENT || t.getType() == AxolotlParser.BLOCK_COMMENT)) {
            return null;
        }
        String start = count.expression(0).getText();
        String end = count.expression(1).getText();
        String step = count.countStep() == null ? null : count.countStep().expression().getText();
        Term from = Term.of(start);
        Term to = Term.of(end);
        Term by = step == null ? Term.number(1) : Term.of(step);
        if (!from.decimalInt(start) || !to.decimalInt(end) || step != null && (!by.decimalInt(step) || by.number <= 0)
                || Math.abs(from.number - to.number) >= Integer.MAX_VALUE) {
            return null;
        }
        return plan(count.identifier().getText(), counter(), start, kind, end, step);
    }

    /**
     * The algebraic form for stable bounds and a positive step, assuming the arithmetic fits.
     * For a rewrite of source code use {@link #automatic} to check those conditions first.
     */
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
