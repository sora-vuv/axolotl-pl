package org.axl.compiler.gen;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.axl.compiler.ast.Expr;

@NullMarked public final class Chains {
    private Chains() {}
    /** args is null for a field access. */
    public record Step(String name, @Nullable List<Expr> args, boolean safe, int line) {
        public Step {
            Nulls.param(name, "name");
            if (args != null) {
                Nulls.elements(args, "args");
            }
        }
        public Step withName(String name) {
            return new Step(name, args, safe, line);
        }
        public Step withArgs(@Nullable List<Expr> args) {
            return new Step(name, args, safe, line);
        }
        public Step withSafe(boolean safe) {
            return new Step(name, args, safe, line);
        }
        public Step withLine(int line) {
            return new Step(name, args, safe, line);
        }
    }
    public record Chain(Expr base, List<Step> steps) {
        public Chain {
            Nulls.param(base, "base");
            Nulls.elements(steps, "steps");
        }
        public Chain withBase(Expr base) {
            return new Chain(base, steps);
        }
        public Chain withSteps(List<Step> steps) {
            return new Chain(base, steps);
        }
    }
    public static Chain flatten(Expr expr) {
        Nulls.param(expr, "expr");
        switch (expr) {
            case Expr.Member expr$1 -> {
                return extend(flatten(expr$1.target()), new Step(expr$1.name(), null, expr$1.safe(), expr$1.pos().line()));
            }
            case Expr.Call expr$2 -> {
                return ofCall(expr$2);
            }
            default -> {
                return new Chain(expr, new ArrayList<Step>());
            }
        }
    }
    private static Chain ofCall(Expr.Call call) {
        final var target = call.target();
        if (target == null) {
            return new Chain(call, new ArrayList<Step>());
        }
        return extend(flatten(target), new Step(call.name(), call.args(), call.safe(), call.pos().line()));
    }
    /** As flatten, with `p.name` read through its accessor, `p.name()`, where accessor says so. */
    public static Chain flattenReading(Expr expr, Predicate<Expr.Member> accessor) {
        Nulls.param(expr, "expr");
        Nulls.param(accessor, "accessor");
        if (expr instanceof Expr.Member expr$1) {
            final @Nullable List<Expr> args = (accessor.test(expr$1) ? List.of() : null);
            return extend(flattenReading(expr$1.target(), accessor), new Step(expr$1.name(), args, expr$1.safe(), expr$1.pos().line()));
        }
        final var target = (expr instanceof Expr.Call expr$2 ? expr$2.target() : null);
        if (!(expr instanceof Expr.Call expr$3) || target == null) {
            return new Chain(expr, new ArrayList<Step>());
        }
        return extend(flattenReading(target, accessor), new Step(expr$3.name(), expr$3.args(), expr$3.safe(), expr$3.pos().line()));
    }
    private static Chain extend(Chain chain, Step step) {
        final var steps = new ArrayList<Step>(chain.steps());
        steps.add(step);
        return new Chain(chain.base(), steps);
    }
    public static boolean hasSafeStep(Expr expr) {
        Nulls.param(expr, "expr");
        final var isAccess = expr instanceof Expr.Member expr$1 || (expr instanceof Expr.Call expr$2 && expr$2.target() != null);
        return isAccess && flatten(expr).steps().stream().anyMatch(it -> it.safe());
    }
}
