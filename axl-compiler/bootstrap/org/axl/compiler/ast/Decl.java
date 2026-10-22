package org.axl.compiler.ast;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public sealed interface Decl {
    Pos pos();
    Pos namePos();
    String name();
    boolean isPrivate();
    List<Annotation> annotations();
    public record Annotation(Pos pos, String name, List<AnnotationArg> args) {
        public Annotation {
            Nulls.param(pos, "pos");
            Nulls.param(name, "name");
            Nulls.elements(args, "args");
        }
    }
    public record AnnotationArg(@Nullable String name, @Nullable Expr value, List<AnnotationArg> elements) {
        public AnnotationArg {
            Nulls.elements(elements, "elements");
        }
    }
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
            List<Function> methods) implements Decl {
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
        }
    }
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
    public static boolean takes(Function f, int arity) {
        Nulls.param(f, "f");
        return f.params().size() == arity || (f.vararg() && arity >= f.params().size() - 1);
    }
    public static TypeRef elementType(Expr.Param vararg) {
        Nulls.param(vararg, "vararg");
        return java.util.Objects.requireNonNull(vararg.type()).args().getFirst();
    }
}
