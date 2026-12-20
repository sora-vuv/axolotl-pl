package org.axl.javac;

import com.sun.source.util.JavacTask;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.TypeParameterElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.axl.compiler.JavaClasses;

/**
 * Reads the classes of the JDK, of the jars and class directories of a classpath, and of Java sources
 * through javac, which opens them as it does for a compilation. The compiler starts with the first
 * question and is released by {@link #close}, or after each question when it is made by {@link #perQuestion}.
 * The answers stay after {@link #close}; a new question starts the compiler again.
 */
public final class JavacClasses implements JavaClasses, AutoCloseable {

    private final List<Path> classpath;
    private final List<Path> sourcepath;
    private final Map<String, ClassShape> shapes = new HashMap<>();
    private final Map<String, Boolean> functionalInterfaces = new HashMap<>();
    private final Map<String, List<MethodShape>> methods = new HashMap<>();
    private final Map<String, List<Signature>> signatures = new HashMap<>();
    private final Map<String, List<List<TypeTerm>>> lambdaParameters = new HashMap<>();
    private final Map<String, List<Integer>> lambdaResultTypeParameters = new HashMap<>();
    private final Map<String, TypeTerm> resultTerms = new HashMap<>();
    private final Map<String, GenericResult> staticResultTerms = new HashMap<>();
    private final Map<String, String> parameterTypes = new HashMap<>();
    private final Map<String, String> fields = new HashMap<>();
    private final Map<String, String> results = new HashMap<>();
    private final Map<String, String> validated = new HashMap<>();
    private final Map<String, List<String>> annotations = new HashMap<>();
    private final Map<String, List<String>> targets = new HashMap<>();
    private final Map<String, List<String>> thrown = new HashMap<>();
    private final Map<String, List<OverridableMethod>> overridable = new HashMap<>();
    private final boolean keepOpen;
    // The number of runs of keptOpenFor under way, during which a compiler made per question stays open.
    private int keptOpen;
    private StandardJavaFileManager files;
    private Elements elements;
    private Types types;
    private com.sun.tools.javac.code.Types preservingTypes;

    /** sourcepath: the directories with the Java sources the code uses. */
    public JavacClasses(List<Path> classpath, List<Path> sourcepath) {
        this(classpath, sourcepath, true);
    }

    /** For a holder that cannot close it: the compiler is released after each answer, which it then starts again. */
    public static JavacClasses perQuestion(List<Path> classpath, List<Path> sourcepath) {
        return new JavacClasses(classpath, sourcepath, false);
    }

    private JavacClasses(List<Path> classpath, List<Path> sourcepath, boolean keepOpen) {
        this.keepOpen = keepOpen;
        this.classpath = new ArrayList<>(RuntimeClasspath.entries());
        this.classpath.addAll(classpath);
        this.sourcepath = sourcepath.stream().filter(Files::isDirectory).toList();
    }

    @Override
    public synchronized boolean functionalInterface(String qualifiedName) {
        return functionalInterfaces.computeIfAbsent(qualifiedName, name -> {
            try {
                TypeElement type = typeNamed(name);
                return type != null && !type.getModifiers().contains(Modifier.SEALED) && elements.isFunctionalInterface(type);
            } catch (RuntimeException e) {
                return false;
            } finally {
                release();
            }
        });
    }

    @Override
    public synchronized ClassShape shape(String qualifiedName) {
        if (!shapes.containsKey(qualifiedName)) {
            shapes.put(qualifiedName, read(qualifiedName));
        }
        return shapes.get(qualifiedName);
    }

    @Override
    public synchronized List<MethodShape> methods(String qualifiedName) {
        if (!methods.containsKey(qualifiedName)) {
            methods.put(qualifiedName, readMethods(qualifiedName));
        }
        return methods.get(qualifiedName);
    }

    @Override
    public synchronized List<Signature> signatures(String qualifiedName, String name) {
        return signatures(qualifiedName, name, false);
    }

    @Override
    public synchronized List<Signature> signatures(String qualifiedName, String name, boolean staticOnly) {
        String key = qualifiedName + "#" + name + (staticOnly ? "#static" : "");
        if (!signatures.containsKey(key)) {
            signatures.put(key, readSignatures(qualifiedName, name, staticOnly, null));
        }
        return signatures.get(key);
    }

    @Override
    public synchronized List<Signature> importedSignatures(String qualifiedName, String name, String packageName) {
        String key = qualifiedName + "#" + name + "#import#" + packageName;
        return signatures.computeIfAbsent(key, k -> readSignatures(qualifiedName, name, true, packageName));
    }

    @Override
    public synchronized List<Signature> inheritedSignatures(String qualifiedName, String name, String packageName) {
        String key = qualifiedName + "#" + name + "#inherit#" + packageName;
        return signatures.computeIfAbsent(key, k -> readSignatures(qualifiedName, name, false, packageName));
    }

