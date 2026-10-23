package org.axl.compiler.gen;
import axl.lang.*;
import org.jspecify.annotations.*;
import org.axl.compiler.ast.Expr;

@NullMarked public final class Lifts {
    private Lifts() {}
    /** Operands that become statements of their own. */
    public static boolean hoisted(Expr expr) {
        Nulls.param(expr, "expr");
        return needed(expr) || Chains.hasSafeStep(expr);
    }
    public static boolean numberAfterSafeCall(Expr.Elvis elvis) {
        Nulls.param(elvis, "elvis");
        return Chains.hasSafeStep(elvis.left()) && isNumber(elvis.right());
    }
    public static boolean isNumber(Expr expr) {
        Nulls.param(expr, "expr");
        final var digit = expr instanceof Expr.Literal expr$1 && Character.isDigit(expr$1.text().charAt(0));
        final var negative = expr instanceof Expr.Unary expr$2 && expr$2.op().equals("-") && expr$2.operand() instanceof Expr.Literal;
        return digit || negative;
    }
    public static boolean needed(Expr expr) {
        Nulls.param(expr, "expr");
        switch (expr) {
            case Expr.Try expr$1 -> {
                return true;
            }
            case Expr.Pipe expr$2 -> {
                return needed(expr$2.source()) || expr$2.stages().stream().anyMatch(stage ->
                        stage.name().equals("mapResult") || stage.args().stream().anyMatch(it -> needed(it)));
            }
            case Expr.Member expr$3 -> {
                return needed(expr$3.target());
            }
            case Expr.Call expr$4 -> {
                return neededInCall(expr$4);
            }
            case Expr.GenericNew expr$5 -> {
                return expr$5.args().stream().anyMatch(it -> hoisted(it));
            }
            case Expr.MethodRef expr$6 -> {
                return needed(expr$6.target());
            }
            case Expr.ClassLiteral expr$7 -> {
                return false;
            }
            case Expr.NotNull expr$8 -> {
                return needed(expr$8.target());
            }
            case Expr.Unary expr$9 -> {
                return needed(expr$9.operand());
            }
            case Expr.Binary expr$10 -> {
                return needed(expr$10.left()) || needed(expr$10.right());
            }
            case Expr.Elvis expr$11 -> {
                return needed(expr$11.left()) || needed(expr$11.right()) || numberAfterSafeCall(expr$11);
            }
            case Expr.Is expr$12 -> {
                return needed(expr$12.target());
            }
            case Expr.Conditional expr$13 -> {
                return needed(expr$13.condition()) || needed(expr$13.then()) || needed(expr$13.otherwise()) || thrownBranch(expr$13) != null;
            }
            case Expr.Throw expr$14 -> {
                return needed(expr$14.value());
            }
            case Expr.When expr$15 -> {
                return true;
            }
            case Expr.Paren expr$16 -> {
                return needed(expr$16.inner());
            }
            case Expr.Literal expr$17 -> {
                return false;
            }
            case Expr.Name expr$18 -> {
                return false;
            }
            case Expr.Attempt expr$19 -> {
                return false;
            }
            case Expr.Lambda expr$20 -> {
                return false;
            }
        }
    }
    /** The branch of an `if` value that throws, `throw x` of `if (c) throw x else v`, or null. */
    public static Expr.@Nullable Throw thrownBranch(Expr.Conditional c) {
        Nulls.param(c, "c");
        final var then = bare(c.then());
        if (then instanceof Expr.Throw then$1) {
            return then$1;
        }
        final var otherwise = bare(c.otherwise());
        return (otherwise instanceof Expr.Throw otherwise$2 ? otherwise$2 : null);
    }
    /** Whether a branch of an `if` value, or of one in its branches, throws. */
    public static boolean throwsInChain(Expr.Conditional c) {
        Nulls.param(c, "c");
        final var then = bare(c.then());
        final var otherwise = bare(c.otherwise());
        return thrownBranch(c) != null || (then instanceof Expr.Conditional then$1 && throwsInChain(then$1)) ||
                (otherwise instanceof Expr.Conditional otherwise$2 && throwsInChain(otherwise$2));
    }
    private static Expr bare(Expr e) {
        return (e instanceof Expr.Paren e$1 ? bare(e$1.inner()) : e);
    }
    private static boolean neededInCall(Expr.Call call) {
        final var target = call.target();
        final var inTarget = target != null && needed(target);
        return inTarget || call.args().stream().anyMatch(it -> hoisted(it));
    }
}
