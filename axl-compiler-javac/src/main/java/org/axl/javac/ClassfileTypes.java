package org.axl.javac;

import com.sun.tools.javac.code.Attribute;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.TargetType;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.TypeMetadata;
import com.sun.tools.javac.code.TypeAnnotationPosition.TypePathEntry;
import com.sun.tools.javac.code.TypeAnnotationPosition.TypePathEntryKind;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeParameterElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.Types;

/** javac 21 retains binary type annotations on symbols, but can omit them from its type mirrors. */
final class ClassfileTypes {
    private ClassfileTypes() {}

    static TypeMirror parameter(ExecutableElement method, int index, Types types) {
        return memberType(method, method.getParameters().get(index).asType(), TargetType.METHOD_FORMAL_PARAMETER, index, -1, types);
    }

    static TypeMirror returned(ExecutableElement method, Types types) {
        return memberType(method, method.getReturnType(), TargetType.METHOD_RETURN, -1, -1, types);
    }

    static List<? extends TypeMirror> bounds(TypeParameterElement variable, Types types) {
        Element owner = variable.getGenericElement();
        List<? extends TypeParameterElement> variables = owner instanceof ExecutableElement method ? method.getTypeParameters()
                : owner instanceof TypeElement type ? type.getTypeParameters() : List.of();
        int parameter = variables.indexOf(variable);
        List<? extends TypeMirror> declared = variable.getBounds();
        if (parameter < 0 || declared.isEmpty()) { return declared; }
        int offset = declared.getFirst() instanceof DeclaredType first && first.asElement().getKind().isInterface() ? 1 : 0;
        List<TypeMirror> result = new ArrayList<>();
        TargetType target = owner instanceof ExecutableElement ? TargetType.METHOD_TYPE_PARAMETER_BOUND : TargetType.CLASS_TYPE_PARAMETER_BOUND;
        for (int i = 0; i < declared.size(); i++) {
            result.add(memberType(owner, declared.get(i), target, parameter, i + offset, types));
        }
        return result;
    }

    private static TypeMirror memberType(Element member, TypeMirror parameter, TargetType target, int index, int bound, Types types) {
        boolean available = ModuleLayer.boot().findModule("jdk.compiler")
                .map(module -> module.isExported("com.sun.tools.javac.code", ClassfileTypes.class.getModule())
                        && module.isExported("com.sun.tools.javac.util", ClassfileTypes.class.getModule())).orElse(false);
        if (!available || !(member instanceof Symbol symbol)) {
            return parameter;
        }
        for (Attribute.TypeCompound annotation : symbol.getRawTypeAttributes()) {
            if (annotation.position.type == target
                    && (index < 0 || annotation.position.parameter_index == index)
                    && (bound < 0 || annotation.position.bound_index == bound)) {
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
            return replaceAnnotations(original, original.getAnnotationMirrors().append(annotation));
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
        return replaceAnnotations((Type) rebuilt, ((Type) original).getAnnotationMirrors());
    }

    /** annotatedType adds a metadata kind; replace that kind without stripping nested type metadata. */
    private static Type replaceAnnotations(Type type, com.sun.tools.javac.util.List<Attribute.TypeCompound> annotations) {
        Type bare = type.dropMetadata(TypeMetadata.Annotations.class);
        return annotations.isEmpty() ? bare : bare.annotatedType(annotations);
    }

}