    @Override
    public synchronized String parameterType(String qualifiedName, String name, int arity, int index) {
        String key = qualifiedName + "#" + name + "#" + arity + "#" + index;
        if (!parameterTypes.containsKey(key)) {
            parameterTypes.put(key, readParameterType(qualifiedName, name, arity, index));
        }
        return parameterTypes.get(key);
    }

    @Override
    public synchronized List<List<TypeTerm>> lambdaParameters(String qualifiedName, String name, int arity, int index, int count) {
        String key = qualifiedName + "#" + name + "#" + arity + "#" + index + "#" + count;
        if (!lambdaParameters.containsKey(key)) {
            lambdaParameters.put(key, readLambdaParameters(qualifiedName, name, arity, index, count));
        }
        return lambdaParameters.get(key);
    }

    @Override
    public synchronized List<Integer> lambdaResultTypeParameters(String qualifiedName, String name, int arity,
                                                               int index, int count, int typeArguments) {
        String key = qualifiedName + "#" + name + "#" + arity + "#" + index + "#" + count + "#" + typeArguments;
        return lambdaResultTypeParameters.computeIfAbsent(key,
                unused -> readLambdaResultTypeParameters(qualifiedName, name, arity, index, count, typeArguments));
    }

    @Override
    public synchronized TypeTerm resultTerm(String qualifiedName, String name, int arity) {
        String key = qualifiedName + "#" + name + "#" + arity;
        if (!resultTerms.containsKey(key)) {
            resultTerms.put(key, readResultTerm(qualifiedName, name, arity));
        }
        return resultTerms.get(key);
    }

    @Override
    public synchronized GenericResult staticResultTerm(String qualifiedName, String name, int arity) {
        String key = qualifiedName + "#" + name + "#" + arity;
        if (!staticResultTerms.containsKey(key)) {
            staticResultTerms.put(key, readStaticResultTerm(qualifiedName, name, arity));
        }
        return staticResultTerms.get(key);
    }

    @Override
    public synchronized String fieldType(String qualifiedName, String name) {
        String key = qualifiedName + "#" + name;
        if (!fields.containsKey(key)) {
            fields.put(key, readFieldType(qualifiedName, name));
        }
        return fields.get(key);
    }

    @Override
    public synchronized String result(String qualifiedName, String name, int arity) {
        String key = qualifiedName + "#" + name + "#" + arity;
        if (!results.containsKey(key)) {
            results.put(key, readResult(qualifiedName, name, arity));
        }
        return results.get(key);
    }

    @Override
    public synchronized String validated(String qualifiedName, String name, int arity) {
        String key = qualifiedName + "#" + name + "#" + arity;
        if (!validated.containsKey(key)) {
            validated.put(key, readValidated(qualifiedName, name, arity));
        }
        return validated.get(key);
    }

    @Override
    public synchronized List<String> annotations(String qualifiedName) {
        if (!annotations.containsKey(qualifiedName)) {
            annotations.put(qualifiedName, readAnnotations(qualifiedName));
        }
        return annotations.get(qualifiedName);
    }

    @Override
    public synchronized List<String> targets(String qualifiedName) {
        if (!targets.containsKey(qualifiedName)) {
            targets.put(qualifiedName, readTargets(qualifiedName));
        }
        return targets.get(qualifiedName);
    }

    @Override
    public synchronized List<OverridableMethod> overridable(String qualifiedName) {
        if (!overridable.containsKey(qualifiedName)) {
            overridable.put(qualifiedName, readOverridable(qualifiedName));
        }
        return overridable.get(qualifiedName);
    }

    @Override
    public synchronized List<String> thrown(String qualifiedName, String name, int arity) {
        String key = qualifiedName + "#" + name + "#" + arity;
        if (!thrown.containsKey(key)) {
            thrown.put(key, readThrown(qualifiedName, name, arity));
        }
        return thrown.get(key);
    }

    /**
     * Runs work, such as a translation, with the compiler started once for all its questions: starting it costs more
     * than most answers, and a translation of a long file asks hundreds of them. A compiler made per question is
     * released again at the end.
     */
    public <T> T keptOpenFor(Supplier<T> work) {
        synchronized (this) {
            keptOpen++;
        }
        try {
            return work.get();
        } finally {
            synchronized (this) {
                keptOpen--;
                release();
            }
        }
    }

    @Override
    public synchronized void close() throws IOException {
        if (files != null) {
            files.close();
            files = null;
            elements = null;
            types = null;
            preservingTypes = null;
        }
    }

