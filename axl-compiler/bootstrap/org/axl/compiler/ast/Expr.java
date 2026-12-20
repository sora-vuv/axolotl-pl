package org.axl.compiler.ast;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.math.BigInteger;
import java.util.List;

@NullMarked public sealed interface Expr {
    Pos pos();
    public record Literal(Pos pos, String text) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Literal {
            Nulls.param(pos, "pos");
            Nulls.param(text, "text");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Literal withPos(Pos pos) {
            return new Literal(pos, text);
        }
        /**
         * Returns a copy with {@code text} set to the given value.
         *
         * @param text the new value
         * @return the copy
         */
        public Literal withText(String text) {
            return new Literal(pos, text);
        }
    }
    public record Name(Pos pos, String name) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Name {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Name withPos(Pos pos) {
            return new Name(pos, name);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Name withName(String name) {
            return new Name(pos, name);
        }
    }
    /** `target.name` or `target?.name`. */
    public record Member(Pos pos, Expr target, String name, boolean safe) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Member {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Member withPos(Pos pos) {
            return new Member(pos, target, name, safe);
        }
        /**
         * Returns a copy with {@code target} set to the given value.
         *
         * @param target the new value
         * @return the copy
         */
        public Member withTarget(Expr target) {
            return new Member(pos, target, name, safe);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Member withName(String name) {
            return new Member(pos, target, name, safe);
        }
        /**
         * Returns a copy with {@code safe} set to the given value.
         *
         * @param safe the new value
         * @return the copy
         */
        public Member withSafe(boolean safe) {
            return new Member(pos, target, name, safe);
        }
    }
    /** `String.class`: the Class object of a type named by `target`, a name or a dotted path. */
    public record ClassLiteral(Pos pos, Expr target) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public ClassLiteral {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public ClassLiteral withPos(Pos pos) {
            return new ClassLiteral(pos, target);
        }
        /**
         * Returns a copy with {@code target} set to the given value.
         *
         * @param target the new value
         * @return the copy
         */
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
    /** The signed value of an integer literal, also with a sign or in parentheses, or null for any other expression. */
    public static @Nullable BigInteger integerValue(Expr e) {
        Nulls.param(e, "e");
        return signedInteger(e, false);
    }
    private static @Nullable BigInteger signedInteger(Expr e, boolean negative) {
        if (e instanceof Paren e$1) {
            return signedInteger(e$1.inner(), negative);
        }
        if (e instanceof Unary e$2 && (e$2.op().equals("-") || e$2.op().equals("+"))) {
            return signedInteger(e$2.operand(), (e$2.op().equals("-") ? !negative : negative));
        }
        if (!(e instanceof Literal e$3)) {
            return null;
        }
        final var text = e$3.text().replace("_", "").replaceFirst("[lL]$", "");
        final var value = (text.matches("0[xX][0-9a-fA-F]+") ? new BigInteger(text.substring(2), 16) :
                (text.matches("[0-9]+") ? new BigInteger(text) : null));
        if (value == null) {
            return null;
        }
        final var signed = (negative ? value.negate() : value);
        final var wide = e$3.text().endsWith("L") || e$3.text().endsWith("l");
        return BigInteger.valueOf((wide ? signed.longValue() : signed.intValue()));
    }
    /**
     * `name(args)` when target is null, otherwise `target.name(args)` or `target?.name(args)`. spread: the last argument is
     * `*xs`, whose elements are the values of a `vararg` parameter. labels: for each argument, the `name =` before it, or null.
     * typeArgs: the written method arguments of a qualified call, empty when Java infers them.
     */
    public record Call(
            Pos pos,
            @Nullable Expr target,
            String name,
            List<Expr> args,
            boolean safe,
            boolean spread,
            List<@Nullable Label> labels,
            List<TypeRef> typeArgs) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Call {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(args, "args");
            Nulls.param(labels, "labels");
            Nulls.elements(typeArgs, "typeArgs");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Call withPos(Pos pos) {
            return new Call(pos, target, name, args, safe, spread, labels, typeArgs);
        }
        /**
         * Returns a copy with {@code target} set to the given value.
         *
         * @param target the new value
         * @return the copy
         */
        public Call withTarget(@Nullable Expr target) {
            return new Call(pos, target, name, args, safe, spread, labels, typeArgs);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Call withName(String name) {
            return new Call(pos, target, name, args, safe, spread, labels, typeArgs);
        }
        /**
         * Returns a copy with {@code args} set to the given value.
         *
         * @param args the new value
         * @return the copy
         */
        public Call withArgs(List<Expr> args) {
            return new Call(pos, target, name, args, safe, spread, labels, typeArgs);
        }
        /**
         * Returns a copy with {@code safe} set to the given value.
         *
         * @param safe the new value
         * @return the copy
         */
        public Call withSafe(boolean safe) {
            return new Call(pos, target, name, args, safe, spread, labels, typeArgs);
        }
        /**
         * Returns a copy with {@code spread} set to the given value.
         *
         * @param spread the new value
         * @return the copy
         */
        public Call withSpread(boolean spread) {
            return new Call(pos, target, name, args, safe, spread, labels, typeArgs);
        }
        /**
         * Returns a copy with {@code labels} set to the given value.
         *
         * @param labels the new value
         * @return the copy
         */
        public Call withLabels(List<@Nullable Label> labels) {
            return new Call(pos, target, name, args, safe, spread, labels, typeArgs);
        }
        /**
         * Returns a copy with {@code typeArgs} set to the given value.
         *
         * @param typeArgs the new value
         * @return the copy
         */
        public Call withTypeArgs(List<TypeRef> typeArgs) {
            return new Call(pos, target, name, args, safe, spread, labels, typeArgs);
        }
    }
    /** `customer =` before an argument: the name of the parameter its value goes to, which the checker compares. */
    public record Label(Pos pos, String name) {
        /** Creates the record, checking the values of its fields. */
        public Label {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Label withPos(Pos pos) {
            return new Label(pos, name);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Label withName(String name) {
            return new Label(pos, name);
        }
    }
    /**
     * {@code Name<T>(args)} or {@code Name<>(args)}. anonymous: {@code TypeReference<List<Book>>() {}}, an anonymous subclass without members,
     * which keeps its type arguments at run time for Jackson's {@code TypeReference} and Spring's {@code ParameterizedTypeReference}.
     */
    public record GenericNew(
            Pos pos,
            String type,
            List<TypeRef> typeArgs,
            List<Expr> args,
            boolean anonymous,
            List<@Nullable Label> labels) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public GenericNew {
            Nulls.param(pos, "pos");
            Nulls.param(type, "type");
            Nulls.elements(typeArgs, "typeArgs");
            Nulls.elements(args, "args");
            Nulls.param(labels, "labels");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public GenericNew withPos(Pos pos) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
        /**
         * Returns a copy with {@code type} set to the given value.
         *
         * @param type the new value
         * @return the copy
         */
        public GenericNew withType(String type) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
        /**
         * Returns a copy with {@code typeArgs} set to the given value.
         *
         * @param typeArgs the new value
         * @return the copy
         */
        public GenericNew withTypeArgs(List<TypeRef> typeArgs) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
        /**
         * Returns a copy with {@code args} set to the given value.
         *
         * @param args the new value
         * @return the copy
         */
        public GenericNew withArgs(List<Expr> args) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
        /**
         * Returns a copy with {@code anonymous} set to the given value.
         *
         * @param anonymous the new value
         * @return the copy
         */
        public GenericNew withAnonymous(boolean anonymous) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
        /**
         * Returns a copy with {@code labels} set to the given value.
         *
         * @param labels the new value
         * @return the copy
         */
        public GenericNew withLabels(List<@Nullable Label> labels) {
            return new GenericNew(pos, type, typeArgs, args, anonymous, labels);
        }
    }
    public record MethodRef(Pos pos, Expr target, String name) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public MethodRef {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public MethodRef withPos(Pos pos) {
            return new MethodRef(pos, target, name);
        }
        /**
         * Returns a copy with {@code target} set to the given value.
         *
         * @param target the new value
         * @return the copy
         */
        public MethodRef withTarget(Expr target) {
            return new MethodRef(pos, target, name);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public MethodRef withName(String name) {
            return new MethodRef(pos, target, name);
        }
    }
    /** `target!!`: fails with NullPointerException when the value is null. */
    public record NotNull(Pos pos, Expr target) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public NotNull {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public NotNull withPos(Pos pos) {
            return new NotNull(pos, target);
        }
        /**
         * Returns a copy with {@code target} set to the given value.
         *
         * @param target the new value
         * @return the copy
         */
        public NotNull withTarget(Expr target) {
            return new NotNull(pos, target);
        }
    }
    public record Unary(Pos pos, String op, Expr operand) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Unary {
            Nulls.param(pos, "pos");
            Nulls.param(op, "op");
            Nulls.param(operand, "operand");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Unary withPos(Pos pos) {
            return new Unary(pos, op, operand);
        }
        /**
         * Returns a copy with {@code op} set to the given value.
         *
         * @param op the new value
         * @return the copy
         */
        public Unary withOp(String op) {
            return new Unary(pos, op, operand);
        }
        /**
         * Returns a copy with {@code operand} set to the given value.
         *
         * @param operand the new value
         * @return the copy
         */
        public Unary withOperand(Expr operand) {
            return new Unary(pos, op, operand);
        }
    }
    public record Binary(Pos pos, String op, Expr left, Expr right) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Binary {
            Nulls.param(pos, "pos");
            Nulls.param(op, "op");
            Nulls.param(left, "left");
            Nulls.param(right, "right");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Binary withPos(Pos pos) {
            return new Binary(pos, op, left, right);
        }
        /**
         * Returns a copy with {@code op} set to the given value.
         *
         * @param op the new value
         * @return the copy
         */
        public Binary withOp(String op) {
            return new Binary(pos, op, left, right);
        }
        /**
         * Returns a copy with {@code left} set to the given value.
         *
         * @param left the new value
         * @return the copy
         */
        public Binary withLeft(Expr left) {
            return new Binary(pos, op, left, right);
        }
        /**
         * Returns a copy with {@code right} set to the given value.
         *
         * @param right the new value
         * @return the copy
         */
        public Binary withRight(Expr right) {
            return new Binary(pos, op, left, right);
        }
    }
    /** `target is Type` or `target !is Type`; type has no arguments. */
    public record Is(Pos pos, Expr target, TypeRef type, boolean negated) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Is {
            Nulls.param(pos, "pos");
            Nulls.param(target, "target");
            Nulls.param(type, "type");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Is withPos(Pos pos) {
            return new Is(pos, target, type, negated);
        }
        /**
         * Returns a copy with {@code target} set to the given value.
         *
         * @param target the new value
         * @return the copy
         */
        public Is withTarget(Expr target) {
            return new Is(pos, target, type, negated);
        }
        /**
         * Returns a copy with {@code type} set to the given value.
         *
         * @param type the new value
         * @return the copy
         */
        public Is withType(TypeRef type) {
            return new Is(pos, target, type, negated);
        }
        /**
         * Returns a copy with {@code negated} set to the given value.
         *
         * @param negated the new value
         * @return the copy
         */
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
        /** Creates the record, checking the values of its fields. */
        public When {
            Nulls.param(pos, "pos");
            Nulls.param(subject, "subject");
            Nulls.elements(arms, "arms");
            Nulls.param(end, "end");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public When withPos(Pos pos) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
        /**
         * Returns a copy with {@code bindingName} set to the given value.
         *
         * @param bindingName the new value
         * @return the copy
         */
        public When withBindingName(@Nullable String bindingName) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
        /**
         * Returns a copy with {@code bindingPos} set to the given value.
         *
         * @param bindingPos the new value
         * @return the copy
         */
        public When withBindingPos(@Nullable Pos bindingPos) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
        /**
         * Returns a copy with {@code subject} set to the given value.
         *
         * @param subject the new value
         * @return the copy
         */
        public When withSubject(Expr subject) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
        /**
         * Returns a copy with {@code arms} set to the given value.
         *
         * @param arms the new value
         * @return the copy
         */
        public When withArms(List<Arm> arms) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
        /**
         * Returns a copy with {@code end} set to the given value.
         *
         * @param end the new value
         * @return the copy
         */
        public When withEnd(Pos end) {
            return new When(pos, bindingName, bindingPos, subject, arms, end);
        }
    }
    /** A block arm has its statements in body; an expression arm has one expression statement. */
    public record Arm(Pos pos, List<Cond> conditions, List<Stmt> body, boolean block) {
        /** Creates the record, checking the values of its fields. */
        public Arm {
            Nulls.param(pos, "pos");
            Nulls.elements(conditions, "conditions");
            Nulls.elements(body, "body");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Arm withPos(Pos pos) {
            return new Arm(pos, conditions, body, block);
        }
        /**
         * Returns a copy with {@code conditions} set to the given value.
         *
         * @param conditions the new value
         * @return the copy
         */
        public Arm withConditions(List<Cond> conditions) {
            return new Arm(pos, conditions, body, block);
        }
        /**
         * Returns a copy with {@code body} set to the given value.
         *
         * @param body the new value
         * @return the copy
         */
        public Arm withBody(List<Stmt> body) {
            return new Arm(pos, conditions, body, block);
        }
        /**
         * Returns a copy with {@code block} set to the given value.
         *
         * @param block the new value
         * @return the copy
         */
        public Arm withBlock(boolean block) {
            return new Arm(pos, conditions, body, block);
        }
    }
    /** `is Type` when type is set, otherwise the constant: a literal, a negative number or a constant's name. */
    public record Cond(Pos pos, @Nullable TypeRef type, @Nullable Literal constant) {
        /** Creates the record, checking the values of its fields. */
        public Cond {
            Nulls.param(pos, "pos");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Cond withPos(Pos pos) {
            return new Cond(pos, type, constant);
        }
        /**
         * Returns a copy with {@code type} set to the given value.
         *
         * @param type the new value
         * @return the copy
         */
        public Cond withType(@Nullable TypeRef type) {
            return new Cond(pos, type, constant);
        }
        /**
         * Returns a copy with {@code constant} set to the given value.
         *
         * @param constant the new value
         * @return the copy
         */
        public Cond withConstant(@Nullable Literal constant) {
            return new Cond(pos, type, constant);
        }
    }
    /** `if (condition) then else otherwise` giving a value. */
    public record Conditional(Pos pos, Expr condition, Expr then, Expr otherwise) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Conditional {
            Nulls.param(pos, "pos");
            Nulls.param(condition, "condition");
            Nulls.param(then, "then");
            Nulls.param(otherwise, "otherwise");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Conditional withPos(Pos pos) {
            return new Conditional(pos, condition, then, otherwise);
        }
        /**
         * Returns a copy with {@code condition} set to the given value.
         *
         * @param condition the new value
         * @return the copy
         */
        public Conditional withCondition(Expr condition) {
            return new Conditional(pos, condition, then, otherwise);
        }
        /**
         * Returns a copy with {@code then} set to the given value.
         *
         * @param then the new value
         * @return the copy
         */
        public Conditional withThen(Expr then) {
            return new Conditional(pos, condition, then, otherwise);
        }
        /**
         * Returns a copy with {@code otherwise} set to the given value.
         *
         * @param otherwise the new value
         * @return the copy
         */
        public Conditional withOtherwise(Expr otherwise) {
            return new Conditional(pos, condition, then, otherwise);
        }
    }
    /** `throw value`, as a statement or as the value of a branch of a `when`. */
    public record Throw(Pos pos, Expr value) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Throw {
            Nulls.param(pos, "pos");
            Nulls.param(value, "value");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Throw withPos(Pos pos) {
            return new Throw(pos, value);
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Throw withValue(Expr value) {
            return new Throw(pos, value);
        }
    }
    public record Elvis(Pos pos, Expr left, Expr right) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Elvis {
            Nulls.param(pos, "pos");
            Nulls.param(left, "left");
            Nulls.param(right, "right");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Elvis withPos(Pos pos) {
            return new Elvis(pos, left, right);
        }
        /**
         * Returns a copy with {@code left} set to the given value.
         *
         * @param left the new value
         * @return the copy
         */
        public Elvis withLeft(Expr left) {
            return new Elvis(pos, left, right);
        }
        /**
         * Returns a copy with {@code right} set to the given value.
         *
         * @param right the new value
         * @return the copy
         */
        public Elvis withRight(Expr right) {
            return new Elvis(pos, left, right);
        }
    }
    public record Paren(Pos pos, Expr inner) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Paren {
            Nulls.param(pos, "pos");
            Nulls.param(inner, "inner");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Paren withPos(Pos pos) {
            return new Paren(pos, inner);
        }
        /**
         * Returns a copy with {@code inner} set to the given value.
         *
         * @param inner the new value
         * @return the copy
         */
        public Paren withInner(Expr inner) {
            return new Paren(pos, inner);
        }
    }
    public record Try(Pos pos, Expr inner) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Try {
            Nulls.param(pos, "pos");
            Nulls.param(inner, "inner");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Try withPos(Pos pos) {
            return new Try(pos, inner);
        }
        /**
         * Returns a copy with {@code inner} set to the given value.
         *
         * @param inner the new value
         * @return the copy
         */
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
        /** Creates the record, checking the values of its fields. */
        public Attempt {
            Nulls.param(pos, "pos");
            Nulls.param(body, "body");
            Nulls.param(handler, "handler");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Attempt withPos(Pos pos) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
        }
        /**
         * Returns a copy with {@code body} set to the given value.
         *
         * @param body the new value
         * @return the copy
         */
        public Attempt withBody(Expr body) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
        }
        /**
         * Returns a copy with {@code errorName} set to the given value.
         *
         * @param errorName the new value
         * @return the copy
         */
        public Attempt withErrorName(@Nullable String errorName) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
        }
        /**
         * Returns a copy with {@code errorNamePos} set to the given value.
         *
         * @param errorNamePos the new value
         * @return the copy
         */
        public Attempt withErrorNamePos(@Nullable Pos errorNamePos) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
        }
        /**
         * Returns a copy with {@code errorType} set to the given value.
         *
         * @param errorType the new value
         * @return the copy
         */
        public Attempt withErrorType(@Nullable TypeRef errorType) {
            return new Attempt(pos, body, errorName, errorNamePos, errorType, handler);
        }
        /**
         * Returns a copy with {@code handler} set to the given value.
         *
         * @param handler the new value
         * @return the copy
         */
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
        /** Creates the record, checking the values of its fields. */
        public Lambda {
            Nulls.param(pos, "pos");
            Nulls.elements(params, "params");
            Nulls.elements(body, "body");
            Nulls.param(end, "end");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Lambda withPos(Pos pos) {
            return new Lambda(pos, params, arrow, body, end);
        }
        /**
         * Returns a copy with {@code params} set to the given value.
         *
         * @param params the new value
         * @return the copy
         */
        public Lambda withParams(List<Param> params) {
            return new Lambda(pos, params, arrow, body, end);
        }
        /**
         * Returns a copy with {@code arrow} set to the given value.
         *
         * @param arrow the new value
         * @return the copy
         */
        public Lambda withArrow(boolean arrow) {
            return new Lambda(pos, params, arrow, body, end);
        }
        /**
         * Returns a copy with {@code body} set to the given value.
         *
         * @param body the new value
         * @return the copy
         */
        public Lambda withBody(List<Stmt> body) {
            return new Lambda(pos, params, arrow, body, end);
        }
        /**
         * Returns a copy with {@code end} set to the given value.
         *
         * @param end the new value
         * @return the copy
         */
        public Lambda withEnd(Pos end) {
            return new Lambda(pos, params, arrow, body, end);
        }
    }
    public record Param(Pos pos, String name, @Nullable TypeRef type, List<Decl.Annotation> annotations) {
        /** Creates the record, checking the values of its fields. */
        public Param {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(annotations, "annotations");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Param withPos(Pos pos) {
            return new Param(pos, name, type, annotations);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Param withName(String name) {
            return new Param(pos, name, type, annotations);
        }
        /**
         * Returns a copy with {@code type} set to the given value.
         *
         * @param type the new value
         * @return the copy
         */
        public Param withType(@Nullable TypeRef type) {
            return new Param(pos, name, type, annotations);
        }
        /**
         * Returns a copy with {@code annotations} set to the given value.
         *
         * @param annotations the new value
         * @return the copy
         */
        public Param withAnnotations(List<Decl.Annotation> annotations) {
            return new Param(pos, name, type, annotations);
        }
    }
    /** `source |> stage |> stage`. */
    public record Pipe(Pos pos, Expr source, List<Stage> stages) implements Expr {
        /** Creates the record, checking the values of its fields. */
        public Pipe {
            Nulls.param(pos, "pos");
            Nulls.param(source, "source");
            Nulls.elements(stages, "stages");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Pipe withPos(Pos pos) {
            return new Pipe(pos, source, stages);
        }
        /**
         * Returns a copy with {@code source} set to the given value.
         *
         * @param source the new value
         * @return the copy
         */
        public Pipe withSource(Expr source) {
            return new Pipe(pos, source, stages);
        }
        /**
         * Returns a copy with {@code stages} set to the given value.
         *
         * @param stages the new value
         * @return the copy
         */
        public Pipe withStages(List<Stage> stages) {
            return new Pipe(pos, source, stages);
        }
    }
    /** A pipe stage: a name with optional arguments and an optional trailing lambda. */
    public record Stage(Pos pos, String name, List<Expr> args, @Nullable Lambda lambda) {
        /** Creates the record, checking the values of its fields. */
        public Stage {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(args, "args");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Stage withPos(Pos pos) {
            return new Stage(pos, name, args, lambda);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Stage withName(String name) {
            return new Stage(pos, name, args, lambda);
        }
        /**
         * Returns a copy with {@code args} set to the given value.
         *
         * @param args the new value
         * @return the copy
         */
        public Stage withArgs(List<Expr> args) {
            return new Stage(pos, name, args, lambda);
        }
        /**
         * Returns a copy with {@code lambda} set to the given value.
         *
         * @param lambda the new value
         * @return the copy
         */
        public Stage withLambda(@Nullable Lambda lambda) {
            return new Stage(pos, name, args, lambda);
        }
    }
}
