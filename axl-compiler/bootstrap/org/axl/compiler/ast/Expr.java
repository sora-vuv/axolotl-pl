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
        public Literal withPos(Pos pos) {
            return new Literal(pos, text);
        }
        public Literal withText(String text) {
            return new Literal(pos, text);
        }
    }
    public record Name(Pos pos, String name) implements Expr {
        public Name {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
        }
        public Name withPos(Pos pos) {
            return new Name(pos, name);
        }
        public Name withName(String name) {
            return new Name(pos, name);
        }
    }
    /** `target.name` or `target?.name`. */
    public record Member(Pos pos, Expr target, String name, boolean safe) implements Expr {
        public Member {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(name, "name");
        }
        public Member withPos(Pos pos) {
            return new Member(pos, target, name, safe);
        }
        public Member withTarget(Expr target) {
            return new Member(pos, target, name, safe);
        }
        public Member withName(String name) {
            return new Member(pos, target, name, safe);
        }
        public Member withSafe(boolean safe) {
            return new Member(pos, target, name, safe);
        }
    }
    /** `String.class`: the Class object of a type named by `target`, a name or a dotted path. */
    public record ClassLiteral(Pos pos, Expr target) implements Expr {
        public ClassLiteral {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
        }
        public ClassLiteral withPos(Pos pos) {
            return new ClassLiteral(pos, target);
        }
        public ClassLiteral withTarget(Expr target) {
            return new ClassLiteral(pos, target);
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
     * `*xs`, whose elements are the values of a `vararg` parameter. labels: for each argument, the `name =` before it, or null.
     */
    public record Call(
            Pos pos,
            @Nullable Expr target,
            String name,
            List<Expr> args,
            boolean safe,
            boolean spread,
            List<@Nullable Label> labels) implements Expr {
        public Call {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(args, "args");
            Nulls.param(labels, "labels");
        }
        public Call withPos(Pos pos) {
            return new Call(pos, target, name, args, safe, spread, labels);
        }
        public Call withTarget(@Nullable Expr target) {
            return new Call(pos, target, name, args, safe, spread, labels);
        }
        public Call withName(String name) {
            return new Call(pos, target, name, args, safe, spread, labels);
        }
        public Call withArgs(List<Expr> args) {
            return new Call(pos, target, name, args, safe, spread, labels);
        }
        public Call withSafe(boolean safe) {
            return new Call(pos, target, name, args, safe, spread, labels);
        }
        public Call withSpread(boolean spread) {
            return new Call(pos, target, name, args, safe, spread, labels);
        }
        public Call withLabels(List<@Nullable Label> labels) {
            return new Call(pos, target, name, args, safe, spread, labels);
        }
    }
    /** `customer =` before an argument: the name of the parameter its value goes to, which the checker compares. */
    public record Label(Pos pos, String name) {
        public Label {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
        }
        public Label withPos(Pos pos) {
            return new Label(pos, name);
        }
        public Label withName(String name) {
            return new Label(pos, name);
        }
    }
    /**
     * `Name<T>(args)` or `Name<>(args)`. anonymous: `TypeReference<List<Book>>() {}`, an anonymous subclass without members,
     * which keeps its type arguments at run time for Jackson's `TypeReference` and Spring's `ParameterizedTypeReference`.
     */
    public record GenericNew(
            Pos pos,
            String type,
            List<TypeRef> typeArgs,
            List<Expr> args,
            boolean anonymous,
            List<@Nullable Label> labels) implements Expr {
        public GenericNew {
            Nulls.param(pos, "pos");
            Nulls.param(type, "type");
            Nulls.elements(typeArgs, "typeArgs");
            Nulls.elements(args, "args");
            Nulls.param(labels, "labels");
        }
        public GenericNew withPos(Pos pos) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
        public GenericNew withType(String type) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
        public GenericNew withTypeArgs(List<TypeRef> typeArgs) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
        public GenericNew withArgs(List<Expr> args) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
        public GenericNew withAnonymous(boolean anonymous) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
        public GenericNew withLabels(List<@Nullable Label> labels) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
    }
    public record MethodRef(Pos pos, Expr target, String name) implements Expr {
        public MethodRef {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(name, "name");
        }
        public MethodRef withPos(Pos pos) {
            return new MethodRef(pos, target, name);
        }
        public MethodRef withTarget(Expr target) {
            return new MethodRef(pos, target, name);
        }
        public MethodRef withName(String name) {
            return new MethodRef(pos, target, name);
        }
    }
    /** `target!!`: fails with NullPointerException when the value is null. */
    public record NotNull(Pos pos, Expr target) implements Expr {
        public NotNull {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
        }
        public NotNull withPos(Pos pos) {
            return new NotNull(pos, target);
        }
        public NotNull withTarget(Expr target) {
            return new NotNull(pos, target);
        }
    }
    public record Unary(Pos pos, String op, Expr operand) implements Expr {
        public Unary {
            Nulls.param(pos, "pos");
            Nulls.param(op, "op");
            Nulls.param(operand, "operand");
        }
        public Unary withPos(Pos pos) {
            return new Unary(pos, op, operand);
        }
        public Unary withOp(String op) {
            return new Unary(pos, op, operand);
        }
        public Unary withOperand(Expr operand) {
            return new Unary(pos, op, operand);
        }
    }
    public record Binary(Pos pos, String op, Expr left, Expr right) implements Expr {
        public Binary {
            Nulls.param(pos, "pos");
            Nulls.param(op, "op");
            Nulls.param(left, "left");
            Nulls.param(right, "right");
        }
        public Binary withPos(Pos pos) {
            return new Binary(pos, op, left, right);
        }
        public Binary withOp(String op) {
            return new Binary(pos, op, left, right);
        }
        public Binary withLeft(Expr left) {
            return new Binary(pos, op, left, right);
        }
        public Binary withRight(Expr right) {
            return new Binary(pos, op, left, right);
        }
    }
    /** `target is Type` or `target !is Type`; type has no arguments. */
    public record Is(Pos pos, Expr target, TypeRef type, boolean negated) implements Expr {
        public Is {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(type, "type");
        }
        public Is withPos(Pos pos) {
            return new Is(pos, target, type, negated);
        }
        public Is withTarget(Expr target) {
            return new Is(pos, target, type, negated);
        }
        public Is withType(TypeRef type) {
            return new Is(pos, target, type, negated);
        }
        public Is withNegated(boolean negated) {
            return new Is(pos, target, type, negated);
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
        public When withPos(Pos pos) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
        public When withBindingName(@Nullable String bindingName) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
        public When withBindingPos(@Nullable Pos bindingPos) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
        public When withSubject(Expr subject) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
        public When withArms(List<Arm> arms) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
        public When withEnd(Pos end) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
    }
    /** A block arm has its statements in body; an expression arm has one expression statement. */
    public record Arm(Pos pos, List<Cond> conditions, List<Stmt> body, boolean block) {
        public Arm {
            Nulls.param(pos, "pos");
            Nulls.elements(conditions, "conditions");
            Nulls.elements(body, "body");
        }
        public Arm withPos(Pos pos) {
            return new Arm(pos, conditions, body, block);
        }
        public Arm withConditions(List<Cond> conditions) {
            return new Arm(pos, conditions, body, block);
        }
        public Arm withBody(List<Stmt> body) {
            return new Arm(pos, conditions, body, block);
        }
        public Arm withBlock(boolean block) {
            return new Arm(pos, conditions, body, block);
        }
    }
    /** `is Type` when type is set, otherwise the constant: a literal, a negative number or a constant's name. */
    public record Cond(Pos pos, @Nullable TypeRef type, @Nullable Literal constant) {
        public Cond {
            Nulls.param(pos, "pos");
        }
        public Cond withPos(Pos pos) {
            return new Cond(pos, type, constant);
        }
        public Cond withType(@Nullable TypeRef type) {
            return new Cond(pos, type, constant);
        }
        public Cond withConstant(@Nullable Literal constant) {
            return new Cond(pos, type, constant);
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
        public Conditional withPos(Pos pos) {
            return new Conditional(pos, condition, then, otherwise);
        }
        public Conditional withCondition(Expr condition) {
            return new Conditional(pos, condition, then, otherwise);
        }
        public Conditional withThen(Expr then) {
            return new Conditional(pos, condition, then, otherwise);
        }
        public Conditional withOtherwise(Expr otherwise) {
            return new Conditional(pos, condition, then, otherwise);
        }
    }
    /** `throw value`, as a statement or as the value of a branch of a `when`. */
    public record Throw(Pos pos, Expr value) implements Expr {
        public Throw {
            Nulls.param(pos, "pos");
            Nulls.param(value, "value");
        }
        public Throw withPos(Pos pos) {
            return new Throw(pos, value);
        }
        public Throw withValue(Expr value) {
            return new Throw(pos, value);
        }
    }
    public record Elvis(Pos pos, Expr left, Expr right) implements Expr {
        public Elvis {
            Nulls.param(pos, "pos");
            Nulls.param(left, "left");
            Nulls.param(right, "right");
        }
        public Elvis withPos(Pos pos) {
            return new Elvis(pos, left, right);
        }
        public Elvis withLeft(Expr left) {
            return new Elvis(pos, left, right);
        }
        public Elvis withRight(Expr right) {
            return new Elvis(pos, left, right);
        }
    }
    public record Paren(Pos pos, Expr inner) implements Expr {
        public Paren {
            Nulls.param(pos, "pos");
            Nulls.param(inner, "inner");
        }
        public Paren withPos(Pos pos) {
            return new Paren(pos, inner);
        }
        public Paren withInner(Expr inner) {
            return new Paren(pos, inner);
        }
    }
    public record Try(Pos pos, Expr inner) implements Expr {
        public Try {
            Nulls.param(pos, "pos");
            Nulls.param(inner, "inner");
        }
        public Try withPos(Pos pos) {
            return new Try(pos, inner);
        }
        public Try withInner(Expr inner) {
            return new Try(pos, inner);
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
        public Attempt withPos(Pos pos) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
        }
        public Attempt withBody(Expr body) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
        }
        public Attempt withErrorName(@Nullable String errorName) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
        }
        public Attempt withErrorNamePos(@Nullable Pos errorNamePos) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
        }
        public Attempt withErrorType(@Nullable TypeRef errorType) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
        }
        public Attempt withHandler(Expr handler) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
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
        public Lambda withPos(Pos pos) {
            return new Lambda(pos, params, arrow, body, end);
        }
        public Lambda withParams(List<Param> params) {
            return new Lambda(pos, params, arrow, body, end);
        }
        public Lambda withArrow(boolean arrow) {
            return new Lambda(pos, params, arrow, body, end);
        }
        public Lambda withBody(List<Stmt> body) {
            return new Lambda(pos, params, arrow, body, end);
        }
        public Lambda withEnd(Pos end) {
            return new Lambda(pos, params, arrow, body, end);
        }
    }
    public record Param(Pos pos, String name, @Nullable TypeRef type, List<Decl.Annotation> annotations) {
        public Param {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(annotations, "annotations");
        }
        public Param withPos(Pos pos) {
            return new Param(pos, name, type, annotations);
        }
        public Param withName(String name) {
            return new Param(pos, name, type, annotations);
        }
        public Param withType(@Nullable TypeRef type) {
            return new Param(pos, name, type, annotations);
        }
        public Param withAnnotations(List<Decl.Annotation> annotations) {
            return new Param(pos, name, type, annotations);
        }
    }
    /** `source |> stage |> stage`. */
    public record Pipe(Pos pos, Expr source, List<Stage> stages) implements Expr {
        public Pipe {
            Nulls.param(pos, "pos");
            Nulls.param(source, "source");
            Nulls.elements(stages, "stages");
        }
        public Pipe withPos(Pos pos) {
            return new Pipe(pos, source, stages);
        }
        public Pipe withSource(Expr source) {
            return new Pipe(pos, source, stages);
        }
        public Pipe withStages(List<Stage> stages) {
            return new Pipe(pos, source, stages);
        }
    }
    /** A pipe stage: a name with optional arguments and an optional trailing lambda. */
    public record Stage(Pos pos, String name, List<Expr> args, @Nullable Lambda lambda) {
        public Stage {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(args, "args");
        }
        public Stage withPos(Pos pos) {
            return new Stage(pos, name, args, lambda);
        }
        public Stage withName(String name) {
            return new Stage(pos, name, args, lambda);
        }
        public Stage withArgs(List<Expr> args) {
            return new Stage(pos, name, args, lambda);
        }
        public Stage withLambda(@Nullable Lambda lambda) {
            return new Stage(pos, name, args, lambda);
        }
    }
}