    private ClassShape read(String qualifiedName) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) {
                return null;
            }
            List<String> typeParameters = type.getTypeParameters().stream().map(p -> p.getSimpleName().toString()).toList();
            List<Supertype> supertypes = new ArrayList<>();
            for (TypeMirror interfaceType : type.getInterfaces()) {
                supertypes.add(supertype(interfaceType));
            }
            if (type.getSuperclass().getKind() == TypeKind.DECLARED) {
                supertypes.add(supertype(type.getSuperclass()));
            }
            List<String> components = new ArrayList<>();
            if (type.getKind() == ElementKind.RECORD) {
                for (RecordComponentElement component : type.getRecordComponents()) {
                    components.add(component.getSimpleName().toString());
                }
            }
            List<String> permitted = new ArrayList<>();
            for (TypeMirror subclass : type.getPermittedSubclasses()) {
                if (subclass instanceof DeclaredType declared) {
                    permitted.add(((TypeElement) declared.asElement()).getQualifiedName().toString());
                }
            }
            List<String> constants = type.getEnclosedElements().stream().filter(e -> e.getKind() == ElementKind.ENUM_CONSTANT)
                    .map(e -> e.getSimpleName().toString()).toList();
            return new ClassShape(type.getKind().isInterface(), typeParameters, supertypes, components, permitted, constants);
        } catch (RuntimeException e) {
            // A class file javac cannot complete.
            return null;
        } finally {
            release();
        }
    }

    private List<MethodShape> readMethods(String qualifiedName) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null || !type.getKind().isInterface()) {
                return List.of();
            }
            List<MethodShape> shapes = new ArrayList<>();
            for (Element member : elements.getAllMembers(type)) {
                // The members of Object are in the list of an interface as well.
                if (member instanceof ExecutableElement method && method.getKind() == ElementKind.METHOD
                        && !method.getModifiers().contains(Modifier.STATIC)
                        && method.getEnclosingElement().getKind().isInterface()) {
                    List<Boolean> parameters = method.getParameters().stream().map(p -> ofInterface(p.asType())).toList();
                    shapes.add(new MethodShape(method.getSimpleName().toString(), parameters,
                            method.getReturnType().getKind() == TypeKind.TYPEVAR));
                }
            }
            return shapes;
        } catch (RuntimeException e) {
            return List.of();
        } finally {
            release();
        }
    }

    private List<Signature> readSignatures(String qualifiedName, String name, boolean staticOnly, String packageName) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) {
                return List.of();
            }
            if (packageName != null) {
                // getAllMembers excludes overridden methods but can include hidden static declarations.
                var methods = ElementFilter.methodsIn(elements.getAllMembers(type)).stream()
                        .filter(m -> m.getSimpleName().contentEquals(name))
                        .filter(m -> staticOnly ? m.getModifiers().contains(Modifier.STATIC) : inherited(type, m))
                        .toList();
                return methods.stream()
                        .filter(m -> m.getModifiers().contains(Modifier.PUBLIC)
                                || !staticOnly && m.getModifiers().contains(Modifier.PROTECTED)
                                || !m.getModifiers().contains(Modifier.PRIVATE)
                                && elements.getPackageOf(m).getQualifiedName().contentEquals(packageName))
                        .filter(m -> !m.getModifiers().contains(Modifier.STATIC) || m.getEnclosingElement() == type
                                || methods.stream().noneMatch(other -> elements.hides(other, m)))
                        .map(JavacClasses::signature).toList();
            }
            boolean constructors = name.equals("<init>");
            List<? extends Element> members = constructors ? type.getEnclosedElements() : elements.getAllMembers(type);
            List<Signature> found = new ArrayList<>();
            for (Element member : members) {
                if (member instanceof ExecutableElement executable && member.getModifiers().contains(Modifier.PUBLIC)
                        && (!staticOnly || member.getModifiers().contains(Modifier.STATIC))
                        && (constructors ? member.getKind() == ElementKind.CONSTRUCTOR
                                : member.getKind() == ElementKind.METHOD && member.getSimpleName().contentEquals(name))) {
                    found.add(signature(executable));
                }
            }
            return found;
        } catch (RuntimeException e) {
            return List.of();
        } finally {
            release();
        }
    }

    private static boolean inherited(TypeElement type, ExecutableElement method) {
        // An interface contributes neither its static methods nor the members of Object javac lists for it.
        return method.getEnclosingElement().getKind().isInterface()
                ? !method.getModifiers().contains(Modifier.STATIC) : !type.getKind().isInterface();
    }

    private static Signature signature(ExecutableElement method) {
        List<String> parameters = method.getParameters().stream().map(p -> erased(p.asType())).toList();
        return new Signature(parameters, method.isVarArgs(),
                method.getKind() == ElementKind.METHOD && method.getReturnType().getKind() == TypeKind.VOID);
    }

    private String readParameterType(String qualifiedName, String name, int arity, int index) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null || index < 0 || index >= arity) {
                return null;
            }
            String result = null;
            for (Element member : elements.getAllMembers(type)) {
                if (!(member instanceof ExecutableElement method) || member.getKind() != ElementKind.METHOD
                        || !member.getSimpleName().contentEquals(name)) {
                    continue;
                }
                int count = method.getParameters().size();
                if (count != arity && !(method.isVarArgs() && arity >= count - 1)) {
                    continue;
                }
                if (result != null || method.isVarArgs() || !method.getModifiers().contains(Modifier.PUBLIC)) {
                    return null;
                }
                TypeMirror parameter = method.getParameters().get(index).asType();
                if (!concrete(parameter)) {
                    return null;
                }
                result = parameter.toString();
            }
            return result;
        } catch (RuntimeException e) {
            return null;
        } finally {
            release();
        }
    }

    private boolean concrete(TypeMirror type) {
        return type.getKind() == TypeKind.DECLARED && type instanceof DeclaredType declared
                && type.getAnnotationMirrors().isEmpty() && declared.asElement() instanceof TypeElement element
                && element.getNestingKind() == javax.lang.model.element.NestingKind.TOP_LEVEL
                && element.getModifiers().contains(Modifier.PUBLIC)
                && declared.getTypeArguments().size() == element.getTypeParameters().size()
                && declared.getTypeArguments().stream().allMatch(this::concrete);
    }

    private List<List<TypeTerm>> readLambdaParameters(String qualifiedName, String name, int arity, int index, int count) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) {
                return List.of();
            }
            boolean constructors = name.equals("<init>");
            List<? extends Element> members = constructors ? type.getEnclosedElements() : elements.getAllMembers(type);
            List<List<TypeTerm>> found = new ArrayList<>();
            for (Element member : members) {
                if (!(member instanceof ExecutableElement method) || !member.getModifiers().contains(Modifier.PUBLIC)
                        || member.getModifiers().contains(Modifier.STATIC) || method.isVarArgs()
                        || method.getParameters().size() != arity
                        || (constructors ? member.getKind() != ElementKind.CONSTRUCTOR
                                : member.getKind() != ElementKind.METHOD || !member.getSimpleName().contentEquals(name))) {
                    continue;
                }
                ExecutableType seen = (ExecutableType) types.asMemberOf((DeclaredType) type.asType(), method);
                List<TypeTerm> parameters = functionParameters(seen.getParameterTypes().get(index), type, count);
                if (parameters != null) {
                    found.add(parameters);
                }
            }
            return found;
        } catch (RuntimeException e) {
            return List.of();
        } finally {
            release();
        }
    }

    private record FunctionType(ExecutableElement method, ExecutableType type) {}

    private DeclaredType plainFunctionType(TypeMirror functional) {
        DeclaredType declared = (DeclaredType) functional;
        TypeElement element = (TypeElement) declared.asElement();
        TypeMirror[] arguments = declared.getTypeArguments().stream().map(a -> a instanceof WildcardType wildcard
                ? wildcard.getSuperBound() != null ? wildcard.getSuperBound()
                        : wildcard.getExtendsBound() != null ? wildcard.getExtendsBound()
                        : elements.getTypeElement("java.lang.Object").asType()
                : a).toArray(TypeMirror[]::new);
        return types.getDeclaredType(element, arguments);
    }

    private void functionOwners(DeclaredType actual, TypeElement target, Set<Element> seen, List<DeclaredType> found) {
        if (actual.asElement().equals(target)) { found.add(actual); return; }
        if (!seen.add(actual.asElement())) { return; }
        for (TypeMirror parent : ClassfileTypes.directSupertypes(actual, types, preservingTypes)) {
            if (parent instanceof DeclaredType declared) {
                functionOwners(declared, target, new java.util.HashSet<>(seen), found);
            }
        }
    }

    /** The descriptor of the one abstract method, with wildcard arguments replaced by their bounds. */
    private FunctionType functionType(TypeMirror functional, int count) {
        if (!(functional instanceof DeclaredType declared) || !(declared.asElement() instanceof TypeElement element)
                || !element.getKind().isInterface()) {
            return null;
        }
        // `Predicate<? super T>` is the type of a lambda that takes a `T`.
        DeclaredType plain = plainFunctionType(declared);
        ExecutableElement function = null;
        for (Element member : elements.getAllMembers(element)) {
            if (member instanceof ExecutableElement method && method.getModifiers().contains(Modifier.ABSTRACT)
                    && !method.getModifiers().contains(Modifier.STATIC) && !overridesObject(method)) {
                if (function != null) {
                    return null;
                }
                function = method;
            }
        }
        if (function == null || function.getParameters().size() != count || !function.getTypeParameters().isEmpty()) {
            return null;
        }
        return new FunctionType(function, (ExecutableType) types.asMemberOf(plain, function));
    }

    /** The parameters of the one abstract method of a functional interface, or null when the type is not one that has count. */
    private List<TypeTerm> functionParameters(TypeMirror functional, TypeElement owner, int count) {
        FunctionType function = functionType(functional, count);
        return function == null ? null : function.type().getParameterTypes().stream()
                .map(t -> term(t, owner.getTypeParameters())).toList();
    }

    private List<Integer> readLambdaResultTypeParameters(String qualifiedName, String name, int arity,
                                                        int index, int count, int typeArguments) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null || index < 0 || index >= arity || typeArguments <= 0) { return List.of(); }
            List<Integer> found = new ArrayList<>();
            for (Element member : elements.getAllMembers(type)) {
                if (!(member instanceof ExecutableElement method) || method.getKind() != ElementKind.METHOD
                        || !method.getModifiers().contains(Modifier.PUBLIC) || method.isVarArgs()
                        || !method.getSimpleName().contentEquals(name) || method.getParameters().size() != arity
                        || method.getTypeParameters().size() != typeArguments) { continue; }
                // Only method variables are recovered, so receiver substitutions are deliberately unknown.
                FunctionType function = functionType(ClassfileTypes.parameter(method, index, types), count);
                if (function == null) { continue; }
                List<DeclaredType> views = new ArrayList<>();
                DeclaredType functional = plainFunctionType(ClassfileTypes.parameter(method, index, types));
                if (preservingTypes == null) {
                    // Keep the public-API fallback when compiler internals are not exported.
                    views.add(functional);
                } else {
                    functionOwners(functional, (TypeElement) function.method().getEnclosingElement(), new java.util.HashSet<>(), views);
                }
                int agreed = -2;
                for (DeclaredType view : views) {
                    TypeMirror result = ((ExecutableType) types.asMemberOf(view, function.method())).getReturnType();
                    TypeMirror declared = ClassfileTypes.returned(function.method(), types);
                    boolean nullable = annotated(function.method(), declared, Set.of("Nullable", "CheckForNull"))
                            || annotated(function.method(), result, Set.of("Nullable", "CheckForNull"));
                    int position = !nullable && result instanceof TypeVariable variable
                            ? method.getTypeParameters().indexOf(variable.asElement()) : -1;
                    if (position < 0 || agreed >= 0 && position != agreed) { agreed = -1; break; }
                    agreed = position;
                }
                found.add(agreed < 0 ? -1 : agreed);
            }
            return List.copyOf(found);
        } catch (RuntimeException e) {
            return List.of();
        } finally {
            release();
        }
    }

    /** `Comparator.equals(Object)` is abstract but not what a lambda implements. */
    private boolean overridesObject(ExecutableElement method) {
        TypeElement object = elements.getTypeElement("java.lang.Object");
        for (Element member : object.getEnclosedElements()) {
            if (member instanceof ExecutableElement own && own.getModifiers().contains(Modifier.PUBLIC)
                    && own.getSimpleName().equals(method.getSimpleName())
                    && own.getParameters().size() == method.getParameters().size()
                    && (own.getParameters().isEmpty() || types.isSameType(own.getParameters().get(0).asType(),
                            method.getParameters().get(0).asType()))) {
                return true;
            }
        }
        return false;
    }

    private TypeTerm term(TypeMirror type, List<? extends TypeParameterElement> variables) {
        if (type instanceof WildcardType wildcard) {
            TypeMirror bound = wildcard.getSuperBound() != null ? wildcard.getSuperBound() : wildcard.getExtendsBound();
            return bound == null ? TypeTerm.UNKNOWN : term(bound, variables);
        }
        if (type instanceof TypeVariable variable) {
            int position = variables.indexOf(variable.asElement());
            return position < 0 ? TypeTerm.UNKNOWN : new TypeTerm("", position, List.of());
        }
        if (type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement element) {
            return new TypeTerm(element.getQualifiedName().toString(), -1,
                    declared.getTypeArguments().stream().map(a -> term(a, variables)).toList());
        }
        return TypeTerm.UNKNOWN;
    }

    private TypeTerm readResultTerm(String qualifiedName, String name, int arity) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) {
                return TypeTerm.UNKNOWN;
            }
            TypeTerm found = null;
            for (Element member : elements.getAllMembers(type)) {
                if (!(member instanceof ExecutableElement method) || member.getKind() != ElementKind.METHOD
                        || !member.getModifiers().contains(Modifier.PUBLIC) || member.getModifiers().contains(Modifier.STATIC)
                        || !member.getSimpleName().contentEquals(name)) {
                    continue;
                }
                int count = method.getParameters().size();
                if (count != arity && !(method.isVarArgs() && arity >= count - 1)) {
                    continue;
                }
                ExecutableType seen = (ExecutableType) types.asMemberOf((DeclaredType) type.asType(), method);
                TypeTerm term = method.isVarArgs() ? TypeTerm.UNKNOWN : term(seen.getReturnType(), type.getTypeParameters());
                if (found != null && !found.equals(term)) {
                    return TypeTerm.UNKNOWN;
                }
                found = term;
            }
            return found == null ? TypeTerm.UNKNOWN : found;
        } catch (RuntimeException e) {
            return TypeTerm.UNKNOWN;
        } finally {
            release();
        }
    }

    private GenericResult readStaticResultTerm(String qualifiedName, String name, int arity) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) {
                return null;
            }
            ExecutableElement found = null;
            for (Element member : elements.getAllMembers(type)) {
                if (!(member instanceof ExecutableElement method) || member.getKind() != ElementKind.METHOD
                        || !member.getModifiers().containsAll(Set.of(Modifier.PUBLIC, Modifier.STATIC))
                        || !member.getSimpleName().contentEquals(name)) {
                    continue;
                }
                int count = method.getParameters().size();
                if (count != arity && !(method.isVarArgs() && arity >= count - 1)) {
                    continue;
                }
                if (found != null) {
                    return null;
                }
                found = method;
            }
            if (found == null || found.isVarArgs() || found.getTypeParameters().isEmpty()) {
                return null;
            }
            List<? extends TypeParameterElement> variables = found.getTypeParameters();
            return new GenericResult(term(found.getReturnType(), variables),
                    found.getParameters().stream().map(p -> term(p.asType(), variables)).toList(), variables.size());
        } catch (RuntimeException e) {
            return null;
        } finally {
            release();
        }
    }

    private String readFieldType(String qualifiedName, String name) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) { return null; }
            for (Element field : type.getEnclosedElements()) {
                if (field.getKind() == ElementKind.FIELD && field.getSimpleName().contentEquals(name)
                        && field.getModifiers().contains(Modifier.PUBLIC)) {
                    TypeMirror value = field.asType();
                    return value instanceof TypeVariable || value.getKind() == TypeKind.ERROR
                            ? null : erased(types.erasure(value));
                }
            }
            return null;
        } catch (RuntimeException e) {
            return null;
        } finally {
            release();
        }
    }

    private String readResult(String qualifiedName, String name, int arity) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) {
                return null;
            }
            String result = null;
            for (Element member : elements.getAllMembers(type)) {
                if (!(member instanceof ExecutableElement method) || member.getKind() != ElementKind.METHOD
                        || !member.getModifiers().contains(Modifier.PUBLIC) || !member.getSimpleName().contentEquals(name)) {
                    continue;
                }
                int count = method.getParameters().size();
                if (count != arity && !(method.isVarArgs() && arity >= count - 1)) {
                    continue;
                }
                TypeMirror returned = method.getReturnType();
                if (method.isVarArgs() || returned.getKind() == TypeKind.TYPEVAR) {
                    return null;
                }
                String found = returned.getKind().isPrimitive() || returned.getKind() == TypeKind.VOID
                        ? returned.toString() : erased(returned);
                if (result != null && !result.equals(found)) {
                    return null;
                }
                result = found;
            }
            return result;
        } catch (RuntimeException e) {
            return null;
        } finally {
            release();
        }
    }

    private String readValidated(String qualifiedName, String name, int arity) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) {
                return null;
            }
            String result = null;
            for (Element member : elements.getAllMembers(type)) {
                if (!(member instanceof ExecutableElement method) || member.getKind() != ElementKind.METHOD
                        || !member.getModifiers().containsAll(Set.of(Modifier.PUBLIC, Modifier.STATIC))
                        || !member.getSimpleName().contentEquals(name)) {
                    continue;
                }
                int count = method.getParameters().size();
                if (count != arity && !(method.isVarArgs() && arity >= count - 1)) {
                    continue;
                }
                String found = count == 0 ? null : validatedType(method);
                if (found == null || result != null && !result.equals(found)) {
                    return null;
                }
                result = found;
            }
            return result;
        } catch (RuntimeException e) {
            return null;
        } finally {
            release();
        }
    }

    private List<String> readAnnotations(String qualifiedName) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) {
                return List.of();
            }
            return type.getAnnotationMirrors().stream()
                    .map(m -> ((TypeElement) m.getAnnotationType().asElement()).getQualifiedName().toString()).toList();
        } catch (RuntimeException e) {
            return List.of();
        } finally {
            release();
        }
    }

    private List<String> readTargets(String qualifiedName) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null || type.getKind() != ElementKind.ANNOTATION_TYPE) {
                return null;
            }
            for (AnnotationMirror annotation : type.getAnnotationMirrors()) {
                TypeElement annotationType = (TypeElement) annotation.getAnnotationType().asElement();
                if (annotationType.getQualifiedName().contentEquals("java.lang.annotation.Target")) {
                    List<String> result = new ArrayList<>();
                    for (AnnotationValue value : annotation.getElementValues().values()) {
                        // `@Target(FIELD)` holds one constant, `@Target({FIELD, METHOD})` a list of them.
                        List<?> constants = value.getValue() instanceof List<?> list ? list : List.of(value);
                        for (Object constant : constants) {
                            if (((AnnotationValue) constant).getValue() instanceof VariableElement element) {
                                result.add(element.getSimpleName().toString());
                            }
                        }
                    }
                    return result;
                }
            }
            return DECLARATIONS;
        } catch (RuntimeException e) {
            return null;
        } finally {
            release();
        }
    }

    private List<String> readThrown(String qualifiedName, String name, int arity) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) {
                return null;
            }
            List<TypeMirror> common = null;
            for (Element member : elements.getAllMembers(type)) {
                if (!(member instanceof ExecutableElement method) || member.getKind() != ElementKind.METHOD
                        || !member.getSimpleName().contentEquals(name) || method.getParameters().size() != arity
                        || member.getModifiers().contains(Modifier.STATIC) || member.getModifiers().contains(Modifier.PRIVATE)
                        || member.getModifiers().contains(Modifier.FINAL)) {
                    continue;
                }
                List<TypeMirror> checked = method.getThrownTypes().stream()
                        .filter(t -> t.getKind() == TypeKind.DECLARED && isChecked(t)).map(t -> (TypeMirror) t).toList();
                // An override may only throw what each method it may override declares.
                common = common == null ? checked
                        : common.stream().filter(t -> checked.stream().anyMatch(c -> types.isSameType(c, t))).toList();
            }
            if (common == null) {
                return null;
            }
            List<String> result = new ArrayList<>();
            for (TypeMirror exception : common) {
                String found = erased(exception);
                boolean covered = common.stream().anyMatch(o -> !types.isSameType(o, exception) && types.isSubtype(exception, o));
                if (!covered && !result.contains(found)) {
                    result.add(found);
                }
            }
            return result;
        } catch (RuntimeException e) {
            return null;
        } finally {
            release();
        }
    }

    private List<OverridableMethod> readOverridable(String qualifiedName) {
        try {
            TypeElement type = typeNamed(qualifiedName);
            if (type == null) {
                return List.of();
            }
            List<OverridableMethod> result = new ArrayList<>();
            for (Element member : elements.getAllMembers(type)) {
                Set<Modifier> modifiers = member.getModifiers();
                if (member instanceof ExecutableElement method && member.getKind() == ElementKind.METHOD
                        && (modifiers.contains(Modifier.PUBLIC) || modifiers.contains(Modifier.PROTECTED))
                        && !modifiers.contains(Modifier.STATIC) && !modifiers.contains(Modifier.FINAL)
                        && member.getEnclosingElement() instanceof TypeElement owner
                        && !owner.getQualifiedName().contentEquals("java.lang.Object")) {
                    List<String> parameters = method.getParameters().stream().map(p -> erased(p.asType())).toList();
                    List<Boolean> variables = method.getParameters().stream().map(p -> p.asType() instanceof TypeVariable).toList();
                    List<List<String>> wildcards = method.getParameters().stream().map(p -> wildcards(p.asType())).toList();
                    result.add(new OverridableMethod(method.getSimpleName().toString(), parameters, variables,
                            erased(types.erasure(method.getReturnType())), wildcards));
                }
            }
            return result;
        } catch (RuntimeException e) {
            return List.of();
        } finally {
            release();
        }
    }

    private boolean isChecked(TypeMirror exception) {
        return !types.isSubtype(exception, elements.getTypeElement("java.lang.RuntimeException").asType())
                && !types.isSubtype(exception, elements.getTypeElement("java.lang.Error").asType());
    }

    /** The class a method returns when that is the type of its first parameter, "" for a type variable, or null. */
    private static String validatedType(ExecutableElement method) {
        VariableElement first = method.getParameters().get(0);
        TypeMirror taken = first.asType();
        TypeMirror returned = method.getReturnType();
        // In a null-marked scope a parameter without @Nullable does not take null.
        boolean takesNull = annotated(first, taken, Set.of("Nullable", "CheckForNull"))
                || !annotated(first, taken, Set.of("NonNull", "NotNull", "Nonnull")) && !PlatformValues.nullMarked(method);
        if (!takesNull || annotated(method, returned, Set.of("Nullable"))) {
            return null;
        }
        if (taken instanceof TypeVariable takenVariable && returned instanceof TypeVariable returnedVariable) {
            return takenVariable.asElement().equals(returnedVariable.asElement()) ? "" : null;
        }
        return taken instanceof DeclaredType takenType && returned instanceof DeclaredType returnedType
                && takenType.asElement().equals(returnedType.asElement())
                ? ((TypeElement) takenType.asElement()).getQualifiedName().toString() : null;
    }

    private static boolean annotated(Element element, TypeMirror type, Set<String> names) {
        return names.stream().anyMatch(n -> PlatformValues.hasAnnotation(element.getAnnotationMirrors(), n)
                || PlatformValues.hasAnnotation(type.getAnnotationMirrors(), n));
    }

    private TypeElement typeNamed(String qualifiedName) {
        if (elements == null) {
            open();
        }
        return elements.getTypeElement(qualifiedName);
    }

    private void release() {
        if (!keepOpen && keptOpen == 0) {
            try {
                close();
            } catch (IOException e) {
                // The answer is read; a jar that does not close again changes nothing for it.
            }
        }
    }

    private void open() {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        files = compiler.getStandardFileManager(null, Locale.ROOT, StandardCharsets.UTF_8);
        // Even with -proc:none, javac discovers plugins on the classpath unless given a processor path.
        // Analysis stops before generation, so that plugin loader can keep library jars locked on Windows.
        List<String> options = new ArrayList<>(List.of("-proc:none", "-processorpath", "",
                "-implicit:none", "-Xlint:none", "-classpath", join(classpath)));
        if (!sourcepath.isEmpty()) {
            options.addAll(List.of("-sourcepath", join(sourcepath)));
        }
        // Errors in the sources that are read only show where their own compilation reports them.
        JavacTask task = (JavacTask) compiler.getTask(null, files, diagnostic -> {}, options, null, List.of());
        elements = task.getElements();
        types = task.getTypes();
        preservingTypes = ClassfileTypes.preservingTypes(task);
    }

    /** The supertype with, where it is written with a type parameter of the class, the name of that parameter. */
    private static Supertype supertype(TypeMirror type) {
        DeclaredType declared = (DeclaredType) type;
        List<String> arguments = new ArrayList<>();
        for (TypeMirror argument : declared.getTypeArguments()) {
            arguments.add(argument instanceof TypeVariable variable ? variable.asElement().getSimpleName().toString() : "");
        }
        return new Supertype(((TypeElement) declared.asElement()).getQualifiedName().toString(), arguments);
    }

    /** The type arguments of a parameter as OverridableMethod gives its wildcards; empty when none is one. */
    private static List<String> wildcards(TypeMirror type) {
        if (!(type instanceof DeclaredType declared) || declared.getTypeArguments().stream().noneMatch(a -> a instanceof WildcardType)) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (TypeMirror argument : declared.getTypeArguments()) {
            if (!(argument instanceof WildcardType wildcard)) {
                result.add("");
            } else if (wildcard.getSuperBound() != null) {
                result.add(("super " + canonical(wildcard.getSuperBound())).strip());
            } else if (wildcard.getExtendsBound() == null) {
                result.add("?");
            } else {
                result.add(("extends " + canonical(wildcard.getExtendsBound())).strip());
            }
        }
        return result;
    }

    /** The type as Java source names it, `java.util.List<java.lang.String>`; empty when it has a type variable. */
    private static String canonical(TypeMirror type) {
        if (type instanceof ArrayType array) {
            String component = canonical(array.getComponentType());
            return component.isEmpty() ? "" : component + "[]";
        }
        if (type instanceof DeclaredType declared) {
            String raw = ((TypeElement) declared.asElement()).getQualifiedName().toString();
            List<String> arguments = declared.getTypeArguments().stream().map(JavacClasses::canonical).toList();
            return arguments.contains("") ? "" : arguments.isEmpty() ? raw : raw + "<" + String.join(", ", arguments) + ">";
        }
        if (type instanceof WildcardType wildcard) {
            if (wildcard.getSuperBound() != null) {
                String bound = canonical(wildcard.getSuperBound());
                return bound.isEmpty() ? "" : "? super " + bound;
            }
            String bound = wildcard.getExtendsBound() == null ? "?" : canonical(wildcard.getExtendsBound());
            return bound.equals("?") ? bound : bound.isEmpty() ? "" : "? extends " + bound;
        }
        return type.getKind().isPrimitive() ? type.toString() : "";
    }

    private static String erased(TypeMirror type) {
        if (type instanceof ArrayType array) {
            return erased(array.getComponentType()) + "[]";
        }
        if (type instanceof TypeVariable variable) {
            return variable.asElement().getSimpleName().toString();
        }
        if (type instanceof DeclaredType declared) {
            return ((TypeElement) declared.asElement()).getQualifiedName().toString();
        }
        return type.toString();
    }

    /** A type variable of the interface, not one of the method: a method's `R` takes no `Int`. */
    private static boolean ofInterface(TypeMirror type) {
        return type instanceof TypeVariable variable && variable.asElement() instanceof TypeParameterElement parameter
                && parameter.getGenericElement() instanceof TypeElement;
    }

    private static String join(List<Path> paths) {
        return paths.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator));
    }
}
