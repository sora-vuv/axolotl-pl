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
        /** Creates the record, checking the values of its fields. */
        public Local {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.param(init, "init");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Local withPos(Pos pos) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public Local withNamePos(Pos namePos) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Local withName(String name) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
        /**
         * Returns a copy with {@code type} set to the given value.
         *
         * @param type the new value
         * @return the copy
         */
        public Local withType(@Nullable TypeRef type) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
        /**
         * Returns a copy with {@code init} set to the given value.
         *
         * @param init the new value
         * @return the copy
         */
        public Local withInit(Expr init) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
        /**
         * Returns a copy with {@code mutable} set to the given value.
         *
         * @param mutable the new value
         * @return the copy
         */
        public Local withMutable(boolean mutable) {
            return new Local(pos, namePos, name, type, init, mutable);
        }
    }
    public record Assign(Pos pos, Expr target, String op, Expr value) implements Stmt {
        /** Creates the record, checking the values of its fields. */
        public Assign {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(op, "op");
            Nulls.param(value, "value");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Assign withPos(Pos pos) {
            return new Assign(pos, target, op, value);
        }
        /**
         * Returns a copy with {@code target} set to the given value.
         *
         * @param target the new value
         * @return the copy
         */
        public Assign withTarget(Expr target) {
            return new Assign(pos, target, op, value);
        }
        /**
         * Returns a copy with {@code op} set to the given value.
         *
         * @param op the new value
         * @return the copy
         */
        public Assign withOp(String op) {
            return new Assign(pos, target, op, value);
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Assign withValue(Expr value) {
            return new Assign(pos, target, op, value);
        }
    }
    public record Return(Pos pos, @Nullable Expr value) implements Stmt {
        /** Creates the record, checking the values of its fields. */
        public Return {
            Nulls.param(pos, "pos");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Return withPos(Pos pos) {
            return new Return(pos, value);
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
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
        /** Creates the record, checking the values of its fields. */
        public Use {
            Nulls.param(pos, "pos");
            Nulls.param(resource, "resource");
            Nulls.param(body, "body");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Use withPos(Pos pos) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public Use withNamePos(@Nullable Pos namePos) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Use withName(@Nullable String name) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        /**
         * Returns a copy with {@code type} set to the given value.
         *
         * @param type the new value
         * @return the copy
         */
        public Use withType(@Nullable TypeRef type) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        /**
         * Returns a copy with {@code resource} set to the given value.
         *
         * @param resource the new value
         * @return the copy
         */
        public Use withResource(Expr resource) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        /**
         * Returns a copy with {@code body} set to the given value.
         *
         * @param body the new value
         * @return the copy
         */
        public Use withBody(Block body) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        /**
         * Returns a copy with {@code errorName} set to the given value.
         *
         * @param errorName the new value
         * @return the copy
         */
        public Use withErrorName(@Nullable String errorName) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        /**
         * Returns a copy with {@code errorNamePos} set to the given value.
         *
         * @param errorNamePos the new value
         * @return the copy
         */
        public Use withErrorNamePos(@Nullable Pos errorNamePos) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        /**
         * Returns a copy with {@code errorType} set to the given value.
         *
         * @param errorType the new value
         * @return the copy
         */
        public Use withErrorType(@Nullable TypeRef errorType) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        /**
         * Returns a copy with {@code handler} set to the given value.
         *
         * @param handler the new value
         * @return the copy
         */
        public Use withHandler(@Nullable Expr handler) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
        /**
         * Returns a copy with {@code exit} set to the given value.
         *
         * @param exit the new value
         * @return the copy
         */
        public Use withExit(@Nullable Stmt exit) {
            return new Use(pos, namePos, name, type, resource, body, errorName, errorNamePos, errorType, handler, exit);
        }
    }
    /** `break` or `continue`, inside a loop. */
    public record Jump(Pos pos, boolean isBreak) implements Stmt {
        /** Creates the record, checking the values of its fields. */
        public Jump {
            Nulls.param(pos, "pos");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Jump withPos(Pos pos) {
            return new Jump(pos, isBreak);
        }
        /**
         * Returns a copy with {@code isBreak} set to the given value.
         *
         * @param isBreak the new value
         * @return the copy
         */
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
        /** Creates the record, checking the values of its fields. */
        public AttemptExit {
            Nulls.param(pos, "pos");
            Nulls.param(body, "body");
            Nulls.param(exit, "exit");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public AttemptExit withPos(Pos pos) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
        /**
         * Returns a copy with {@code body} set to the given value.
         *
         * @param body the new value
         * @return the copy
         */
        public AttemptExit withBody(Expr body) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
        /**
         * Returns a copy with {@code errorName} set to the given value.
         *
         * @param errorName the new value
         * @return the copy
         */
        public AttemptExit withErrorName(@Nullable String errorName) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
        /**
         * Returns a copy with {@code errorNamePos} set to the given value.
         *
         * @param errorNamePos the new value
         * @return the copy
         */
        public AttemptExit withErrorNamePos(@Nullable Pos errorNamePos) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
        /**
         * Returns a copy with {@code errorType} set to the given value.
         *
         * @param errorType the new value
         * @return the copy
         */
        public AttemptExit withErrorType(@Nullable TypeRef errorType) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
        /**
         * Returns a copy with {@code exit} set to the given value.
         *
         * @param exit the new value
         * @return the copy
         */
        public AttemptExit withExit(Stmt exit) {
            return new AttemptExit(pos, body, errorName, errorNamePos, errorType, exit);
        }
    }
    /** elseBranch is null, a Block or another If. */
    public record If(Pos pos, Expr condition, Block then, @Nullable Stmt elseBranch) implements Stmt {
        /** Creates the record, checking the values of its fields. */
        public If {
            Nulls.param(pos, "pos");
            Nulls.param(condition, "condition");
            Nulls.param(then, "then");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public If withPos(Pos pos) {
            return new If(pos, condition, then, elseBranch);
        }
        /**
         * Returns a copy with {@code condition} set to the given value.
         *
         * @param condition the new value
         * @return the copy
         */
        public If withCondition(Expr condition) {
            return new If(pos, condition, then, elseBranch);
        }
        /**
         * Returns a copy with {@code then} set to the given value.
         *
         * @param then the new value
         * @return the copy
         */
        public If withThen(Block then) {
            return new If(pos, condition, then, elseBranch);
        }
        /**
         * Returns a copy with {@code elseBranch} set to the given value.
         *
         * @param elseBranch the new value
         * @return the copy
         */
        public If withElseBranch(@Nullable Stmt elseBranch) {
            return new If(pos, condition, then, elseBranch);
        }
    }
    public record While(Pos pos, Expr condition, Block body) implements Stmt {
        /** Creates the record, checking the values of its fields. */
        public While {
            Nulls.param(pos, "pos");
            Nulls.param(condition, "condition");
            Nulls.param(body, "body");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public While withPos(Pos pos) {
            return new While(pos, condition, body);
        }
        /**
         * Returns a copy with {@code condition} set to the given value.
         *
         * @param condition the new value
         * @return the copy
         */
        public While withCondition(Expr condition) {
            return new While(pos, condition, body);
        }
        /**
         * Returns a copy with {@code body} set to the given value.
         *
         * @param body the new value
         * @return the copy
         */
        public While withBody(Block body) {
            return new While(pos, condition, body);
        }
    }
    /** `for (name in iterable) { ... }`. */
    public record For(Pos pos, Pos namePos, String name, Expr iterable, Block body) implements Stmt {
        /** Creates the record, checking the values of its fields. */
        public For {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.param(iterable, "iterable");
            Nulls.param(body, "body");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public For withPos(Pos pos) {
            return new For(pos, namePos, name, iterable, body);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public For withNamePos(Pos namePos) {
            return new For(pos, namePos, name, iterable, body);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public For withName(String name) {
            return new For(pos, namePos, name, iterable, body);
        }
        /**
         * Returns a copy with {@code iterable} set to the given value.
         *
         * @param iterable the new value
         * @return the copy
         */
        public For withIterable(Expr iterable) {
            return new For(pos, namePos, name, iterable, body);
        }
        /**
         * Returns a copy with {@code body} set to the given value.
         *
         * @param body the new value
         * @return the copy
         */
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
        /** Creates the record, checking the values of its fields. */
        public Count {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.param(from, "from");
            Nulls.param(kind, "kind");
            Nulls.param(to, "to");
            Nulls.param(body, "body");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Count withPos(Pos pos) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public Count withNamePos(Pos namePos) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Count withName(String name) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        /**
         * Returns a copy with {@code from} set to the given value.
         *
         * @param from the new value
         * @return the copy
         */
        public Count withFrom(Expr from) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        /**
         * Returns a copy with {@code kind} set to the given value.
         *
         * @param kind the new value
         * @return the copy
         */
        public Count withKind(String kind) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        /**
         * Returns a copy with {@code to} set to the given value.
         *
         * @param to the new value
         * @return the copy
         */
        public Count withTo(Expr to) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        /**
         * Returns a copy with {@code step} set to the given value.
         *
         * @param step the new value
         * @return the copy
         */
        public Count withStep(@Nullable Expr step) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
        /**
         * Returns a copy with {@code body} set to the given value.
         *
         * @param body the new value
         * @return the copy
         */
        public Count withBody(Block body) {
            return new Count(pos, namePos, name, from, kind, to, step, body);
        }
    }
    public record ExprStmt(Pos pos, Expr expr) implements Stmt {
        /** Creates the record, checking the values of its fields. */
        public ExprStmt {
            Nulls.param(pos, "pos");
            Nulls.param(expr, "expr");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public ExprStmt withPos(Pos pos) {
            return new ExprStmt(pos, expr);
        }
        /**
         * Returns a copy with {@code expr} set to the given value.
         *
         * @param expr the new value
         * @return the copy
         */
        public ExprStmt withExpr(Expr expr) {
            return new ExprStmt(pos, expr);
        }
    }
    public record Block(Pos pos, List<Stmt> statements, Pos end) implements Stmt {
        /** Creates the record, checking the values of its fields. */
        public Block {
            Nulls.param(pos, "pos");
            Nulls.elements(statements, "statements");
            Nulls.param(end, "end");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Block withPos(Pos pos) {
            return new Block(pos, statements, end);
        }
        /**
         * Returns a copy with {@code statements} set to the given value.
         *
         * @param statements the new value
         * @return the copy
         */
        public Block withStatements(List<Stmt> statements) {
            return new Block(pos, statements, end);
        }
        /**
         * Returns a copy with {@code end} set to the given value.
         *
         * @param end the new value
         * @return the copy
         */
        public Block withEnd(Pos end) {
            return new Block(pos, statements, end);
        }
    }
}
