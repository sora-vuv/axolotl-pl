package org.axl.javac;

import com.sun.tools.javac.code.Attribute;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.TargetType;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.TypeAnnotationPosition.TypePathEntry;
import com.sun.tools.javac.code.TypeAnnotationPosition.TypePathEntryKind;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.Types;

/** javac 21 retains binary type annotations on the method, but can omit them from its type mirrors. */
final class ClassfileTypes {
    private ClassfileTypes() {}

    static TypeMirror parameter(ExecutableElement method, int index, Types types) {
        return methodType(method, method.getParameters().get(index).asType(), TargetType.METHOD_FORMAL_PARAMETER, index, types);
    }

    static TypeMirror returned(ExecutableElement method, Types types) {
        return methodType(method, method.getReturnType(), TargetType.METHOD_RETURN, -1, types);
    }

    private static TypeMirror methodType(ExecutableElement method, TypeMirror parameter, TargetType target, int index, Types types) {
        boolean available = ModuleLayer.boot().findModule("jdk.compiler")
                .map(module -> module.isExported("com.sun.tools.javac.code", ClassfileTypes.class.getModule())
                        && module.isExported("com.sun.tools.javac.util", ClassfileTypes.class.getModule())).orElse(false);
        if (!available || !(method instanceof Symbol.MethodSymbol symbol)) {
            return parameter;
        }
        for (Attribute.TypeCompound annotation : symbol.getRawTypeAttributes()) {
            if (annotation.position.type == target && (target != TargetType.METHOD_FORMAL_PARAMETER || annotation.position.parameter_index == index)) {
                parameter = annotated(parameter, new ArrayList<>(annotation.position.location), annotation, types);
            }
        }
        return parameter;
    }

    private static TypeMirror annotated(TypeMirror type, List<TypePathEntry> path, Attribute.TypeCompound annotation, Types types) {
        if (type instanceof DeclaredType declared && declared.getEnclosingType() instanceof DeclaredType enclosing) {
            int depth = 0;
            for (TypeMirror outer = enclosing; outer instanceof DeclaredType owner; outer = owner.getEnclosingType()) {
                depth++;
            }
            int inner = 0;
            while (inner < path.size() && path.get(inner).equals(TypePathEntry.INNER_TYPE)) {
                inner++;
            }
            if (inner < depth) {
                DeclaredType changed = (DeclaredType) annotated(enclosing, path, annotation, types);
                return declared(declared, changed, declared.getTypeArguments(), types);
            }
            path = path.subList(depth, path.size());
        }
        if (path.isEmpty()) {
            Type original = (Type) type;
            if (original.getAnnotationMirrors().stream().anyMatch(existing -> existing.type.tsym.equals(annotation.type.tsym))) {
                return original;
            }
            return original.annotatedType(original.getAnnotationMirrors().append(annotation));
        }
        TypePathEntry first = path.getFirst();
        List<TypePathEntry> rest = path.subList(1, path.size());
        if (first.equals(TypePathEntry.ARRAY) && type instanceof ArrayType array) {
            return preserve(types.getArrayType(annotated(array.getComponentType(), rest, annotation, types)), type);
        }
        if (first.equals(TypePathEntry.WILDCARD) && type instanceof WildcardType wildcard) {
            TypeMirror upper = wildcard.getExtendsBound();
            TypeMirror lower = wildcard.getSuperBound();
            return preserve(types.getWildcardType(upper == null ? null : annotated(upper, rest, annotation, types),
                    lower == null ? null : annotated(lower, rest, annotation, types)), type);
        }
        if (first.tag == TypePathEntryKind.TYPE_ARGUMENT && type instanceof DeclaredType declared
                && first.arg < declared.getTypeArguments().size()) {
            List<TypeMirror> args = new ArrayList<>(declared.getTypeArguments());
            args.set(first.arg, annotated(args.get(first.arg), rest, annotation, types));
            return declared(declared, declared.getEnclosingType(), args, types);
        }
        return type;
    }

    private static TypeMirror declared(DeclaredType original, TypeMirror enclosing, List<? extends TypeMirror> args, Types types) {
        TypeElement owner = (TypeElement) original.asElement();
        TypeMirror[] values = args.toArray(TypeMirror[]::new);
        return preserve(enclosing instanceof DeclaredType outer ? types.getDeclaredType(outer, owner, values)
                : types.getDeclaredType(owner, values), original);
    }

    private static TypeMirror preserve(TypeMirror rebuilt, TypeMirror original) {
        return ((Type) rebuilt).annotatedType(((Type) original).getAnnotationMirrors());
    }
}
