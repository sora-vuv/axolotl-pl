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
        /** Creates the record, checking the values of its fields. */
        public Annotation {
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
        public Annotation withPos(Pos pos) {
            return new Annotation(pos, name, args);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Annotation withName(String name) {
            return new Annotation(pos, name, args);
        }
        /**
         * Returns a copy with {@code args} set to the given value.
         *
         * @param args the new value
         * @return the copy
         */
        public Annotation withArgs(List<AnnotationArg> args) {
            return new Annotation(pos, name, args);
        }
    }
    /** `name = value` or a bare value; `elements` holds the values of `{ a, b }`, with no value then. */
    public record AnnotationArg(@Nullable String name, @Nullable Expr value, List<AnnotationArg> elements) {
        /** Creates the record, checking the values of its fields. */
        public AnnotationArg {
            Nulls.elements(elements, "elements");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public AnnotationArg withName(@Nullable String name) {
            return new AnnotationArg(name, value, elements);
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public AnnotationArg withValue(@Nullable Expr value) {
            return new AnnotationArg(name, value, elements);
        }
        /**
         * Returns a copy with {@code elements} set to the given value.
         *
         * @param elements the new value
         * @return the copy
         */
        public AnnotationArg withElements(List<AnnotationArg> elements) {
            return new AnnotationArg(name, value, elements);
        }
    }
    /**
     * Exactly one of exprBody and body is set, except for a method an interface requires, which has neither; returnType is null for void.
     * vararg: the last parameter is {@code vararg ids: String}, Java's {@code String... ids}, whose type here is the {@code List<String>} the body reads.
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
        /** Creates the record, checking the values of its fields. */
        public Function {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.elements(params, "params");
            Nulls.elements(annotations, "annotations");
            Nulls.elements(typeParams, "typeParams");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Function withPos(Pos pos) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public Function withNamePos(Pos namePos) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
        /**
         * Returns a copy with {@code isPrivate} set to the given value.
         *
         * @param isPrivate the new value
         * @return the copy
         */
        public Function withIsPrivate(boolean isPrivate) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Function withName(String name) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
        /**
         * Returns a copy with {@code params} set to the given value.
         *
         * @param params the new value
         * @return the copy
         */
        public Function withParams(List<Expr.Param> params) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
        /**
         * Returns a copy with {@code returnType} set to the given value.
         *
         * @param returnType the new value
         * @return the copy
         */
        public Function withReturnType(@Nullable TypeRef returnType) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
        /**
         * Returns a copy with {@code exprBody} set to the given value.
         *
         * @param exprBody the new value
         * @return the copy
         */
        public Function withExprBody(@Nullable Expr exprBody) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
        /**
         * Returns a copy with {@code body} set to the given value.
         *
         * @param body the new value
         * @return the copy
         */
        public Function withBody(Stmt.@Nullable Block body) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
        /**
         * Returns a copy with {@code annotations} set to the given value.
         *
         * @param annotations the new value
         * @return the copy
         */
        public Function withAnnotations(List<Annotation> annotations) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
        /**
         * Returns a copy with {@code typeParams} set to the given value.
         *
         * @param typeParams the new value
         * @return the copy
         */
        public Function withTypeParams(List<TypeParam> typeParams) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
        /**
         * Returns a copy with {@code vararg} set to the given value.
         *
         * @param vararg the new value
         * @return the copy
         */
        public Function withVararg(boolean vararg) {
            return new Function(pos, namePos, isPrivate, name, params, returnType, exprBody, body, annotations, typeParams, vararg);
        }
    }
    /** {@code T} or {@code T : Comparable<T>}: a type the declaration works with, whatever it is. */
    public record TypeParam(Pos pos, String name, @Nullable TypeRef bound) {
        /** Creates the record, checking the values of its fields. */
        public TypeParam {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public TypeParam withPos(Pos pos) {
            return new TypeParam(pos, name, bound);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public TypeParam withName(String name) {
            return new TypeParam(pos, name, bound);
        }
        /**
         * Returns a copy with {@code bound} set to the given value.
         *
         * @param bound the new value
         * @return the copy
         */
        public TypeParam withBound(@Nullable TypeRef bound) {
            return new TypeParam(pos, name, bound);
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
        /** Creates the record, checking the values of its fields. */
        public Value {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.param(init, "init");
            Nulls.elements(annotations, "annotations");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Value withPos(Pos pos) {
            return new Value(pos, namePos, isPrivate, name, type, init, annotations);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public Value withNamePos(Pos namePos) {
            return new Value(pos, namePos, isPrivate, name, type, init, annotations);
        }
        /**
         * Returns a copy with {@code isPrivate} set to the given value.
         *
         * @param isPrivate the new value
         * @return the copy
         */
        public Value withIsPrivate(boolean isPrivate) {
            return new Value(pos, namePos, isPrivate, name, type, init, annotations);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Value withName(String name) {
            return new Value(pos, namePos, isPrivate, name, type, init, annotations);
        }
        /**
         * Returns a copy with {@code type} set to the given value.
         *
         * @param type the new value
         * @return the copy
         */
        public Value withType(@Nullable TypeRef type) {
            return new Value(pos, namePos, isPrivate, name, type, init, annotations);
        }
        /**
         * Returns a copy with {@code init} set to the given value.
         *
         * @param init the new value
         * @return the copy
         */
        public Value withInit(Expr init) {
            return new Value(pos, namePos, isPrivate, name, type, init, annotations);
        }
        /**
         * Returns a copy with {@code annotations} set to the given value.
         *
         * @param annotations the new value
         * @return the copy
         */
        public Value withAnnotations(List<Annotation> annotations) {
            return new Value(pos, namePos, isPrivate, name, type, init, annotations);
        }
    }
    /**
     * An immutable class: a Java record. supertypes are interfaces of the same file.
     * @param methods The methods of its body, for the interfaces it implements.
     * @param init `init { ... }`: Java's compact canonical constructor, which checks the fields' values before they are set; null without one.
     * @param constructors `constructor(a: Int) = this(a, 0)`: the record constructors that pass their values to the canonical one.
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
            List<Function> methods,
            Stmt.@Nullable Block init,
            List<Constructor> constructors) implements Decl {
        /** Creates the record, checking the values of its fields. */
        public DataClass {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.elements(fields, "fields");
            Nulls.elements(supertypes, "supertypes");
            Nulls.elements(annotations, "annotations");
            Nulls.elements(typeParams, "typeParams");
            Nulls.elements(methods, "methods");
            Nulls.elements(constructors, "constructors");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public DataClass withPos(Pos pos) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public DataClass withNamePos(Pos namePos) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
        }
        /**
         * Returns a copy with {@code isPrivate} set to the given value.
         *
         * @param isPrivate the new value
         * @return the copy
         */
        public DataClass withIsPrivate(boolean isPrivate) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public DataClass withName(String name) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
        }
        /**
         * Returns a copy with {@code fields} set to the given value.
         *
         * @param fields the new value
         * @return the copy
         */
        public DataClass withFields(List<Expr.Param> fields) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
        }
        /**
         * Returns a copy with {@code supertypes} set to the given value.
         *
         * @param supertypes the new value
         * @return the copy
         */
        public DataClass withSupertypes(List<TypeRef> supertypes) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
        }
        /**
         * Returns a copy with {@code annotations} set to the given value.
         *
         * @param annotations the new value
         * @return the copy
         */
        public DataClass withAnnotations(List<Annotation> annotations) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
        }
        /**
         * Returns a copy with {@code typeParams} set to the given value.
         *
         * @param typeParams the new value
         * @return the copy
         */
        public DataClass withTypeParams(List<TypeParam> typeParams) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
        }
        /**
         * Returns a copy with {@code methods} set to the given value.
         *
         * @param methods the new value
         * @return the copy
         */
        public DataClass withMethods(List<Function> methods) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
        }
        /**
         * Returns a copy with {@code init} set to the given value.
         *
         * @param init the new value
         * @return the copy
         */
        public DataClass withInit(Stmt.@Nullable Block init) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
        }
        /**
         * Returns a copy with {@code constructors} set to the given value.
         *
         * @param constructors the new value
         * @return the copy
         */
        public DataClass withConstructors(List<Constructor> constructors) {
            return new DataClass(pos, namePos, isPrivate, name, fields, supertypes, annotations, typeParams, methods, init, constructors);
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
        /** Creates the record, checking the values of its fields. */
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
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Interface withPos(Pos pos) {
            return new Interface(pos, namePos, isPrivate, name, isSealed, members, methods, supertypes, annotations, typeParams);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public Interface withNamePos(Pos namePos) {
            return new Interface(pos, namePos, isPrivate, name, isSealed, members, methods, supertypes, annotations, typeParams);
        }
        /**
         * Returns a copy with {@code isPrivate} set to the given value.
         *
         * @param isPrivate the new value
         * @return the copy
         */
        public Interface withIsPrivate(boolean isPrivate) {
            return new Interface(pos, namePos, isPrivate, name, isSealed, members, methods, supertypes, annotations, typeParams);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Interface withName(String name) {
            return new Interface(pos, namePos, isPrivate, name, isSealed, members, methods, supertypes, annotations, typeParams);
        }
        /**
         * Returns a copy with {@code isSealed} set to the given value.
         *
         * @param isSealed the new value
         * @return the copy
         */
        public Interface withIsSealed(boolean isSealed) {
            return new Interface(pos, namePos, isPrivate, name, isSealed, members, methods, supertypes, annotations, typeParams);
        }
        /**
         * Returns a copy with {@code members} set to the given value.
         *
         * @param members the new value
         * @return the copy
         */
        public Interface withMembers(List<Expr.Param> members) {
            return new Interface(pos, namePos, isPrivate, name, isSealed, members, methods, supertypes, annotations, typeParams);
        }
        /**
         * Returns a copy with {@code methods} set to the given value.
         *
         * @param methods the new value
         * @return the copy
         */
        public Interface withMethods(List<Function> methods) {
            return new Interface(pos, namePos, isPrivate, name, isSealed, members, methods, supertypes, annotations, typeParams);
        }
        /**
         * Returns a copy with {@code supertypes} set to the given value.
         *
         * @param supertypes the new value
         * @return the copy
         */
        public Interface withSupertypes(List<TypeRef> supertypes) {
            return new Interface(pos, namePos, isPrivate, name, isSealed, members, methods, supertypes, annotations, typeParams);
        }
        /**
         * Returns a copy with {@code annotations} set to the given value.
         *
         * @param annotations the new value
         * @return the copy
         */
        public Interface withAnnotations(List<Annotation> annotations) {
            return new Interface(pos, namePos, isPrivate, name, isSealed, members, methods, supertypes, annotations, typeParams);
        }
        /**
         * Returns a copy with {@code typeParams} set to the given value.
         *
         * @param typeParams the new value
         * @return the copy
         */
        public Interface withTypeParams(List<TypeParam> typeParams) {
            return new Interface(pos, namePos, isPrivate, name, isSealed, members, methods, supertypes, annotations, typeParams);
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
        /** Creates the record, checking the values of its fields. */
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
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public ClassDecl withPos(Pos pos) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public ClassDecl withNamePos(Pos namePos) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code isPrivate} set to the given value.
         *
         * @param isPrivate the new value
         * @return the copy
         */
        public ClassDecl withIsPrivate(boolean isPrivate) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public ClassDecl withName(String name) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code parameters} set to the given value.
         *
         * @param parameters the new value
         * @return the copy
         */
        public ClassDecl withParameters(List<Property> parameters) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code properties} set to the given value.
         *
         * @param properties the new value
         * @return the copy
         */
        public ClassDecl withProperties(List<Property> properties) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code methods} set to the given value.
         *
         * @param methods the new value
         * @return the copy
         */
        public ClassDecl withMethods(List<Function> methods) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code supertypes} set to the given value.
         *
         * @param supertypes the new value
         * @return the copy
         */
        public ClassDecl withSupertypes(List<TypeRef> supertypes) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code annotations} set to the given value.
         *
         * @param annotations the new value
         * @return the copy
         */
        public ClassDecl withAnnotations(List<Annotation> annotations) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code typeParams} set to the given value.
         *
         * @param typeParams the new value
         * @return the copy
         */
        public ClassDecl withTypeParams(List<TypeParam> typeParams) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code superArgs} set to the given value.
         *
         * @param superArgs the new value
         * @return the copy
         */
        public ClassDecl withSuperArgs(@Nullable List<Expr> superArgs) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code constructors} set to the given value.
         *
         * @param constructors the new value
         * @return the copy
         */
        public ClassDecl withConstructors(List<Constructor> constructors) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code constructorPos} set to the given value.
         *
         * @param constructorPos the new value
         * @return the copy
         */
        public ClassDecl withConstructorPos(@Nullable Pos constructorPos) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code privateConstructor} set to the given value.
         *
         * @param privateConstructor the new value
         * @return the copy
         */
        public ClassDecl withPrivateConstructor(boolean privateConstructor) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
        /**
         * Returns a copy with {@code constructorAnnotations} set to the given value.
         *
         * @param constructorAnnotations the new value
         * @return the copy
         */
        public ClassDecl withConstructorAnnotations(List<Annotation> constructorAnnotations) {
            return new ClassDecl(pos, namePos, isPrivate, name, parameters, properties, methods, supertypes, annotations, typeParams, superArgs, constructors, constructorPos, privateConstructor, constructorAnnotations);
        }
    }
    /**
     * `constructor(opt: String?) = this(opt, null)` in a class or data class: another Java constructor, which passes its
     * arguments to the class's parameters or the data class's fields. namePos is where `constructor` is, thisPos where the call of `this` is; vararg as for a function.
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
        /** Creates the record, checking the values of its fields. */
        public Constructor {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.elements(params, "params");
            Nulls.elements(args, "args");
            Nulls.param(thisPos, "thisPos");
            Nulls.elements(annotations, "annotations");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Constructor withPos(Pos pos) {
            return new Constructor(pos, namePos, isPrivate, params, args, thisPos, annotations, vararg);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public Constructor withNamePos(Pos namePos) {
            return new Constructor(pos, namePos, isPrivate, params, args, thisPos, annotations, vararg);
        }
        /**
         * Returns a copy with {@code isPrivate} set to the given value.
         *
         * @param isPrivate the new value
         * @return the copy
         */
        public Constructor withIsPrivate(boolean isPrivate) {
            return new Constructor(pos, namePos, isPrivate, params, args, thisPos, annotations, vararg);
        }
        /**
         * Returns a copy with {@code params} set to the given value.
         *
         * @param params the new value
         * @return the copy
         */
        public Constructor withParams(List<Expr.Param> params) {
            return new Constructor(pos, namePos, isPrivate, params, args, thisPos, annotations, vararg);
        }
        /**
         * Returns a copy with {@code args} set to the given value.
         *
         * @param args the new value
         * @return the copy
         */
        public Constructor withArgs(List<Expr> args) {
            return new Constructor(pos, namePos, isPrivate, params, args, thisPos, annotations, vararg);
        }
        /**
         * Returns a copy with {@code thisPos} set to the given value.
         *
         * @param thisPos the new value
         * @return the copy
         */
        public Constructor withThisPos(Pos thisPos) {
            return new Constructor(pos, namePos, isPrivate, params, args, thisPos, annotations, vararg);
        }
        /**
         * Returns a copy with {@code annotations} set to the given value.
         *
         * @param annotations the new value
         * @return the copy
         */
        public Constructor withAnnotations(List<Annotation> annotations) {
            return new Constructor(pos, namePos, isPrivate, params, args, thisPos, annotations, vararg);
        }
        /**
         * Returns a copy with {@code vararg} set to the given value.
         *
         * @param vararg the new value
         * @return the copy
         */
        public Constructor withVararg(boolean vararg) {
            return new Constructor(pos, namePos, isPrivate, params, args, thisPos, annotations, vararg);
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
        private static final class Checks$EnumDecl {
            static final Nulls.Check arguments = Nulls.collectionOf(Nulls.collectionOf(Nulls.REQUIRED));
        }
        /** Creates the record, checking the values of its fields. */
        public EnumDecl {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.elements(constants, "constants");
            Nulls.elements(annotations, "annotations");
            Nulls.elements(fields, "fields");
            Nulls.nested(arguments, "arguments", Checks$EnumDecl.arguments);
            Nulls.elements(supertypes, "supertypes");
            Nulls.elements(methods, "methods");
            Nulls.elements(constantPositions, "constantPositions");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public EnumDecl withPos(Pos pos) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public EnumDecl withNamePos(Pos namePos) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
        }
        /**
         * Returns a copy with {@code isPrivate} set to the given value.
         *
         * @param isPrivate the new value
         * @return the copy
         */
        public EnumDecl withIsPrivate(boolean isPrivate) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public EnumDecl withName(String name) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
        }
        /**
         * Returns a copy with {@code constants} set to the given value.
         *
         * @param constants the new value
         * @return the copy
         */
        public EnumDecl withConstants(List<String> constants) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
        }
        /**
         * Returns a copy with {@code annotations} set to the given value.
         *
         * @param annotations the new value
         * @return the copy
         */
        public EnumDecl withAnnotations(List<Annotation> annotations) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
        }
        /**
         * Returns a copy with {@code fields} set to the given value.
         *
         * @param fields the new value
         * @return the copy
         */
        public EnumDecl withFields(List<Expr.Param> fields) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
        }
        /**
         * Returns a copy with {@code arguments} set to the given value.
         *
         * @param arguments the new value
         * @return the copy
         */
        public EnumDecl withArguments(List<List<Expr>> arguments) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
        }
        /**
         * Returns a copy with {@code supertypes} set to the given value.
         *
         * @param supertypes the new value
         * @return the copy
         */
        public EnumDecl withSupertypes(List<TypeRef> supertypes) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
        }
        /**
         * Returns a copy with {@code methods} set to the given value.
         *
         * @param methods the new value
         * @return the copy
         */
        public EnumDecl withMethods(List<Function> methods) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
        }
        /**
         * Returns a copy with {@code constantPositions} set to the given value.
         *
         * @param constantPositions the new value
         * @return the copy
         */
        public EnumDecl withConstantPositions(List<Pos> constantPositions) {
            return new EnumDecl(pos, namePos, isPrivate, name, constants, annotations, fields, arguments, supertypes, methods, constantPositions);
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
        /** Creates the record, checking the values of its fields. */
        public Property {
            Nulls.param(pos, "pos");
            Nulls.param(namePos, "namePos");
            Nulls.param(name, "name");
            Nulls.elements(annotations, "annotations");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Property withPos(Pos pos) {
            return new Property(pos, namePos, isPrivate, name, type, init, mutable, annotations, isLate);
        }
        /**
         * Returns a copy with {@code namePos} set to the given value.
         *
         * @param namePos the new value
         * @return the copy
         */
        public Property withNamePos(Pos namePos) {
            return new Property(pos, namePos, isPrivate, name, type, init, mutable, annotations, isLate);
        }
        /**
         * Returns a copy with {@code isPrivate} set to the given value.
         *
         * @param isPrivate the new value
         * @return the copy
         */
        public Property withIsPrivate(boolean isPrivate) {
            return new Property(pos, namePos, isPrivate, name, type, init, mutable, annotations, isLate);
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public Property withName(String name) {
            return new Property(pos, namePos, isPrivate, name, type, init, mutable, annotations, isLate);
        }
        /**
         * Returns a copy with {@code type} set to the given value.
         *
         * @param type the new value
         * @return the copy
         */
        public Property withType(@Nullable TypeRef type) {
            return new Property(pos, namePos, isPrivate, name, type, init, mutable, annotations, isLate);
        }
        /**
         * Returns a copy with {@code init} set to the given value.
         *
         * @param init the new value
         * @return the copy
         */
        public Property withInit(@Nullable Expr init) {
            return new Property(pos, namePos, isPrivate, name, type, init, mutable, annotations, isLate);
        }
        /**
         * Returns a copy with {@code mutable} set to the given value.
         *
         * @param mutable the new value
         * @return the copy
         */
        public Property withMutable(boolean mutable) {
            return new Property(pos, namePos, isPrivate, name, type, init, mutable, annotations, isLate);
        }
        /**
         * Returns a copy with {@code annotations} set to the given value.
         *
         * @param annotations the new value
         * @return the copy
         */
        public Property withAnnotations(List<Annotation> annotations) {
            return new Property(pos, namePos, isPrivate, name, type, init, mutable, annotations, isLate);
        }
        /**
         * Returns a copy with {@code isLate} set to the given value.
         *
         * @param isLate the new value
         * @return the copy
         */
        public Property withIsLate(boolean isLate) {
            return new Property(pos, namePos, isPrivate, name, type, init, mutable, annotations, isLate);
        }
    }
    /** Whether a function takes that many arguments: as many as its parameters, or with a `vararg` any number for the last. */
    public static boolean takes(Function f, int arity) {
        Nulls.param(f, "f");
        return f.params().size() == arity || (f.vararg() && arity >= f.params().size() - 1);
    }
    /** `withRoom` for the field `room`: the method of every data class that returns a copy with that field changed. */
    public static String witherName(String field) {
        Nulls.param(field, "field");
        return "with" + Character.toUpperCase(field.charAt(0)) + field.substring(1);
    }
    /** The type of the values a {@code vararg} parameter takes: {@code String} of the {@code List<String>} it is in the body. */
    public static TypeRef elementType(Expr.Param vararg) {
        Nulls.param(vararg, "vararg");
        return java.util.Objects.requireNonNull(vararg.type()).args().getFirst();
    }
}
