package org.axl.compiler.ast;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public sealed interface Decl {
    Pos pos();
    /** Where the declared name is, for errors about the name. */
    Pos namePos();
    String name();
    boolean isPrivate();
    List<Annotation> annotations();
    /** `@Name(args)` before a declaration; the generated Java carries it as it is. */
    public record Annotation(Pos pos, String name, List<AnnotationArg> args) {
        public Annotation {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(args, "args");
        }
    }
    /** `name = value` or a bare value; `elements` holds the values of `{ a, b }`, with no value then. */
    public record AnnotationArg(@Nullable String name, @Nullable Expr value, List<AnnotationArg> elements) {
        public AnnotationArg {
            Nulls.elements(elements, "elements");
        }
    }
    /**
     * Exactly one of exprBody and body is set, except for a method an interface requires, which has neither; returnType is null for void.
     * vararg: the last parameter is `vararg ids: String`, Java's `String... ids`, whose type here is the `List<String>` the body reads.
     */
    public record Function(
            Pos pos,
            Pos namePos,
            boolean isPrivate,
            String name,
            List<Expr.Param> params,
            @Nullable TypeRef returnType,
            @Nullable Expr exprBody,
            Stmt.@Nullable Block body,
            List<Annotation> annotations,
            List<TypeParam> typeParams,
            boolean vararg) implements Decl {
        public Function {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.elements(params, "params");
            Nulls.elements(annotations, "annotations");
            Nulls.elements(typeParams, "typeParams");
        }
    }
    /** `T` or `T : Comparable<T>`: a type the declaration works with, whatever it is. */
    public record TypeParam(Pos pos, String name, @Nullable TypeRef bound) {
        public TypeParam {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
        }
    }
    public record Value(
            Pos pos,
            Pos namePos,
            boolean isPrivate,
            String name,
            @Nullable TypeRef type,
            Expr init,
            List<Annotation> annotations) implements Decl {
        public Value {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.param(init, "init");
            Nulls.elements(annotations, "annotations");
        }
    }
    /**
     * An immutable class: a Java record. supertypes are interfaces of the same file.
     * @param methods The methods of its body, for the interfaces it implements; a data class has no other members.
     */
    public record DataClass(
            Pos pos,
            Pos namePos,
            boolean isPrivate,
            String name,
            List<Expr.Param> fields,
            List<TypeRef> supertypes,
            List<Annotation> annotations,
            List<TypeParam> typeParams,
            List<Function> methods) implements Decl {
        public DataClass {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.elements(fields, "fields");
            Nulls.elements(supertypes, "supertypes");
            Nulls.elements(annotations, "annotations");
            Nulls.elements(typeParams, "typeParams");
            Nulls.elements(methods, "methods");
        }
    }
    /**
     * members are the values it requires, such as `val pos: Pos`.
     * @param methods Signatures without a body, which a class that implements the interface writes, and default methods with one.
     */
    public record Interface(
            Pos pos,
            Pos namePos,
            boolean isPrivate,
            String name,
            boolean isSealed,
            List<Expr.Param> members,
            List<Function> methods,
            List<TypeRef> supertypes,
            List<Annotation> annotations,
            List<TypeParam> typeParams) implements Decl {
        public Interface {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.elements(members, "members");
            Nulls.elements(methods, "methods");
            Nulls.elements(supertypes, "supertypes");
            Nulls.elements(annotations, "annotations");
            Nulls.elements(typeParams, "typeParams");
        }
    }
    /**
     * A class with state and methods. A property without init is a parameter of the constructor; methods
     * are functions that read the properties by name.
     * @param superArgs `: Thread(name)`: the first supertype is a Java class to extend, with these constructor arguments; null when none.
     * @param constructorPos Where `constructor` is written before the parameters, as in `class Parser private constructor(...)`; null when not.
     * @param privateConstructor `class Parser private constructor(...)`: the constructor the parameters make is private.
     * @param constructorAnnotations `class Builder @Deprecated constructor()`: the annotations of the constructor the parameters make.
     */
    public record ClassDecl(
            Pos pos,
            Pos namePos,
            boolean isPrivate,
            String name,
            List<Property> parameters,
            List<Property> properties,
            List<Function> methods,
            List<TypeRef> supertypes,
            List<Annotation> annotations,
            List<TypeParam> typeParams,
            @Nullable List<Expr> superArgs,
            List<Constructor> constructors,
            @Nullable Pos constructorPos,
            boolean privateConstructor,
            List<Annotation> constructorAnnotations) implements Decl {
        public ClassDecl {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.elements(parameters, "parameters");
            Nulls.elements(properties, "properties");
            Nulls.elements(methods, "methods");
            Nulls.elements(supertypes, "supertypes");
            Nulls.elements(annotations, "annotations");
            Nulls.elements(typeParams, "typeParams");
            if (superArgs != null) {
                Nulls.elements(superArgs, "superArgs");
            }
            Nulls.elements(constructors, "constructors");
            Nulls.elements(constructorAnnotations, "constructorAnnotations");
        }
    }
    /**
     * `constructor(opt: String?) = this(opt, null)` in a class: another Java constructor, which passes its arguments to
     * the class's parameters. namePos is where `constructor` is, thisPos where the call of `this` is; vararg as for a function.
     */
    public record Constructor(
            Pos pos,
            Pos namePos,
            boolean isPrivate,
            List<Expr.Param> params,
            List<Expr> args,
            Pos thisPos,
            List<Annotation> annotations,
            boolean vararg) {
        public Constructor {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.elements(params, "params");
            Nulls.elements(args, "args");
            Nulls.param(thisPos, "thisPos");
            Nulls.elements(annotations, "annotations");
        }
    }
    /**
     * An enumeration of constants, with fields each constant gives and methods all of them share.
     * @param fields `enum Planet(val mass: Double)`: the fields every constant gives a value for.
     * @param arguments The arguments of each constant, in the order of the constants: `EARTH(5.97e24)`.
     * @param supertypes The interfaces after the colon.
     * @param methods The methods after the constants, which read the fields by name as a data class's do.
     * @param constantPositions Where each constant starts, in the order of the constants.
     */
    public record EnumDecl(
            Pos pos,
            Pos namePos,
            boolean isPrivate,
            String name,
            List<String> constants,
            List<Annotation> annotations,
            List<Expr.Param> fields,
            List<List<Expr>> arguments,
            List<TypeRef> supertypes,
            List<Function> methods,
            List<Pos> constantPositions) implements Decl {
        public EnumDecl {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.elements(constants, "constants");
            Nulls.elements(annotations, "annotations");
            Nulls.elements(fields, "fields");
            Nulls.elements(arguments, "arguments");
            Nulls.elements(supertypes, "supertypes");
            Nulls.elements(methods, "methods");
            Nulls.elements(constantPositions, "constantPositions");
        }
    }
    /** isLate: `late var spec: CommandSpec`, which has no value until a framework sets it, and no init. */
    public record Property(
            Pos pos,
            Pos namePos,
            boolean isPrivate,
            String name,
            @Nullable TypeRef type,
            @Nullable Expr init,
            boolean mutable,
            List<Annotation> annotations,
            boolean isLate) {
        public Property {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.elements(annotations, "annotations");
        }
    }
    /** Whether a function takes that many arguments: as many as its parameters, or with a `vararg` any number for the last. */
    public static boolean takes(Function f, int arity) {
        Nulls.param(f, "f");
        return f.params().size() == arity || (f.vararg() && arity >= f.params().size() - 1);
    }
    /** The type of the values a `vararg` parameter takes: `String` of the `List<String>` it is in the body. */
    public static TypeRef elementType(Expr.Param vararg) {
        Nulls.param(vararg, "vararg");
        return java.util.Objects.requireNonNull(vararg.type()).args().getFirst();
    }
}
