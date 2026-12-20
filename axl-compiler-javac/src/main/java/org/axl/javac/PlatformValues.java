package org.axl.javac;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.util.Elements;
import javax.tools.JavaFileObject;
import org.axl.compiler.JavaNullness;

/**
 * Which declarations say nothing about null, for strict null mode: their values may be null, as if
 * they had the type `T?`.
 */
final class PlatformValues {

    private PlatformValues() {}

    /** For strict null mode: {@link #isPlatform(Element, Collection)}, but not the build's own Java, see {@link #ownCode}. */
    static boolean isPlatform(Element element, Collection<String> trusted, Elements elements) {
        return isPlatform(element, trusted) && !ownCode(element, elements);
    }

    /**
     * A method or field whose result says nothing about null; locals, classes and constants are not. trusted
     * holds the packages, classes and members the build trusts, whose results are not null unless annotated so.
     */
    static boolean isPlatform(Element element, Collection<String> trusted) {
        if (element == null || element.getKind() != ElementKind.METHOD && element.getKind() != ElementKind.FIELD) {
            return false;
        }
        // javac takes `Status.class` for a field `class` of the class, which is never null.
        if (element.getKind() == ElementKind.FIELD && element.getSimpleName().contentEquals("class")) {
            return false;
        }
        // JDK constants like `System.out` are set once at class init; flagging them would bury real problems.
        if (element.getKind() == ElementKind.FIELD && element.getModifiers().containsAll(Set.of(Modifier.STATIC, Modifier.FINAL))
                && (isJdk(element) || element instanceof VariableElement field && field.getConstantValue() != null
                || element.getEnclosingElement() instanceof TypeElement owner
                && JavaNullness.neverNullConstant(owner.getQualifiedName().toString()))) {
            return false;
        }
        TypeMirror type = element instanceof ExecutableElement method ? method.getReturnType() : element.asType();
        if (type.getKind().isPrimitive() || type.getKind() == TypeKind.VOID || neverNull(element) || fluent(element)
                || element instanceof ExecutableElement && JavaNullness.returnsOptional(qualifiedName(type))) {
            return false;
        }
        return !trusted(element) && !trustedLibrary(element) && !argumentMatcher(element) && !named(trusted, element)
                && !annotated(element, type, List.of("NonNull", "NotNull", "Nonnull", "Nullable"));
    }

    /** Component trust is independent of an array field's root qualifier. Kotlin metadata is outside this Java-only proof. */
    static boolean untrustedArrayComponents(VariableElement field, Collection<String> names, Elements elements) {
        if (ownCode(field, elements) || trusted(field) || trustedLibrary(field) || argumentMatcher(field)
                || named(names, field) || isJdk(field)) { return false; }
        for (Element declaration = field.getEnclosingElement(); declaration != null; declaration = declaration.getEnclosingElement()) {
            if (declaration instanceof TypeElement
                    && hasQualified(declaration.getAnnotationMirrors(), "kotlin.Metadata")) { return false; }
        }
        return true;
    }

    /**
     * Whether strict mode trusts what a method passes to the functions it is given, as it trusts what a method
     * returns: code in a `@NullMarked` scope and the other declarations of {@link #trusted}, what the build trusts,
     * the JDK and library methods trusted for their results, and the build's own Java. Fluent methods are trusted only
     * for what they return.
     */
    static boolean trustedCallee(Element method, Collection<String> trusted, Elements elements) {
        return trusted(method) || trustedLibrary(method) || named(trusted, method) || neverNull(method) || ownCode(method, elements);
    }

    /** A class that states its nullness, that the build trusts with its package or name, or that the build compiles. */
    static boolean trustedType(Element type, Collection<String> trusted, Elements elements) {
        return trusted(type) || type instanceof TypeElement element && JavaNullness.named(trusted, element.getQualifiedName().toString(), "")
                || ownCode(type, elements);
    }

    /**
     * Java the build compiles itself: a source file of this compilation or of its source path, or a class file in a
     * directory of the class path, where Gradle puts the classes of the main source set for the tests and those of the
     * build's other projects. Libraries come in jars and the JDK in modules. Strict mode trusts this code as the default
     * mode does, since the team owns it and NullAway can check it in the same compile; in a `@NullMarked` scope its
     * annotations count as those of a library.
     */
    static boolean ownCode(Element element, Elements elements) {
        Element outermost = element;
        while (outermost.getEnclosingElement() instanceof TypeElement || outermost.getEnclosingElement() instanceof ExecutableElement) {
            outermost = outermost.getEnclosingElement();
        }
        JavaFileObject file = outermost instanceof TypeElement ? elements.getFileObjectOf(outermost) : null;
        return file != null && (file.getKind() == JavaFileObject.Kind.SOURCE || "file".equals(file.toUri().getScheme()));
    }

