package org.axl.compiler.check;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Stmt;
import org.axl.compiler.ast.Stmt.Return;

@NullMarked public final class Whens {
    private Whens() {}
    /** The arm's statements with its value, the last expression, returned: `return when (x) {...}`. */
    public static List<Stmt> returning(Expr.Arm arm) {
        Nulls.param(arm, "arm");
        final var statements = new ArrayList<Stmt>(arm.body());
        if (statements.isEmpty()) {
            return statements;
        }
        final var last = statements.getLast();
        if (last instanceof Stmt.ExprStmt last$1 && !(last$1.expr() instanceof Expr.Throw)) {
            statements.set(statements.size() - 1, new Return(last$1.pos(), last$1.expr()));
        }
        return statements;
    }
    /**
     * The values of an `if` statement that ends a branch of a `when` that gives a value, `if (c) { ...; a } else { b }`: the
     * statements `a` and `b`, which the branch gives in Java with `yield` or `return`. Null when a branch of the `if` ends
     * otherwise, when it has no `else` or when all of them throw.
     */
    public static @Nullable List<Stmt.ExprStmt> ifValues(Stmt stmt) {
        Nulls.param(stmt, "stmt");
        if (!(stmt instanceof Stmt.If stmt$1)) {
            return null;
        }
        final var elseBranch = stmt$1.elseBranch();
        if (elseBranch == null) {
            return null;
        }
        final var values = new ArrayList<Stmt.ExprStmt>();
        final var then = blockValues(stmt$1.then().statements());
        final var otherwise = (elseBranch instanceof Stmt.Block elseBranch$2 ? blockValues(elseBranch$2.statements()) : ifValues(elseBranch));
        if (then == null || otherwise == null) {
            return null;
        }
        values.addAll(then);
        values.addAll(otherwise);
        return (values.isEmpty() ? null : values);
    }
    private static @Nullable List<Stmt.ExprStmt> blockValues(List<Stmt> body) {
        if (body.isEmpty()) {
            return null;
        }
        final var last = body.getLast();
        if (last instanceof Stmt.ExprStmt last$1) {
            return (last$1.expr() instanceof Expr.Throw ? List.of() : List.of(last$1));
        }
        return ifValues(last);
    }
}
