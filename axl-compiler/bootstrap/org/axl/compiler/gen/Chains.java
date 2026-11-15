package org.axl.compiler.gen;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.TypeRef;

@NullMarked public final class Chains {
    private Chains() {}
    /** args is null for a field access. */
    public record Step(String name, @Nullable List<Expr> args, boolean safe, int line, List<TypeRef> typeArgs) {
        /** Creates the record, checking the values of its fields. */
        public Step {
            Nulls.param(name, "name");
            if (args != null) {
                Nulls.elements(args, "args");
            }
            Nulls.elements(typeArgs, "typeArgs");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Step withName(String name) {
            return new Step(name, args, safe, line, typeArgs);
        }
        /**
         * Returns a copy with {@code args} set to the given value.
         *
         * @param args the new value
         * @return the copy
         */
        public Step withArgs(@Nullable List<Expr> args) {
            return new Step(name, args, safe, line, typeArgs);
        }
        /**
         * Returns a copy with {@code safe} set to the given value.
         *
         * @param safe the new value
         * @return the copy
         */
        public Step withSafe(boolean safe) {
            return new Step(name, args, safe, line, typeArgs);
        }
        /**
         * Returns a copy with {@code line} set to the given value.
         *
         * @param line the new value
         * @return the copy
         */
        public Step withLine(int line) {
            return new Step(name, args, safe, line, typeArgs);
        }
        /**
         * Returns a copy with {@code typeArgs} set to the given value.
         *
         * @param typeArgs the new value
         * @return the copy
         */
        public Step withTypeArgs(List<TypeRef> typeArgs) {
            return new Step(name, args, safe, line, typeArgs);
        }
    }
    public record Chain(Expr base, List<Step> steps) {
        /** Creates the record, checking the values of its fields. */
        public Chain {
            Nulls.param(base, "base");
            Nulls.elements(steps, "steps");
        }
        /**
         * Returns a copy with {@code base} set to the given value.
         *
         * @param base the new value
         * @return the copy
         */
        public Chain withBase(Expr base) {
            return new Chain(base, steps);
        }
        /**
         * Returns a copy with {@code steps} set to the given value.
         *
         * @param steps the new value
         * @return the copy
         */
        public Chain withSteps(List<Step> steps) {
            return new Chain(base, steps);
        }
    }
    public static Chain flatten(Expr expr) {
        Nulls.param(expr, "expr");
        switch (expr) {
            case Expr.Member expr$1 -> {
                return extend(flatten(expr$1.target()), new Step(expr$1.name(), null, expr$1.safe(), expr$1.pos().line(), List.of()));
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
        return extend(flatten(target), new Step(call.name(), call.args(), call.safe(), call.pos().line(), call.typeArgs()));
    }
    /** As flatten, with `p.name` read through its accessor, `p.name()`, where accessor says so. */
    public static Chain flattenReading(Expr expr, Predicate<Expr.Member> accessor) {
        Nulls.param(expr, "expr");
        Nulls.param(accessor, "accessor");
        if (expr instanceof Expr.Member expr$1) {
            final @Nullable List<Expr> args = (accessor.test(expr$1) ? List.of() : null);
            return extend(flattenReading(expr$1.target(), accessor), new Step(expr$1.name(), args, expr$1.safe(), expr$1.pos().line(), List.of()));
        }
        final var target = (expr instanceof Expr.Call expr$2 ? expr$2.target() : null);
        if (!(expr instanceof Expr.Call expr$3) || target == null) {
            return new Chain(expr, new ArrayList<Step>());
        }
        return extend(flattenReading(target, accessor), new Step(expr$3.name(), expr$3.args(), expr$3.safe(), expr$3.pos().line(), expr$3.typeArgs()));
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