    /**
     * `builder.addModule(m)`, `reader.with(schema)`, `assertThat(x).isEqualTo(y)`: an instance method that returns
     * its own class, or the type parameter a builder or an assertion declares for itself (`B extends Builder<B>`),
     * gives back the receiver or a changed copy. The bound may be a class the builder extends, as grpc's
     * `ForwardingChannelBuilder2<T extends ManagedChannelBuilder<T>>` has it. Getters and finders of the same class,
     * such as `getParent`, `getCause` or `findValue`, may give null and are not counted.
     */
    static boolean fluent(Element element) {
        if (!(element instanceof ExecutableElement method) || method.getModifiers().contains(Modifier.STATIC)
                || !(method.getEnclosingElement() instanceof TypeElement owner)) {
            return false;
        }
        String name = method.getSimpleName().toString();
        if (name.startsWith("get") || name.startsWith("find")) {
            return false;
        }
        TypeMirror result = method.getReturnType();
        if (result instanceof TypeVariable variable) {
            if (!variable.asElement().getEnclosingElement().equals(owner) || !(variable.getUpperBound() instanceof DeclaredType bound)) {
                return false;
            }
            // A self type names itself in its bound, `T extends ManagedChannelBuilder<T>`; `B body()` of `Response<B>` does not.
            boolean self = bound.getTypeArguments().stream().anyMatch(a -> a instanceof TypeVariable v && v.asElement().equals(variable.asElement()));
            return bound.asElement().equals(owner) || self && bound.asElement() instanceof TypeElement boundClass
                    && hierarchy(owner).contains(boundClass.getQualifiedName().toString());
        }
        return result instanceof DeclaredType declared && declared.asElement().equals(owner);
    }

    private static boolean trustedLibrary(Element element) {
        return element.getEnclosingElement() instanceof TypeElement owner
                && JavaNullness.trustedLibrary(owner.getQualifiedName().toString(), element.getSimpleName().toString());
    }

    private static boolean argumentMatcher(Element element) {
        return element.getEnclosingElement() instanceof TypeElement owner && JavaNullness.argumentMatcher(owner.getQualifiedName().toString(), element.getSimpleName().toString());
    }

    private static boolean named(Collection<String> names, Element member) {
        return member.getEnclosingElement() instanceof TypeElement owner
                && JavaNullness.named(names, owner.getQualifiedName().toString(), member.getSimpleName().toString());
    }

    /** A JDK method that never returns null although nothing says so; see {@link JavaNullness#neverNull}. */
    private static boolean neverNull(Element element) {
        if (!(element instanceof ExecutableElement method) || !(method.getEnclosingElement() instanceof TypeElement owner)) {
            return false;
        }
        return JavaNullness.neverNull(hierarchy(owner), packageOf(owner), method.getSimpleName().toString(),
                method.getParameters().size(), method.getModifiers().contains(Modifier.STATIC), method.isDefault(),
                index -> qualifiedName(method.getParameters().get(index).asType()))
                || JavaNullness.antlrListAccessor(hierarchy(owner), owner.getEnclosingElement() instanceof TypeElement outer
                        ? hierarchy(outer) : List.of(), method.getParameters().size(), qualifiedName(method.getReturnType()));
    }

    /** Trusted enumerations with no null elements; see {@link JavaNullness#neverNullElements}. */
    static boolean neverNullElements(ExecutableElement method) {
        return method.getEnclosingElement() instanceof TypeElement owner
                && JavaNullness.neverNullElements(hierarchy(owner), method.getSimpleName().toString(), method.getParameters().size());
    }

    /** protoc's `getTagsOrDefault(key, defaultValue)`, which gives the default for a missing key. */
    static boolean protobufMapDefault(ExecutableElement method) {
        return method.getEnclosingElement() instanceof TypeElement owner
                && JavaNullness.protobufMapDefault(hierarchy(owner), method.getSimpleName().toString(), method.getParameters().size());
    }

    /** `System.getProperty("k", "d")` gives its last argument when it has nothing else to give. */
    static boolean returnsDefault(ExecutableElement method) {
        return method.getEnclosingElement() instanceof TypeElement owner
                && JavaNullness.returnsDefault(hierarchy(owner), method.getSimpleName().toString(), method.getParameters().size());
    }

    private static String qualifiedName(TypeMirror type) {
        return type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement element
                ? element.getQualifiedName().toString() : "";
    }

    private static String packageOf(Element element) {
        for (Element e = element; e != null; e = e.getEnclosingElement()) {
            if (e instanceof PackageElement pkg) {
                return pkg.getQualifiedName().toString();
            }
        }
        return "";
    }

