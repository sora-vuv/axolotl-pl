package org.axl.javac;

import com.sun.source.util.JavacTask;
import com.sun.tools.javac.api.BasicJavacTask;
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
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.Types;

/** javac 21 retains binary type annotations on symbols, but can omit them from its type mirrors. */
final class ClassfileTypes {
    private ClassfileTypes() {}

    /** Capture conversion hides the wildcard of, for example, the result of list.subList(...). */
    static WildcardType wildcard(TypeMirror type) {
        return available("code") && type instanceof Type.CapturedType captured ? captured.wildcard : null;
    }

    static TypeMirror parameter(ExecutableElement method, int index, Types types) {
        TypeMirror declared = method.getParameters().get(index).asType();
        return available("code", "util") ? memberType(method, declared, TargetType.METHOD_FORMAL_PARAMETER, index, -1, types) : declared;
    }

    static TypeMirror returned(ExecutableElement method, Types types) {
        return available("code", "util") ? memberType(method, method.getReturnType(), TargetType.METHOD_RETURN, -1, -1, types)
                : method.getReturnType();
    }

    static TypeMirror field(VariableElement field, Types types) {
        return available("code", "util") ? memberType(field, field.asType(), TargetType.FIELD, -1, -1, types)
                : field.asType();
    }

    static List<? extends TypeMirror> bounds(TypeParameterElement variable, Types types) {
        if (!available("code", "util")) { return variable.getBounds(); }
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

    /** The public Types facade strips annotations from direct supertypes on JDK 21. */
    static com.sun.tools.javac.code.Types preservingTypes(JavacTask task) {
        return available("api", "code", "util") && task instanceof BasicJavacTask basic
                ? com.sun.tools.javac.code.Types.instance(basic.getContext()) : null;
    }

    /** Declaration edges for callers that already carry their own type-variable bindings. */
    static List<? extends TypeMirror> declarationSupertypes(TypeElement owner, Types types) {
        boolean supported = available("code", "util");
        List<TypeMirror> result = new ArrayList<>();
        TypeMirror superclass = owner.getSuperclass();
        result.add(supported && superclass instanceof DeclaredType
                ? memberType(owner, superclass, TargetType.CLASS_EXTENDS, 65535, -1, types) : superclass);
        for (int i = 0; i < owner.getInterfaces().size(); i++) {
            TypeMirror parent = owner.getInterfaces().get(i);
            result.add(supported ? memberType(owner, parent, TargetType.CLASS_EXTENDS, i, -1, types) : parent);
        }
        return result;
    }

    /** Instantiated views with declaration-site CLASS_EXTENDS annotations restored, without changing symbols. */
    static List<? extends TypeMirror> directSupertypes(DeclaredType actual, Types types,
                                                       com.sun.tools.javac.code.Types preserving) {
        if (preserving == null) { return types.directSupertypes(actual); }
        TypeElement owner = (TypeElement) actual.asElement();
        List<TypeMirror> result = new ArrayList<>();
        for (TypeMirror view : preserving.directSupertypes((Type) actual)) {
            TypeMirror template = null;
            int index = 65535;
            if (sameOwner(owner.getSuperclass(), view)) {
                template = owner.getSuperclass();
            } else {
                for (int i = 0; i < owner.getInterfaces().size(); i++) {
                    if (sameOwner(owner.getInterfaces().get(i), view)) {
                        template = owner.getInterfaces().get(i);
                        index = i;
                        break;
                    }
                }
            }
            result.add(template == null ? view
                    : overlay(memberType(owner, template, TargetType.CLASS_EXTENDS, index, -1, types), view, types));
        }
        return result;
    }

    private static boolean sameOwner(TypeMirror first, TypeMirror second) {
        return first instanceof DeclaredType a && second instanceof DeclaredType b && a.asElement().equals(b.asElement());
    }

    /** Overlay annotations by template shape, treating a type-variable replacement as one root. */
    private static TypeMirror overlay(TypeMirror template, TypeMirror actual, Types types) {
        TypeMirror result = actual;
        if (template instanceof DeclaredType from && actual instanceof DeclaredType to
                && from.asElement().equals(to.asElement()) && from.getTypeArguments().size() == to.getTypeArguments().size()) {
            List<TypeMirror> args = new ArrayList<>();
            for (int i = 0; i < from.getTypeArguments().size(); i++) {
                args.add(overlay(from.getTypeArguments().get(i), to.getTypeArguments().get(i), types));
            }
            TypeMirror enclosing = from.getEnclosingType() instanceof DeclaredType && to.getEnclosingType() instanceof DeclaredType
                    ? overlay(from.getEnclosingType(), to.getEnclosingType(), types) : to.getEnclosingType();
            result = declared(to, enclosing, args, types);
        } else if (template instanceof ArrayType from && actual instanceof ArrayType to) {
            result = preserve(types.getArrayType(overlay(from.getComponentType(), to.getComponentType(), types)), actual);
        } else if (template instanceof WildcardType from && actual instanceof WildcardType to) {
            TypeMirror upper = from.getExtendsBound() != null && to.getExtendsBound() != null
                    ? overlay(from.getExtendsBound(), to.getExtendsBound(), types) : to.getExtendsBound();
            TypeMirror lower = from.getSuperBound() != null && to.getSuperBound() != null
                    ? overlay(from.getSuperBound(), to.getSuperBound(), types) : to.getSuperBound();
            result = preserve(types.getWildcardType(upper, lower), actual);
        }
        // Conservative union: a restored NonNull cannot erase an observed Nullable.
        // This helper restores metadata; it does not resolve conflicting nullness projections.
        var annotations = ((Type) result).getAnnotationMirrors();
        for (Attribute.TypeCompound annotation : ((Type) template).getAnnotationMirrors()) {
            if (annotations.stream().noneMatch(existing -> existing.type.tsym.equals(annotation.type.tsym))) {
                annotations = annotations.append(annotation);
            }
        }
        return replaceAnnotations((Type) result, annotations);
    }

    private static boolean available(String... packages) {
        return ModuleLayer.boot().findModule("jdk.compiler")
                .map(module -> java.util.Arrays.stream(packages).allMatch(name ->
                        module.isExported("com.sun.tools.javac." + name, ClassfileTypes.class.getModule()))).orElse(false);
    }

    private static TypeMirror memberType(Element member, TypeMirror parameter, TargetType target, int index, int bound, Types types) {
        if (!available("code", "util") || !(member instanceof Symbol symbol)) {
            return parameter;
        }
        for (Attribute.TypeCompound annotation : symbol.getRawTypeAttributes()) {
            if (annotation.position.type == target
                    && (target == TargetType.CLASS_EXTENDS ? (annotation.position.type_index & 0xffff) == index
                            : index < 0 || annotation.position.parameter_index == index)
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
        // JavacTypes ignores an explicitly supplied non-parameterized owner, losing
        // its annotations. Rebuild that view directly, leaving the symbol untouched.
        if (enclosing instanceof DeclaredType outer && !((Type) outer).isParameterized()) {
            return preserve(new Type.ClassType((Type) outer,
                    com.sun.tools.javac.util.List.from(args.stream().map(Type.class::cast).toList()), ((Type) original).tsym), original);
        }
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
