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
        public Local withPos(Pos pos) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
        public Local withNamePos(Pos namePos) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
        public Local withName(String name) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
        public Local withType(@Nullable TypeRef type) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
        public Local withInit(Expr init) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
        public Local withMutable(boolean mutable) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
    }
    public record Assign(Pos pos, Expr target, String op, Expr value) implements Stmt {
        public Assign {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(op, "op");
            Nulls.param(value, "value");
        }
        public Assign withPos(Pos pos) {
            return new Assign(pos, target, op, value);
        }
        public Assign withTarget(Expr target) {
            return new Assign(pos, target, op, value);
        }
        public Assign withOp(String op) {
            return new Assign(pos, target, op, value);
        }
        public Assign withValue(Expr value) {
            return new Assign(pos, target, op, value);
        }
    }
    public record Return(Pos pos, @Nullable Expr value) implements Stmt {
        public Return {
            Nulls.param(pos, "pos");
        }
        public Return withPos(Pos pos) {
            return new Return(pos, value);
        }
        public Return withValue(@Nullable Expr value) {
            return new Return(pos, value);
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
        public Use withPos(Pos pos) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        public Use withNamePos(@Nullable Pos namePos) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        public Use withName(@Nullable String name) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        public Use withType(@Nullable TypeRef type) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        public Use withResource(Expr resource) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        public Use withBody(Block body) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        public Use withErrorName(@Nullable String errorName) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        public Use withErrorNamePos(@Nullable Pos errorNamePos) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        public Use withErrorType(@Nullable TypeRef errorType) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        public Use withHandler(@Nullable Expr handler) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        public Use withExit(@Nullable Stmt exit) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
    }
    /** `break` or `continue`, inside a loop. */
    public record Jump(Pos pos, boolean isBreak) implements Stmt {
        public Jump {
            Nulls.param(pos, "pos");
        }
        public Jump withPos(Pos pos) {
            return new Jump(pos, isBreak);
        }
        public Jump withIsBreak(boolean isBreak) {
            return new Jump(pos, isBreak);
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
        public AttemptExit withPos(Pos pos) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
        public AttemptExit withBody(Expr body) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
        public AttemptExit withErrorName(@Nullable String errorName) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
        public AttemptExit withErrorNamePos(@Nullable Pos errorNamePos) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
        public AttemptExit withErrorType(@Nullable TypeRef errorType) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
        public AttemptExit withExit(Stmt exit) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
    }
    /** elseBranch is null, a Block or another If. */
    public record If(Pos pos, Expr condition, Block then, @Nullable Stmt elseBranch) implements Stmt {
        public If {
            Nulls.param(pos, "pos");
            Nulls.param(condition, "condition");
            Nulls.param(then, "then");
        }
        public If withPos(Pos pos) {
            return new If(pos, condition, then, elseBranch);
        }
        public If withCondition(Expr condition) {
            return new If(pos, condition, then, elseBranch);
        }
        public If withThen(Block then) {
            return new If(pos, condition, then, elseBranch);
        }
        public If withElseBranch(@Nullable Stmt elseBranch) {
            return new If(pos, condition, then, elseBranch);
        }
    }
    public record While(Pos pos, Expr condition, Block body) implements Stmt {
        public While {
            Nulls.param(pos, "pos");
            Nulls.param(condition, "condition");
            Nulls.param(body, "body");
        }
        public While withPos(Pos pos) {
            return new While(pos, condition, body);
        }
        public While withCondition(Expr condition) {
            return new While(pos, condition, body);
        }
        public While withBody(Block body) {
            return new While(pos, condition, body);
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
        public For withPos(Pos pos) {
            return new For(pos, namePos, name, iterable, body);
        }
        public For withNamePos(Pos namePos) {
            return new For(pos, namePos, name, iterable, body);
        }
        public For withName(String name) {
            return new For(pos, namePos, name, iterable, body);
        }
        public For withIterable(Expr iterable) {
            return new For(pos, namePos, name, iterable, body);
        }
        public For withBody(Block body) {
            return new For(pos, namePos, name, iterable, body);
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
        public Count withPos(Pos pos) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        public Count withNamePos(Pos namePos) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        public Count withName(String name) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        public Count withFrom(Expr from) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        public Count withKind(String kind) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        public Count withTo(Expr to) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        public Count withStep(@Nullable Expr step) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        public Count withBody(Block body) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
    }
    public record ExprStmt(Pos pos, Expr expr) implements Stmt {
        public ExprStmt {
            Nulls.param(pos, "pos");
            Nulls.param(expr, "expr");
        }
        public ExprStmt withPos(Pos pos) {
            return new ExprStmt(pos, expr);
        }
        public ExprStmt withExpr(Expr expr) {
            return new ExprStmt(pos, expr);
        }
    }
    public record Block(Pos pos, List<Stmt> statements, Pos end) implements Stmt {
        public Block {
            Nulls.param(pos, "pos");
            Nulls.elements(statements, "statements");
            Nulls.param(end, "end");
        }
        public Block withPos(Pos pos) {
            return new Block(pos, statements, end);
        }
        public Block withStatements(List<Stmt> statements) {
            return new Block(pos, statements, end);
        }
        public Block withEnd(Pos end) {
            return new Block(pos, statements, end);
        }
    }
}
