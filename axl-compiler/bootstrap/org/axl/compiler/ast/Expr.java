package org.axl.compiler.ast;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.math.BigInteger;
import java.util.List;

@NullMarked public sealed interface Expr {
    Pos pos();
    public record Literal(Pos pos, String text) implements Expr {
        public Literal {
            Nulls.param(pos, "pos");
            Nulls.param(text, "text");
        }
    }
    public record Name(Pos pos, String name) implements Expr {
        public Name {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
        }
    }
    /** `target.name` or `target?.name`. */
    public record Member(Pos pos, Expr target, String name, boolean safe) implements Expr {
        public Member {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(name, "name");
        }
    }
    /** `String.class`: the Class object of a type named by `target`, a name or a dotted path. */
    public record ClassLiteral(Pos pos, Expr target) implements Expr {
        public ClassLiteral {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
        }
    }
    /** `a.b.C` as text, or null for anything but names joined by `.`. */
    public static @Nullable String pathName(Expr e) {
        Nulls.param(e, "e");
        if (e instanceof Name e$1) {
            return e$1.name();
        }
        if (e instanceof Member e$2 && !e$2.safe()) {
            final var target = pathName(e$2.target());
            return (target == null ? null : target + "." + e$2.name());
        }
        return null;
    }
    /** The value of an integer literal, also negated or in parentheses: `2`, `-1`, `0xff`, `10L`; null for anything else. */
    public static @Nullable BigInteger integerValue(Expr e) {
        Nulls.param(e, "e");
        if (e instanceof Paren e$1) {
            return integerValue(e$1.inner());
        }
        if (e instanceof Unary e$2 && e$2.op().equals("-")) {
            return Nulls.map(integerValue(e$2.operand()), $n1 -> $n1.negate());
        }
        if (!(e instanceof Literal e$3)) {
            return null;
        }
        final var text = e$3.text().replace("_", "").replaceFirst("[lL]$", "");
        if (text.matches("0[xX][0-9a-fA-F]+")) {
            return new BigInteger(text.substring(2), 16);
        }
        return (text.matches("[0-9]+") ? new BigInteger(text) : null);
    }
    /**
     * `name(args)` when target is null, otherwise `target.name(args)` or `target?.name(args)`. spread: the last argument is
     * `*xs`, whose elements are the values of a `vararg` parameter.
     */
    public record Call(Pos pos, @Nullable Expr target, String name, List<Expr> args, boolean safe, boolean spread) implements Expr {
        public Call {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(args, "args");
        }
    }
    /**
     * `Name<T>(args)` or `Name<>(args)`. anonymous: `TypeReference<List<Book>>() {}`, an anonymous subclass without members,
     * which keeps its type arguments at run time for Jackson's `TypeReference` and Spring's `ParameterizedTypeReference`.
     */
    public record GenericNew(Pos pos, String type, List<TypeRef> typeArgs, List<Expr> args, boolean anonymous) implements Expr {
        public GenericNew {
            Nulls.param(pos, "pos");
            Nulls.param(type, "type");
            Nulls.elements(typeArgs, "typeArgs");
            Nulls.elements(args, "args");
        }
    }
    public record MethodRef(Pos pos, Expr target, String name) implements Expr {
        public MethodRef {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(name, "name");
        }
    }
    /** `target!!`: fails with NullPointerException when the value is null. */
    public record NotNull(Pos pos, Expr target) implements Expr {
        public NotNull {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
        }
    }
    public record Unary(Pos pos, String op, Expr operand) implements Expr {
        public Unary {
            Nulls.param(pos, "pos");
            Nulls.param(op, "op");
            Nulls.param(operand, "operand");
        }
    }
    public record Binary(Pos pos, String op, Expr left, Expr right) implements Expr {
        public Binary {
            Nulls.param(pos, "pos");
            Nulls.param(op, "op");
            Nulls.param(left, "left");
            Nulls.param(right, "right");
        }
    }
    /** `target is Type` or `target !is Type`; type has no arguments. */
    public record Is(Pos pos, Expr target, TypeRef type, boolean negated) implements Expr {
        public Is {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(type, "type");
        }
    }
    /**
     * `when (subject) { arms }`. bindingName is set for `when (val name = subject)`; an arm without
     * conditions is the `else` arm.
     */
    public record When(
            Pos pos,
            @Nullable String bindingName,
            @Nullable Pos bindingPos,
            Expr subject,
            List<Arm> arms,
            Pos end) implements Expr {
        public When {
            Nulls.param(pos, "pos");
            Nulls.param(subject, "subject");
            Nulls.elements(arms, "arms");
            Nulls.param(end, "end");
        }
    }
    /** A block arm has its statements in body; an expression arm has one expression statement. */
    public record Arm(Pos pos, List<Cond> conditions, List<Stmt> body, boolean block) {
        public Arm {
            Nulls.param(pos, "pos");
            Nulls.elements(conditions, "conditions");
            Nulls.elements(body, "body");
        }
    }
    /** `is Type` when type is set, otherwise the constant: a literal, a negative number or a constant's name. */
    public record Cond(Pos pos, @Nullable TypeRef type, @Nullable Literal constant) {
        public Cond {
            Nulls.param(pos, "pos");
        }
    }
    /** `if (condition) then else otherwise` giving a value. */
    public record Conditional(Pos pos, Expr condition, Expr then, Expr otherwise) implements Expr {
        public Conditional {
            Nulls.param(pos, "pos");
            Nulls.param(condition, "condition");
            Nulls.param(then, "then");
            Nulls.param(otherwise, "otherwise");
        }
    }
    /** `throw value`, as a statement or as the value of a branch of a `when`. */
    public record Throw(Pos pos, Expr value) implements Expr {
        public Throw {
            Nulls.param(pos, "pos");
            Nulls.param(value, "value");
        }
    }
    public record Elvis(Pos pos, Expr left, Expr right) implements Expr {
        public Elvis {
            Nulls.param(pos, "pos");
            Nulls.param(left, "left");
            Nulls.param(right, "right");
        }
    }
    public record Paren(Pos pos, Expr inner) implements Expr {
        public Paren {
            Nulls.param(pos, "pos");
            Nulls.param(inner, "inner");
        }
    }
    public record Try(Pos pos, Expr inner) implements Expr {
        public Try {
            Nulls.param(pos, "pos");
            Nulls.param(inner, "inner");
        }
    }
    /**
     * `attempt body else handler`; errorName and errorNamePos are null without `else e ->`. errorType is the class
     * `else e: IOException ->` catches, null for any `Exception`.
     */
    public record Attempt(
            Pos pos,
            Expr body,
            @Nullable String errorName,
            @Nullable Pos errorNamePos,
            @Nullable TypeRef errorType,
            Expr handler) implements Expr {
        public Attempt {
            Nulls.param(pos, "pos");
            Nulls.param(body, "body");
            Nulls.param(handler, "handler");
        }
    }
    /** arrow is true when the parameter list is written out, even if empty: `{ -> f() }`. */
    public record Lambda(
            Pos pos,
            List<Param> params,
            boolean arrow,
            List<Stmt> body,
            Pos end) implements Expr {
        public Lambda {
            Nulls.param(pos, "pos");
            Nulls.elements(params, "params");
            Nulls.elements(body, "body");
            Nulls.param(end, "end");
        }
    }
    public record Param(Pos pos, String name, @Nullable TypeRef type, List<Decl.Annotation> annotations) {
        public Param {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(annotations, "annotations");
        }
    }
    /** `source |> stage |> stage`. */
    public record Pipe(Pos pos, Expr source, List<Stage> stages) implements Expr {
        public Pipe {
            Nulls.param(pos, "pos");
            Nulls.param(source, "source");
            Nulls.elements(stages, "stages");
        }
    }
    /** A pipe stage: a name with optional arguments and an optional trailing lambda. */
    public record Stage(Pos pos, String name, List<Expr> args, @Nullable Lambda lambda) {
        public Stage {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(args, "args");
        }
    }
}
