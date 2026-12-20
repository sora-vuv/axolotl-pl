package org.axl.lsp;

import java.util.ArrayList;
import java.util.List;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.ast.Stmt;

/** The statements and lambdas of a file, with the text of the block, lambda or `when` arm around each statement. */
final class Statements {

    /** A statement and where its block, lambda or arm starts and ends. */
    private record Placed(Stmt statement, Pos from, Pos to) {}

    private final List<Placed> statements = new ArrayList<>();
    private final List<Expr.Lambda> lambdas = new ArrayList<>();

    private Statements(SourceFile file) {
        for (Decl decl : file.decls()) {
            switch (decl) {
                case Decl.Function fn -> function(fn);
                case Decl.Value value -> expr(value.init());
                case Decl.ClassDecl c -> {
                    c.methods().forEach(this::function);
                    c.properties().stream().filter(p -> p.init() != null).forEach(p -> expr(p.init()));
                }
                case Decl.DataClass d -> {
                    d.methods().forEach(this::function);
                    if (d.init() != null) {
                        block(d.init());
                    }
                }
                case Decl.EnumDecl e -> e.methods().forEach(this::function);
                case Decl.Interface i -> i.methods().forEach(this::function);
            }
        }
    }

    /** The innermost lambda whose text holds a position; null if none. */
    static Expr.Lambda lambdaAt(SourceFile file, Pos pos) {
        Expr.Lambda found = null;
        for (Expr.Lambda lambda : new Statements(file).lambdas) {
            if (Symbols.before(lambda.pos(), pos) && Symbols.before(pos, lambda.end()) && (found == null || Symbols.before(found.pos(), lambda.pos()))) {
                found = lambda;
            }
        }
        return found;
    }

    /** The innermost statement of a block, lambda or arm that holds a position, which starts before it; null if none. */
    static Stmt containing(SourceFile file, Pos pos) {
        Placed found = null;
        for (Placed placed : new Statements(file).statements) {
            boolean inside = Symbols.before(placed.from(), pos) && Symbols.before(pos, placed.to());
            boolean starts = Symbols.before(placed.statement().pos(), pos) && !placed.statement().pos().equals(pos);
            if (inside && starts && (found == null || Symbols.before(found.statement().pos(), placed.statement().pos()))) {
                found = placed;
            }
        }
        return found == null ? null : found.statement();
    }

    private void function(Decl.Function fn) {
        if (fn.body() != null) {
            block(fn.body());
        } else if (fn.exprBody() != null) {
            expr(fn.exprBody());
        }
    }

    private void block(Stmt.Block block) {
        statements(block.statements(), block.pos(), block.end());
    }

    private void statements(List<Stmt> list, Pos from, Pos to) {
        for (Stmt stmt : list) {
            statements.add(new Placed(stmt, from, to));
            inside(stmt);
        }
    }

    /** The parts of a statement; a statement that is part of another, such as an `else if`, holds no place of its own. */
    private void inside(Stmt stmt) {
        switch (stmt) {
            case Stmt.Local local -> expr(local.init());
            case Stmt.Assign assign -> {
                expr(assign.target());
                expr(assign.value());
            }
            case Stmt.Return ret -> {
                if (ret.value() != null) {
                    expr(ret.value());
                }
            }
            case Stmt.Use use -> {
                expr(use.resource());
                block(use.body());
                if (use.handler() != null) {
                    expr(use.handler());
                }
                if (use.exit() != null) {
                    inside(use.exit());
                }
            }
            case Stmt.Jump jump -> { }
            case Stmt.AttemptExit attempt -> {
                expr(attempt.body());
                inside(attempt.exit());
            }
            case Stmt.If ifStmt -> {
                expr(ifStmt.condition());
                block(ifStmt.then());
                if (ifStmt.elseBranch() != null) {
                    if (ifStmt.elseBranch() instanceof Stmt.Block elseBlock) {
                        block(elseBlock);
                    } else {
                        inside(ifStmt.elseBranch());
                    }
                }
            }
            case Stmt.While loop -> {
                expr(loop.condition());
                block(loop.body());
            }
            case Stmt.For loop -> {
                expr(loop.iterable());
                block(loop.body());
            }
            case Stmt.Count loop -> {
                expr(loop.from());
                expr(loop.to());
                if (loop.step() != null) {
                    expr(loop.step());
                }
                block(loop.body());
            }
            case Stmt.ExprStmt e -> expr(e.expr());
            case Stmt.Block block -> block(block);
        }
    }

    private void expr(Expr expr) {
        switch (expr) {
            case Expr.Lambda lambda -> {
                lambdas.add(lambda);
                statements(lambda.body(), lambda.pos(), lambda.end());
            }
            case Expr.When w -> {
                expr(w.subject());
                List<Expr.Arm> arms = w.arms();
                for (int i = 0; i < arms.size(); i++) {
                    statements(arms.get(i).body(), arms.get(i).pos(), i + 1 < arms.size() ? arms.get(i + 1).pos() : w.end());
                }
            }
            case Expr.Call c -> {
                if (c.target() != null) {
                    expr(c.target());
                }
                c.args().forEach(this::expr);
            }
            case Expr.Member m -> expr(m.target());
            case Expr.GenericNew g -> g.args().forEach(this::expr);
            case Expr.MethodRef r -> expr(r.target());
            case Expr.ClassLiteral c -> expr(c.target());
            case Expr.NotNull n -> expr(n.target());
            case Expr.Unary u -> expr(u.operand());
            case Expr.Binary b -> {
                expr(b.left());
                expr(b.right());
            }
            case Expr.Elvis e -> {
                expr(e.left());
                expr(e.right());
            }
            case Expr.Is i -> expr(i.target());
            case Expr.Conditional c -> {
                expr(c.condition());
                expr(c.then());
                expr(c.otherwise());
            }
            case Expr.Throw t -> expr(t.value());
            case Expr.Paren p -> expr(p.inner());
            case Expr.Try t -> expr(t.inner());
            case Expr.Attempt a -> {
                expr(a.body());
                expr(a.handler());
            }
            case Expr.Pipe p -> {
                expr(p.source());
                for (Expr.Stage stage : p.stages()) {
                    stage.args().forEach(this::expr);
                    if (stage.lambda() != null) {
                        expr(stage.lambda());
                    }
                }
            }
            case Expr.Literal l -> { }
            case Expr.Name n -> { }
        }
    }
}