    static boolean isJdk(Element element) {
        for (Element e = element; e != null; e = e.getEnclosingElement()) {
            if (e instanceof PackageElement pkg) {
                String name = pkg.getQualifiedName().toString();
                return name.startsWith("java.") || name.startsWith("javax.");
            }
        }
        return false;
    }

    /** Whether a declaration states that it accepts or returns null, or NullAway's models say it returns null. */
    static boolean isNullable(Element element, TypeMirror type) {
        return annotated(element, type, List.of("Nullable"))
                || element instanceof ExecutableElement method && method.getEnclosingElement() instanceof TypeElement owner
                && JavaNullness.modeledNullable(hierarchy(owner), method.getSimpleName().toString(), method.getParameters().size());
    }

    /** `poll` of a `Queue<String>` returns null when the queue is empty, although `String` has no `?`. */
    static boolean returnsNullByContract(ExecutableElement method) {
        return !method.getReturnType().getKind().isPrimitive() && method.getEnclosingElement() instanceof TypeElement owner
                && JavaNullness.nullByContract(hierarchy(owner), method.getSimpleName().toString(), method.getParameters().size(),
                        index -> qualifiedName(method.getParameters().get(index).asType()));
    }

    /** The canonical names of a class and of all its supertypes, through which the tables find overrides. */
    private static List<String> hierarchy(TypeElement type) {
        List<String> result = new ArrayList<>();
        addHierarchy(type, result);
        return result;
    }

    private static void addHierarchy(TypeElement type, List<String> result) {
        if (!result.contains(type.getQualifiedName().toString())) {
            result.add(type.getQualifiedName().toString());
        }
        List<TypeMirror> parents = new ArrayList<>(type.getInterfaces());
        parents.add(type.getSuperclass());
        for (TypeMirror parent : parents) {
            if (parent instanceof DeclaredType declared) {
                addHierarchy((TypeElement) declared.asElement(), result);
            }
        }
    }

    /**
     * Axolotl's runtime, `Objects.requireNonNull`, code in a `@NullMarked` scope (but not in a `@NullUnmarked`
     * one inside it), and the stream operations pipes expand to state or guarantee their nullness. So do the
     * methods of a package with Spring's `@NonNullApi` and the fields of one with `@NonNullFields`, which make
     * what is not `@Nullable` non-null.
     */
    static boolean trusted(Element element) {
        for (Element e = element; e != null; e = e.getEnclosingElement()) {
            if (e instanceof PackageElement pkg && (pkg.getQualifiedName().contentEquals("axl.lang")
                    || pkg.getQualifiedName().contentEquals("java.util.stream"))) {
                return true;
            }
            if (e instanceof TypeElement type && type.getQualifiedName().contentEquals("java.util.Objects")
                    && element.getSimpleName().toString().startsWith("requireNonNull")) {
                return true;
            }
            if (e instanceof TypeElement type && type.getQualifiedName().contentEquals("java.util.Collection")
                    && element.getSimpleName().contentEquals("stream")) {
                return true;
            }
            if (hasAnnotation(e.getAnnotationMirrors(), "NullUnmarked")) {
                return false;
            }
            if (hasAnnotation(e.getAnnotationMirrors(), "NullMarked")) {
                return true;
            }
            if (e instanceof PackageElement && hasQualified(e.getAnnotationMirrors(),
                    element.getKind() == ElementKind.FIELD ? "org.springframework.lang.NonNullFields" : "org.springframework.lang.NonNullApi")) {
                return true;
            }
        }
        return false;
    }

    /** Whether the declaration is in a `@NullMarked` scope: the innermost `@NullMarked` or `@NullUnmarked` decides. */
    static boolean nullMarked(Element element) {
        for (Element e = element; e != null; e = e.getEnclosingElement()) {
            if (hasAnnotation(e.getAnnotationMirrors(), "NullUnmarked")) {
                return false;
            }
            if (hasAnnotation(e.getAnnotationMirrors(), "NullMarked")) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasQualified(List<? extends AnnotationMirror> annotations, String qualifiedName) {
        return annotations.stream().anyMatch(a -> a.getAnnotationType().asElement() instanceof TypeElement type
                && type.getQualifiedName().contentEquals(qualifiedName));
    }

    private static boolean annotated(Element element, TypeMirror type, List<String> names) {
        return names.stream().anyMatch(n -> hasAnnotation(element.getAnnotationMirrors(), n)
                || hasAnnotation(type.getAnnotationMirrors(), n));
    }

    static boolean hasAnnotation(List<? extends AnnotationMirror> annotations, String simpleName) {
        return annotations.stream().anyMatch(a -> a.getAnnotationType().asElement().getSimpleName().contentEquals(simpleName));
    }
}
