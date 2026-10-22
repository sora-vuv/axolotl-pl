package org.axl.compiler.ast;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public sealed interface Stmt {
    Pos pos();
    /** `val` or `var`; type is null when it is left to javac. */
    public record Local(
            Pos pos,
            Pos namePos,
            String name,
            @Nullable TypeRef type,
            Expr init,
            boolean mutable) implements Stmt {
        public Local {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.param(init, "init");
        }
    }
    public record Assign(Pos pos, Expr target, String op, Expr value) implements Stmt {
        public Assign {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(op, "op");
            Nulls.param(value, "value");
        }
    }
    public record Return(Pos pos, @Nullable Expr value) implements Stmt {
        public Return {
            Nulls.param(pos, "pos");
        }
    }
    /**
     * `use (val reader = open()) { ... } else e -> handler`: the resource is closed after the block, and the
     * handler, a call or a `throw`, runs when opening, the block or closing throws. handler is null without `else` and
     * for an `else` that leaves the loop or the function, whose Jump or Return is exit; errorType is the class
     * `else e: IOException ->` catches, null for any `Exception`. name and namePos are null for `use (hold(lock)) { ... }`,
     * whose block does not need the resource.
     */
    public record Use(
            Pos pos,
            @Nullable Pos namePos,
            @Nullable String name,
            @Nullable TypeRef type,
            Expr resource,
            Block body,
            @Nullable String errorName,
            @Nullable Pos errorNamePos,
            @Nullable TypeRef errorType,
            @Nullable Expr handler,
            @Nullable Stmt exit) implements Stmt {
        public Use {
            Nulls.param(pos, "pos");
            Nulls.param(resource, "resource");
            Nulls.param(body, "body");
        }
    }
    /** `break` or `continue`, inside a loop. */
    public record Jump(Pos pos, boolean isBreak) implements Stmt {
        public Jump {
            Nulls.param(pos, "pos");
        }
    }
    /**
     * `attempt call() else e -> exit` on a line of its own, where exit, a Jump or a Return, leaves the loop or the
     * function when the call throws. errorName and errorNamePos are null without `e ->`, errorType without `e: T ->`.
     */
    public record AttemptExit(
            Pos pos,
            Expr body,
            @Nullable String errorName,
            @Nullable Pos errorNamePos,
            @Nullable TypeRef errorType,
            Stmt exit) implements Stmt {
        public AttemptExit {
            Nulls.param(pos, "pos");
            Nulls.param(body, "body");
            Nulls.param(exit, "exit");
        }
    }
    /** elseBranch is null, a Block or another If. */
    public record If(Pos pos, Expr condition, Block then, @Nullable Stmt elseBranch) implements Stmt {
        public If {
            Nulls.param(pos, "pos");
            Nulls.param(condition, "condition");
            Nulls.param(then, "then");
        }
    }
    public record While(Pos pos, Expr condition, Block body) implements Stmt {
        public While {
            Nulls.param(pos, "pos");
            Nulls.param(condition, "condition");
            Nulls.param(body, "body");
        }
    }
    /** `for (name in iterable) { ... }`. */
    public record For(Pos pos, Pos namePos, String name, Expr iterable, Block body) implements Stmt {
        public For {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.param(iterable, "iterable");
            Nulls.param(body, "body");
        }
    }
    /**
     * `for (name in from until to step by) { ... }`: kind is `until`, `..` or `downTo`, and step is null without
     * `step`. Java counts with a plain `for`, without a range object.
     */
    public record Count(
            Pos pos,
            Pos namePos,
            String name,
            Expr from,
            String kind,
            Expr to,
            @Nullable Expr step,
            Block body) implements Stmt {
        public Count {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.param(from, "from");
            Nulls.param(kind, "kind");
            Nulls.param(to, "to");
            Nulls.param(body, "body");
        }
    }
    public record ExprStmt(Pos pos, Expr expr) implements Stmt {
        public ExprStmt {
            Nulls.param(pos, "pos");
            Nulls.param(expr, "expr");
        }
    }
    public record Block(Pos pos, List<Stmt> statements, Pos end) implements Stmt {
        public Block {
            Nulls.param(pos, "pos");
            Nulls.elements(statements, "statements");
            Nulls.param(end, "end");
        }
    }
}
