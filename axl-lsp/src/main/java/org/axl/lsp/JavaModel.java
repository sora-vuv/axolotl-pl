package org.axl.lsp;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import com.sun.tools.javac.api.JavacTaskImpl;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.ModuleElement;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.Parameterizable;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.TypeParameterElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardLocation;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.ast.TypeRef;
import org.axl.compiler.check.Implementations;
import org.axl.compiler.gen.Generator;
import org.axl.compiler.parse.AxolotlLexer;
import org.axl.javac.RuntimeClasspath;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;

/**
 * javac's view of a module: Java types from the classpath and the Java sources, and the types javac
 * infers for `val`s in the generated code. Errors in the code are ignored; attribution still runs.
 * A generated class is attributed when a question about its locals or overloaded calls first
 * needs it. A module has many classes, and each edit builds the model again.
 */
final class JavaModel {

    private static final Map<String, String> PRIMITIVES = Map.of(
            "Int", "java.lang.Integer", "Long", "java.lang.Long", "Boolean", "java.lang.Boolean", "Float", "java.lang.Float",
            "Double", "java.lang.Double");

    private static final Map<String, TypeKind> AXL_PRIMITIVES = Map.of("Int", TypeKind.INT, "Long", TypeKind.LONG,
            "Boolean", TypeKind.BOOLEAN, "Float", TypeKind.FLOAT, "Double", TypeKind.DOUBLE);

    private static final Map<String, String> AXL_NAMES = Map.of("int", "Int", "Integer", "Int", "long", "Long",
            "boolean", "Boolean", "float", "Float", "double", "Double");

    private static final class Source extends SimpleJavaFileObject {
        private final String text;

        Source(String path, String text) {
            super(URI.create("axl-generated:///" + path), Kind.SOURCE);
            this.text = text;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return text;
        }
    }

    private final JavacTaskImpl task;
    private final Elements elements;
    private final Types types;
    private final Trees trees;
    private final Map<String, CompilationUnitTree> generated = new LinkedHashMap<>();
    private final Map<String, GeneratedUnit> translations = new LinkedHashMap<>();
    private final StandardJavaFileManager files;
    private final List<String> sourcePackages = new ArrayList<>();
    private final Set<String> attributed = new HashSet<>();
    private final Map<String, List<Call>> calls = new HashMap<>();
    private Set<String> packages;

    private JavaModel(JavacTaskImpl task, StandardJavaFileManager files, Iterable<? extends CompilationUnitTree> units,
                      List<GeneratedUnit> generatedUnits) {
        this.task = task;
        this.files = files;
        this.elements = task.getElements();
        this.types = task.getTypes();
        this.trees = Trees.instance(task);
        for (CompilationUnitTree unit : units) {
            if (unit.getPackageName() != null) {
                sourcePackages.add(unit.getPackageName().toString());
            }
            for (GeneratedUnit g : generatedUnits) {
                if (unit.getSourceFile().toUri().getPath().endsWith("/" + g.javaPath())) {
                    generated.put(g.qualifiedName(), unit);
                    translations.put(g.qualifiedName(), g);
                }
            }
        }
    }

    /** stubs: the module's Java sources are read from them, so that only the generated code is attributed. */
    static JavaModel build(Module module, List<GeneratedUnit> generatedUnits, JavaStubs stubs) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        var ignored = new DiagnosticCollector<JavaFileObject>();
        StandardJavaFileManager files = compiler.getStandardFileManager(ignored, Locale.ROOT, StandardCharsets.UTF_8);
        List<JavaFileObject> sources = new ArrayList<>();
        generatedUnits.forEach(u -> sources.add(new Source(u.javaPath(), u.javaSource())));
        sources.addAll(stubs.of(JavaSources.of(module)));
        if (sources.isEmpty()) {
            // javac refuses to run without sources, and the classpath is still needed.
            sources.add(new Source("package-info.java", ""));
        }
        List<Path> classpath = new ArrayList<>(RuntimeClasspath.entries());
        classpath.addAll(module.classpath());
        List<String> options = new ArrayList<>(List.of("-proc:none", "-processorpath", "", "-classpath",
                classpath.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator))));
        options.addAll(module.javaSourcepathOptions());
        JavacTaskImpl task = (JavacTaskImpl) compiler.getTask(null, files, ignored, options, null, sources);
        Iterable<? extends CompilationUnitTree> units = task.parse();
        task.enter();
        return new JavaModel(task, files, units, generatedUnits);
    }

    /**
     * A type named in an .axl file: by import, declared in it, in the same package, in java.lang or axl.lang; or a dotted
     * name, a qualified class or a type of those with types nested in it, `Expr.Binary`.
     */
    TypeElement resolveType(SourceFile file, String name) {
        if (name.contains(".")) {
            return qualifiedType(file, name);
        }
        for (Import imp : file.imports()) {
            if (imp.kind() == Import.Kind.TYPE && imp.simpleName().equals(name)) {
                return elements.getTypeElement(imp.name());
            }
        }
        String pkg = file.packageName() == null ? "" : file.packageName();
        String fileClass = pkg.isEmpty() ? file.className() : pkg + "." + file.className();
        if (name.equals(file.className())) {
            // A file named like a type it declares is that type.
            return elements.getTypeElement(fileClass);
        }
        Decl declared = file.decls().stream().filter(d -> isType(d) && d.name().equals(name)).findFirst().orElse(null);
        if (declared != null) {
            // The other data classes, classes, enums and interfaces are nested in the class of their file; an
            // interface's private ones in the class beside it that holds them.
            boolean held = declared.isPrivate() && file.decls().stream()
                    .anyMatch(d -> d instanceof Decl.Interface && d.name().equals(file.className()));
            return elements.getTypeElement(fileClass + (held ? Generator.PRIVATE_TYPES : "") + "." + name);
        }
        for (String candidate : List.of(pkg.isEmpty() ? name : pkg + "." + name, "java.lang." + name, "axl.lang." + name)) {
            TypeElement type = elements.getTypeElement(candidate);
            if (type != null) {
                return type;
            }
        }
        return null;
    }

    private TypeElement qualifiedType(SourceFile file, String name) {
        TypeElement qualified = elements.getTypeElement(name);
        if (qualified != null) {
            return qualified;
        }
        String[] segments = name.split("\\.");
        TypeElement type = resolveType(file, segments[0]);
        for (int i = 1; type != null && i < segments.length; i++) {
            type = nestedIn(type, segments[i]);
        }
        return type;
    }

    /** A class declared in another, also one that is not public, or in the class that holds the private types of an interface. */
    private TypeElement nestedIn(TypeElement owner, String name) {
        TypeElement found = ElementFilter.typesIn(owner.getEnclosedElements()).stream()
                .filter(t -> t.getSimpleName().contentEquals(name)).findFirst().orElse(null);
        return found != null ? found : elements.getTypeElement(owner.getQualifiedName() + Generator.PRIVATE_TYPES + "." + name);
    }

    private static boolean isType(Decl decl) {
        return decl instanceof Decl.DataClass || decl instanceof Decl.Interface || decl instanceof Decl.ClassDecl
                || decl instanceof Decl.EnumDecl;
    }

    TypeElement resolveType(SourceFile file, TypeRef type) {
        String boxed = PRIMITIVES.get(type.name());
        return resolveType(file, boxed != null ? boxed : type.name());
    }

    /** A written type with its type arguments, such as `List<String>`; raw when they do not resolve. */
    TypeMirror typeOf(SourceFile file, TypeRef type) {
        TypeMirror variable = typeVariable(file, type);
        if (variable != null) {
            return variable;
        }
        TypeElement element = resolveType(file, type);
        if (element == null) {
            return null;
        }
        List<TypeMirror> arguments = type.args().stream().map(a -> typeOf(file, a)).toList();
        if (arguments.isEmpty() || arguments.contains(null) || arguments.size() != element.getTypeParameters().size()) {
            return types.erasure(element.asType());
        }
        return types.getDeclaredType(element, arguments.toArray(TypeMirror[]::new));
    }

    /**
     * The type variable of a type parameter named where a type is written, from the generated class or
     * method that declares it, so that a `T` value has the members of its bound; the erased bound, or
     * Object, while the generated code has no such declaration. Null for a name that is no type
     * parameter there.
     */
    private TypeMirror typeVariable(SourceFile file, TypeRef type) {
        TypeParameters.Owner owner = type.args().isEmpty() ? TypeParameters.ownerOf(file, type.pos(), type.name()) : null;
        if (owner == null) {
            return null;
        }
        Parameterizable declared = generatedOwner(file, owner);
        for (TypeParameterElement parameter : declared == null ? List.<TypeParameterElement>of() : declared.getTypeParameters()) {
            if (parameter.getSimpleName().contentEquals(type.name())) {
                return parameter.asType();
            }
        }
        Decl.TypeParam parameter = TypeParameters.named(TypeParameters.of(owner.declaring()), type.name());
        TypeElement bound = parameter.bound() == null ? null : resolveType(file, parameter.bound());
        TypeElement known = bound != null ? bound : elements.getTypeElement("java.lang.Object");
        return known == null ? null : types.erasure(known.asType());
    }

    /** The generated class of a type, or the generated method of a function or a method of a type. */
    private Parameterizable generatedOwner(SourceFile file, TypeParameters.Owner owner) {
        TypeElement type = resolveType(file, owner.decl() instanceof Decl.Function ? file.className() : owner.decl().name());
        Decl.Function function = owner.method() != null ? owner.method() : owner.decl() instanceof Decl.Function fn ? fn : null;
        if (type == null || function == null) {
            return type;
        }
        return ElementFilter.methodsIn(type.getEnclosedElements()).stream()
                .filter(m -> m.getSimpleName().contentEquals(function.name()) && m.getParameters().size() == function.params().size())
                .findFirst().orElse(null);
    }

    /**
     * The declaration javac sees for a local or lambda parameter in the generated method of a
     * function, or with function null, in the initializers of top-level values. Of several with the
     * name, the one generated from the declaration's line wins, and of several on that line, the one
     * in the same place among them, as for the `it`s of two lambdas. A `when` binding has a
     * generated name, the binding's name followed by `$e`.
     */
    private TreePath localPath(SourceFile file, String function, int paramCount, Symbols.Symbol local) {
        String qualified = file.packageName() == null || file.packageName().isEmpty()
                ? file.className() : file.packageName() + "." + file.className();
        CompilationUnitTree unit = generated.get(qualified);
        if (unit == null) {
            return null;
        }
        attribute(qualified, unit);
        GeneratedUnit translation = translations.get(qualified);
        boolean main = "main".equals(function) && paramCount == 0;
        boolean binding = local.origin() == Symbols.Origin.WHEN_BINDING;
        int axlLine = local.pos().line();
        int earlier = local.kind() == Symbols.Kind.PARAMETER ? Symbols.earlierOnItsLine(file, local) : 0;
        var scanner = new TreePathScanner<Void, Void>() {
            private boolean inFunction = function == null;
            private TreePath first;
            private final List<TreePath> onLine = new ArrayList<>();

            @Override
            public Void visitMethod(MethodTree method, Void unused) {
                inFunction = function != null && method.getName().contentEquals(function)
                        && (method.getParameters().size() == paramCount || main);
                super.visitMethod(method, unused);
                inFunction = function == null;
                return null;
            }

            @Override
            public Void visitVariable(VariableTree variable, Void unused) {
                String name = variable.getName().toString();
                if (inFunction && (binding ? name.startsWith(local.name() + "$e") : name.equals(local.name()))) {
                    TreePath path = new TreePath(getCurrentPath(), variable);
                    long start = trees.getSourcePositions().getStartPosition(unit, variable);
                    if (translation.lineMap().axlLine((int) unit.getLineMap().getLineNumber(start)) == axlLine) {
                        onLine.add(path);
                    }
                    if (first == null && !binding) {
                        first = path;
                    }
                }
                return super.visitVariable(variable, unused);
            }
        };
        scanner.scan(unit, null);
        return scanner.onLine.isEmpty() ? scanner.first : scanner.onLine.get(Math.min(earlier, scanner.onLine.size() - 1));
    }

    private void attribute(String qualified, CompilationUnitTree unit) {
        if (!attributed.add(qualified)) {
            return;
        }
        List<Element> classes = new ArrayList<>();
        for (Tree type : unit.getTypeDecls()) {
            Element element = trees.getElement(new TreePath(new TreePath(unit), type));
            if (element != null) {
                classes.add(element);
            }
        }
        task.analyze(classes);
    }

    /** The original declaration type javac gives a value, parameter or local; null if unknown. */
    TypeMirror typeOf(SourceFile file, Symbols.Symbol symbol) {
        if (symbol.kind() == Symbols.Kind.VALUE || symbol.kind() == Symbols.Kind.IMPORTED_VALUE) {
            String enclosing = Symbols.enclosingClass(file, symbol.pos());
            String ownerName = enclosing == null ? file.className() : enclosing;
            if (symbol.imported() != null) {
                String imported = symbol.imported().name();
                ownerName = imported.substring(0, imported.lastIndexOf('.'));
            }
            TypeElement owner = resolveType(file, ownerName);
            return owner == null ? null : memberType(owner.asType(), symbol.name(), null);
        }
        TreePath path = localPath(file, symbol);
        return path == null ? null : trees.getTypeMirror(path);
    }

    /** The visible Result case retains the original payload types, including their null annotations. */
    TypeMirror valueType(SourceFile file, Symbols.Symbol symbol) {
        if (!Symbols.resultCase(symbol)) {
            return symbol.type() == null ? typeOf(file, symbol) : typeOf(file, symbol.type());
        }
        TypeMirror original = typeOf(file, symbol);
        TypeMirror bound = original instanceof TypeVariable variable ? variable.getUpperBound() : original;
        TypeElement result = type("axl.lang.Result");
        DeclaredType parent = bound instanceof DeclaredType declared && result != null ? asSuper(declared, result) : null;
        if (parent == null) {
            // Ruling out Err on Object does not prove Ok.
            return symbol.origin() == Symbols.Origin.RESULT_COMPLEMENT ? original : typeOf(file, symbol.type());
        }
        TypeElement target = resolveType(file, symbol.type());
        return target == null || parent.getTypeArguments().size() != 2 ? original
                : types.getDeclaredType(target, parent.getTypeArguments().toArray(TypeMirror[]::new));
    }

    /** Whether a local without a written type holds the result of a method whose result may be null. */
    boolean isNullable(SourceFile file, Symbols.Symbol symbol) {
        TreePath path = localPath(file, symbol);
        if (path == null || !(path.getLeaf() instanceof VariableTree variable) || variable.getInitializer() == null) {
            return false;
        }
        Element called = trees.getElement(new TreePath(path, variable.getInitializer()));
        return called instanceof ExecutableElement method && isNullable(method.getReturnType());
    }

    private TreePath localPath(SourceFile file, Symbols.Symbol symbol) {
        if (!List.of(Symbols.Kind.PARAMETER, Symbols.Kind.LOCAL, Symbols.Kind.VARIABLE).contains(symbol.kind())) {
            return null;
        }
        Decl.Function fn = symbol.function();
        return fn == null ? localPath(file, null, 0, symbol) : localPath(file, fn.name(), fn.params().size(), symbol);
    }

    static boolean isNullable(TypeMirror type) {
        return type != null && type.getAnnotationMirrors().stream()
                .anyMatch(a -> a.getAnnotationType().asElement().getSimpleName().contentEquals("Nullable"));
    }

    /** The class of a type, of the bound of a type variable or wildcard; null for primitives. */
    static TypeElement elementOf(TypeMirror type) {
        return switch (type) {
            case DeclaredType declared -> (TypeElement) declared.asElement();
            case TypeVariable variable -> elementOf(variable.getUpperBound());
            case WildcardType wildcard -> elementOf(wildcard.getExtendsBound());
            case null, default -> null;
        };
    }

    /**
     * The fields, methods and nested classes of a type that code in a package can use, static or
     * instance ones: public ones, and those that are not private of a class of the same package.
     * Nested classes of supertypes and static members that the type's own ones of the same name
     * hide are left out, such as `Enum.EnumDesc` and `Enum.valueOf(Class, String)` for an enum.
     */
    List<Element> members(TypeElement type, boolean statics, String fromPackage) {
        List<? extends Element> all = elements.getAllMembers(type);
        Set<String> own = all.stream().filter(m -> m.getEnclosingElement().equals(type))
                .map(m -> m.getSimpleName().toString()).collect(Collectors.toSet());
        Map<String, Element> result = new LinkedHashMap<>();
        for (Element member : all) {
            boolean isStatic = member.getModifiers().contains(Modifier.STATIC);
            boolean inherited = !member.getEnclosingElement().equals(type);
            boolean usable = isAccessible(member, fromPackage)
                    && (member.getKind() == ElementKind.METHOD || member.getKind() == ElementKind.FIELD
                    || member.getKind() == ElementKind.ENUM_CONSTANT || member instanceof TypeElement && !inherited);
            boolean hidden = isStatic && inherited && own.contains(member.getSimpleName().toString());
            if (usable && !hidden && isStatic == statics) {
                result.putIfAbsent(signature(member), member);
            }
        }
        return new ArrayList<>(result.values());
    }

    private boolean isAccessible(Element member, String fromPackage) {
        Set<Modifier> modifiers = member.getModifiers();
        return modifiers.contains(Modifier.PUBLIC)
                || !modifiers.contains(Modifier.PRIVATE) && elements.getPackageOf(member).getQualifiedName().contentEquals(fromPackage);
    }

    /**
     * The type of a field (arguments null) or the result of the method that fits the arguments best,
     * with the receiver's type arguments filled in: `get` of a `List<String>` gives `String`.
     * arguments: see {@link Document#argumentTypes}.
     */
    TypeMirror memberType(TypeMirror receiver, String name, List<String> arguments) {
        return memberType(null, receiver, name, arguments);
    }

    /**
     * Like {@link #memberType(TypeMirror, String, List)}, and with the file whose names the
     * arguments' types are, a method's type variables are inferred from the arguments that are
     * their parameters: `List.of(p)` gives a `List<Person>`.
     */
    TypeMirror memberType(SourceFile file, TypeMirror receiver, String name, List<String> arguments) {
        return memberType(file, receiver, name, arguments, List.of());
    }

    TypeMirror memberType(SourceFile file, TypeMirror receiver, String name, List<String> arguments, List<TypeRef> written) {
        TypeElement type = elementOf(receiver);
        Element member = type == null ? null : member(file, type, name, arguments);
        if (member == null) {
            return null;
        }
        TypeMirror memberType = asMemberOf(receiver, member);
        if (member.getKind().isField()) {
            return memberType;
        }
        TypeMirror result = ((ExecutableType) memberType).getReturnType();
        return file == null ? result : inferred(file, (ExecutableElement) member, arguments, result, written);
    }

    /** A result type with the method's type variables that parameters have as their type replaced by the arguments' types. */
    private TypeMirror inferred(SourceFile file, ExecutableElement method, List<String> arguments, TypeMirror result, List<TypeRef> written) {
        Map<Element, TypeMirror> found = new HashMap<>();
        if (written.size() == method.getTypeParameters().size()) {
            for (int i = 0; i < written.size(); i++) {
                TypeMirror explicit = typeOf(file, written.get(i));
                if (explicit != null) { found.put(method.getTypeParameters().get(i), explicit); }
            }
        }
        for (int i = 0; i < arguments.size(); i++) {
            TypeMirror argument = arguments.get(i) == null ? null : typeOf(file, new TypeRef(new Pos(0, 0), arguments.get(i), List.of(), false, List.of()));
            if (argument != null) {
                unify(parameterAt(method, i), argument, method, found);
            }
        }
        return substitute(result, found);
    }

    /**
     * Finds the type arguments of a method that a parameter and the type of its argument tell: `T` for `T` and a `Person`,
     * `A` for `AssertProvider<A>` and a class that implements `AssertProvider<PersonAssert>`.
     */
    private void unify(TypeMirror parameter, TypeMirror argument, ExecutableElement method, Map<Element, TypeMirror> found) {
        if (parameter instanceof TypeVariable variable && method.getTypeParameters().contains(variable.asElement())) {
            found.putIfAbsent(variable.asElement(), argument);
        } else if (parameter instanceof DeclaredType declared && !declared.getTypeArguments().isEmpty() && argument instanceof DeclaredType given) {
            DeclaredType as = asSuper(given, (TypeElement) declared.asElement());
            if (as != null && as.getTypeArguments().size() == declared.getTypeArguments().size()) {
                for (int i = 0; i < as.getTypeArguments().size(); i++) {
                    unify(declared.getTypeArguments().get(i), as.getTypeArguments().get(i), method, found);
                }
            }
        } else if (parameter instanceof WildcardType wildcard && wildcard.getExtendsBound() != null) {
            unify(wildcard.getExtendsBound(), argument, method, found);
        } else if (parameter instanceof ArrayType array && argument instanceof ArrayType given) {
            unify(array.getComponentType(), given.getComponentType(), method, found);
        }
    }

    /** The supertype of a type that is a use of a class, with the type arguments it has there; null if it is none. */
    private DeclaredType asSuper(DeclaredType type, TypeElement target) {
        if (type.asElement().equals(target)) {
            return type;
        }
        for (TypeMirror parent : types.directSupertypes(type)) {
            DeclaredType found = parent instanceof DeclaredType declared ? asSuper(declared, target) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private TypeMirror substitute(TypeMirror type, Map<Element, TypeMirror> found) {
        if (type instanceof TypeVariable variable) {
            return found.getOrDefault(variable.asElement(), type);
        }
        if (!(type instanceof DeclaredType declared) || declared.getTypeArguments().isEmpty() || found.isEmpty()) {
            return type;
        }
        TypeMirror[] arguments = declared.getTypeArguments().stream().map(a -> substitute(a, found)).toArray(TypeMirror[]::new);
        return types.getDeclaredType((TypeElement) declared.asElement(), arguments);
    }

    /**
     * The field (arguments null) or of the methods with a name, declared or inherited, the one that
     * fits the arguments best; null if none. arguments: see {@link Document#argumentTypes}.
     */
    Element member(TypeElement type, String name, List<String> arguments) {
        return member(null, type, name, arguments);
    }

    /** Like {@link #member(TypeElement, String, List)}; file: the file whose names the arguments' types are, which lets a type fit a supertype. */
    Element member(SourceFile file, TypeElement type, String name, List<String> arguments) {
        List<ExecutableElement> best = new ArrayList<>();
        int bestScore = Integer.MIN_VALUE;
        for (Element member : elements.getAllMembers(type)) {
            if (!member.getSimpleName().contentEquals(name)) {
                continue;
            }
            if (arguments == null && member.getKind().isField()) {
                return member;
            }
            if (arguments != null && member instanceof ExecutableElement method && method.getKind() == ElementKind.METHOD
                    && takes(method, arguments.size())) {
                int score = fit(file, method, arguments);
                if (score > bestScore) {
                    best.clear();
                    bestScore = score;
                }
                if (score == bestScore) {
                    best.add(method);
                }
            }
        }
        return best.stream().reduce(null, (a, b) -> a == null || moreSpecific(b, a) && !moreSpecific(a, b) ? b : a);
    }

    /** Whether the parameters of a method all fit the parameters of another, as Java chooses among overloads that fit alike. */
    private boolean moreSpecific(ExecutableElement method, ExecutableElement other) {
        int count = Math.min(method.getParameters().size(), other.getParameters().size());
        for (int i = 0; i < count; i++) {
            if (!types.isSubtype(types.erasure(parameterAt(method, i)), types.erasure(parameterAt(other, i)))) {
                return false;
            }
        }
        return true;
    }

    /** Whether a method takes a number of arguments: as many as it has parameters, or for a varargs method all but the last. */
    static boolean takes(ExecutableElement method, int count) {
        return method.getParameters().size() == count || method.isVarArgs() && count >= method.getParameters().size() - 1;
    }

    /** The methods of a name that a type declares or inherits, other than private ones, each signature once. */
    List<ExecutableElement> methods(TypeElement type, String name) {
        return methods(type, name, false);
    }

    /** Count even hidden overloads here. Looking only at the .axl signatures could choose an inaccessible one. */
    boolean overloaded(TypeElement owner, String name) {
        return methods(owner, name, true).size() > 1;
    }

    /** PrivateAccess also allows a class's private methods in other types of the same file. */
    List<ExecutableElement> overloads(TypeElement owner, Document document, Token token) {
        SourceFile file = document.ast;
        Decl enclosing = Symbols.enclosingDecl(file, Document.start(token));
        if (!isType(enclosing)) {
            enclosing = file.decls().stream().filter(d -> isType(d) && d.name().equals(file.className())).findFirst().orElse(null);
        }
        TypeElement caller = enclosing == null ? null : resolveType(file, enclosing.name());
        boolean inside = owner.equals(caller) || caller != null && owner.getKind() != ElementKind.RECORD
                && elements.getOutermostTypeElement(owner).equals(elements.getOutermostTypeElement(caller));
        return methods(owner, token.getText(), inside);
    }

    private List<ExecutableElement> methods(TypeElement type, String name, boolean includePrivate) {
        Map<String, ExecutableElement> result = new LinkedHashMap<>();
        for (ExecutableElement method : ElementFilter.methodsIn(elements.getAllMembers(type))) {
            if (method.getSimpleName().contentEquals(name) && (includePrivate || !method.getModifiers().contains(Modifier.PRIVATE))) {
                result.putIfAbsent(signature(method), method);
            }
        }
        return new ArrayList<>(result.values());
    }

    /** Interface signatures and default methods are emitted separately, each group in source order. */
    static ExecutableElement declaredMethod(TypeElement owner, String name, List<Decl.Function> all, Decl.Function function) {
        return declaredMethod(owner, name, all, function, false);
    }

    static ExecutableElement declaredMethod(TypeElement owner, String name, List<Decl.Function> all, Decl.Function function,
                                            boolean topLevel) {
        int arity = function == null ? 0 : function.params().size();
        List<ExecutableElement> generated = ElementFilter.methodsIn(owner.getEnclosedElements()).stream()
                .filter(m -> m.getSimpleName().contentEquals(name) && m.getParameters().size() == arity
                        && m.getModifiers().contains(Modifier.STATIC) == topLevel).toList();
        List<Decl.Function> declared = all.stream().filter(m -> m.name().equals(name) && m.params().size() == arity)
                .sorted(Comparator.comparing(Implementations::hasBody)).toList();
        if (function == null) {
            // A field supplies the no-argument accessor unless the class writes its own method.
            return declared.isEmpty() && generated.size() == 1 ? generated.getFirst() : null;
        }
        return generated.size() == declared.size() ? generated.get(declared.indexOf(function)) : null;
    }

    // A method reference has no written argument list. Keep it separate from calls with no arguments.
    private static final int REFERENCE = -1;

    private record Call(String name, int arity, long end, ExecutableElement method) {}

    /** The overload javac chose, preserving the distinction between primitive and boxed parameters and arguments. */
    ExecutableElement calledMethod(Document document, Token token) {
        GeneratedUnit translation = document.javaUnit();
        CompilationUnitTree unit = translation == null ? null : generated.get(translation.qualifiedName());
        if (unit == null) {
            return null;
        }
        if (document.methodReference(token)) {
            return referencedMethod(document, token, translation, unit);
        }
        Document.Arguments arguments = document.arguments(token);
        if (arguments == null) {
            return null;
        }
        int arity = arguments.list().size();
        List<Call> matches = calls.computeIfAbsent(translation.qualifiedName(), key -> calls(key, unit)).stream()
                .filter(c -> c.name().equals(token.getText()) && c.arity() == arity
                        && translation.lineMap().axlLine((int) unit.getLineMap().getLineNumber(c.end() - 1)) == token.getLine())
                .toList();
        // Match repeated calls on one line by the order of their names, including nested calls and chains.
        int start = document.firstTokenFrom(new Pos(token.getLine(), 1));
        int end = document.firstTokenFrom(new Pos(token.getLine() + 1, 1));
        List<? extends Token> written = document.tokens.subList(start, end).stream()
                .filter(t -> t.getText().equals(token.getText()) && !document.methodReference(t))
                .filter(t -> document.previous(t) == null || document.previous(t).getType() != AxolotlLexer.FN)
                .filter(t -> document.callOpen(t) != null && document.arguments(t).list().size() == arity).toList();
        int index = written.indexOf(token);
        return index >= 0 && matches.size() == written.size() ? matches.get(index).method() : null;
    }

    /**
     * A reference can span lines at the receiver, its closing parenthesis or either side of ::.
     * Java can put all of them on the receiver's line. Match occurrences of the same name in source
     * order, using the line map to account for declarations emitted out of order.
     */
    private ExecutableElement referencedMethod(Document document, Token token, GeneratedUnit translation, CompilationUnitTree unit) {
        List<? extends Token> written = document.tokens.stream()
                .filter(t -> t.getText().equals(token.getText()) && document.methodReference(t)).toList();
        int index = written.indexOf(token);
        var candidates = calls.computeIfAbsent(translation.qualifiedName(), key -> calls(key, unit)).stream()
                .filter(c -> c.arity() == REFERENCE && c.name().equals(token.getText()))
                .sorted(Comparator.comparingInt(c -> translation.lineMap().axlLine((int) unit.getLineMap().getLineNumber(c.end() - 1))))
                .toList();
        if (index < 0 || candidates.size() != written.size()) {
            return null;
        }
        Call candidate = candidates.get(index);
        long generatedLine = unit.getLineMap().getLineNumber(candidate.end() - 1);
        int line = translation.lineMap().axlLine((int) generatedLine);
        // One source line may contain several declarations. The generator emits the file type first
        // and private holders last. Within a single Java expression the written order still applies.
        for (Call other : candidates) {
            long otherLine = unit.getLineMap().getLineNumber(other.end() - 1);
            if (otherLine != generatedLine && translation.lineMap().axlLine((int) otherLine) == line
                    && !java.util.Objects.equals(candidate.method(), other.method())) {
                return null;
            }
        }
        int first = index == 0 ? 1 : written.get(index - 1).getLine();
        return line >= first && line <= token.getLine() ? candidate.method() : null;
    }

    private List<Call> calls(String qualified, CompilationUnitTree unit) {
        attribute(qualified, unit);
        List<Call> result = new ArrayList<>();
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMemberReference(MemberReferenceTree reference, Void unused) {
                long end = trees.getSourcePositions().getEndPosition(unit, reference);
                if (reference.getMode() == MemberReferenceTree.ReferenceMode.INVOKE && end > 0) {
                    Element target = trees.getElement(getCurrentPath());
                    TypeMirror type = trees.getTypeMirror(getCurrentPath());
                    boolean known = type != null && type.getKind() != TypeKind.ERROR;
                    result.add(new Call(reference.getName().toString(), REFERENCE, end,
                            known && target instanceof ExecutableElement method ? method : null));
                }
                return super.visitMemberReference(reference, unused);
            }

            @Override
            public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
                String name = switch (call.getMethodSelect()) {
                    case IdentifierTree id -> id.getName().toString();
                    case MemberSelectTree access -> access.getIdentifier().toString();
                    default -> null;
                };
                long end = trees.getSourcePositions().getEndPosition(unit, call.getMethodSelect());
                if (name != null && end > 0) {
                    Element target = trees.getElement(getCurrentPath());
                    boolean known = call.getArguments().stream().map(a -> trees.getTypeMirror(new TreePath(getCurrentPath(), a)))
                            .allMatch(t -> t != null && t.getKind() != TypeKind.ERROR);
                    result.add(new Call(name, call.getArguments().size(), end,
                            known && target instanceof ExecutableElement method ? method : null));
                }
                return super.visitMethodInvocation(call, unused);
            }
        }.scan(unit, null);
        result.sort(Comparator.comparingLong(Call::end));
        return result;
    }

    /** javac substitutes the type arguments of generic supertypes, including indirectly implemented interfaces. */
    boolean overrides(ExecutableElement method, ExecutableElement required) {
        return method != null && required != null && elements.overrides(method, required, (TypeElement) method.getEnclosingElement());
    }

    /** The constructors of a class other than private ones. */
    List<ExecutableElement> constructors(TypeElement type) {
        return ElementFilter.constructorsIn(type.getEnclosedElements()).stream()
                .filter(c -> !c.getModifiers().contains(Modifier.PRIVATE)).toList();
    }

    /** The type that declares a field or method of a name that a type has and its subclasses see; null if none. */
    TypeElement declaring(TypeElement type, String name) {
        return elements.getAllMembers(type).stream().filter(m -> m.getSimpleName().contentEquals(name)
                        && (m.getKind() == ElementKind.METHOD || m.getKind().isField()) && !m.getModifiers().contains(Modifier.PRIVATE))
                .map(m -> (TypeElement) m.getEnclosingElement()).findFirst().orElse(null);
    }

    /** The next segment of the names of the packages below a package, such as `util` and `io` below `java`. */
    List<String> subpackages(String pkg) {
        String prefix = pkg.isEmpty() ? "" : pkg + ".";
        return packages().stream().filter(p -> p.startsWith(prefix) && p.length() > prefix.length())
                .map(p -> p.substring(prefix.length()).split("\\.")[0]).distinct().toList();
    }

    /** The classes of a package that code in a package can use. */
    List<TypeElement> classesOf(String pkg, String fromPackage) {
        PackageElement element = elements.getPackageElement(pkg);
        return element == null ? List.of()
                : ElementFilter.typesIn(element.getEnclosedElements()).stream().filter(t -> isAccessible(t, fromPackage)).toList();
    }

    /** The packages of the JDK, the classpath and the sources; found once, when an import is completed. */
    private Set<String> packages() {
        if (packages != null) {
            return packages;
        }
        packages = new TreeSet<>(sourcePackages);
        for (ModuleElement module : elements.getAllModuleElements()) {
            ElementFilter.packagesIn(module.getEnclosedElements()).forEach(p -> packages.add(p.getQualifiedName().toString()));
        }
        try {
            for (JavaFileObject file : files.list(StandardLocation.CLASS_PATH, "", Set.of(JavaFileObject.Kind.CLASS), true)) {
                String name = files.inferBinaryName(StandardLocation.CLASS_PATH, file);
                if (name != null && name.lastIndexOf('.') > 0) {
                    packages.add(name.substring(0, name.lastIndexOf('.')));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return packages;
    }

    /** The package of a class. */
    String packageOf(TypeElement type) {
        return elements.getPackageOf(type).getQualifiedName().toString();
    }

    /** The public classes of the packages of the Java sources and the generated code whose simple name starts with a prefix, ignoring case. */
    List<TypeElement> sourceClassesStarting(String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<TypeElement> result = new ArrayList<>();
        for (String pkg : new TreeSet<>(sourcePackages)) {
            PackageElement element = elements.getPackageElement(pkg);
            for (TypeElement type : element == null ? List.<TypeElement>of() : ElementFilter.typesIn(element.getEnclosedElements())) {
                String name = type.getSimpleName().toString();
                if (name.toLowerCase(Locale.ROOT).startsWith(lower) && !name.contains("$") && type.getModifiers().contains(Modifier.PUBLIC)) {
                    result.add(type);
                }
            }
        }
        return result;
    }

    /** A class by its canonical name, such as `app.Tool.Inner`; null if unknown. */
    TypeElement type(String qualifiedName) {
        return elements.getTypeElement(qualifiedName);
    }

    /**
     * Where the name of a class or member of a Java source of the module is declared; null for one
     * from the classpath or from an .axl file.
     */
    Location declaration(Element element) {
        TreePath path = element == null ? null : trees.getPath(element);
        if (path == null || generated.containsValue(path.getCompilationUnit())) {
            return null;
        }
        CompilationUnitTree unit = path.getCompilationUnit();
        try {
            String text = unit.getSourceFile().getCharContent(true).toString();
            long offset = nameOffset(text, unit, path.getLeaf(), element.getSimpleName().toString());
            Position position = new Position((int) unit.getLineMap().getLineNumber(offset) - 1,
                    (int) unit.getLineMap().getColumnNumber(offset) - 1);
            return new Location(unit.getSourceFile().toUri().toString(), new Range(position, position));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The name comes after the modifiers and annotations, and for a method after its result type. */
    private long nameOffset(String text, CompilationUnitTree unit, Tree declaration, String name) {
        ModifiersTree modifiers = switch (declaration) {
            case ClassTree c -> c.getModifiers();
            case MethodTree m -> m.getModifiers();
            case VariableTree v -> v.getModifiers();
            default -> null;
        };
        SourcePositions positions = trees.getSourcePositions();
        long from = Math.max(positions.getStartPosition(unit, declaration), modifiers == null ? -1 : positions.getEndPosition(unit, modifiers));
        Matcher m = Pattern.compile("\\b" + Pattern.quote(name) + "\\b").matcher(text);
        return from >= 0 && m.find((int) from) ? m.start() : Math.max(0, positions.getStartPosition(unit, declaration));
    }

    /** A public class declared in another, such as `State` in `Thread`; null if none. */
    TypeElement nestedType(TypeElement owner, String name) {
        if (owner == null) {
            return null;
        }
        return ElementFilter.typesIn(owner.getEnclosedElements()).stream()
                .filter(t -> t.getSimpleName().contentEquals(name) && t.getModifiers().contains(Modifier.PUBLIC))
                .findFirst().orElse(null);
    }

    /** The type of a member as the receiver has it: the method `get` of a `List<String>` returns a `String`. */
    TypeMirror asMember(TypeMirror receiver, Element member) {
        return asMemberOf(receiver, member);
    }

    private TypeMirror asMemberOf(TypeMirror receiver, Element member) {
        return receiver instanceof DeclaredType declared ? types.asMemberOf(declared, member) : member.asType();
    }

    /**
     * Higher for a better fit: arguments of the parameter's type count most, then those that Java passes to it, unknown ones
     * next, and the ones it does not take least.
     */
    private int fit(SourceFile file, ExecutableElement method, List<String> arguments) {
        int score = method.isVarArgs() && method.getParameters().size() != arguments.size() ? -1 : 0;
        for (int i = 0; i < arguments.size(); i++) {
            String argument = arguments.get(i);
            TypeMirror parameter = parameterAt(method, i);
            if (argument == null) {
                score += 1;
            } else if (argument.equals(axlName(parameter))) {
                score += 2;
            } else if (file != null) {
                int fits = fits(file, argument, parameter);
                score += fits == 0 ? -2 : fits;
            }
        }
        return score;
    }

    /** The type of the parameter that the argument at an index goes to; for the arguments of a varargs parameter its element type. */
    TypeMirror parameterAt(ExecutableElement method, int index) {
        List<? extends VariableElement> parameters = method.getParameters();
        int last = parameters.size() - 1;
        TypeMirror type = parameters.get(Math.min(index, last)).asType();
        return method.isVarArgs() && index >= last && type instanceof ArrayType array ? array.getComponentType() : type;
    }

    /** Whether an argument of an Axolotl type name fits a parameter's type, as in a Java call; false when the name is not known. */
    boolean accepts(SourceFile file, String argument, TypeMirror parameter) {
        return fits(file, argument, parameter) > 0;
    }

    /**
     * How an argument of an Axolotl type name fits a parameter's type: 2 for a type that Java passes as it is, by subtyping or
     * widening, 1 for one that needs boxing or unboxing, 0 for one that does not fit or whose name is not known.
     */
    int fits(SourceFile file, String argument, TypeMirror parameter) {
        TypeMirror boxed = typeOf(file, new TypeRef(new Pos(0, 0), argument, List.of(), false, List.of()));
        if (boxed == null) {
            return 0;
        }
        TypeKind primitive = AXL_PRIMITIVES.get(argument);
        TypeMirror written = primitive == null ? boxed : types.getPrimitiveType(primitive);
        TypeMirror erased = types.erasure(parameter);
        if (types.isAssignable(types.erasure(written), erased)) {
            return written.getKind().isPrimitive() == parameter.getKind().isPrimitive() ? 2 : 1;
        }
        return types.isAssignable(types.erasure(boxed), erased) ? 1 : 0;
    }

    static String signature(Element member) {
        if (member instanceof ExecutableElement method) {
            return method.getSimpleName() + method.getParameters().stream()
                    .map(p -> simple(p.asType().toString()) + " " + p.getSimpleName())
                    .collect(Collectors.joining(", ", "(", ")"));
        }
        return member.getSimpleName().toString();
    }

    /** The type of a field or the result of a method as Axolotl writes it, `String?` for one that may be null. */
    static String typeOf(Element member) {
        return display(member instanceof ExecutableElement method ? method.getReturnType() : member.asType());
    }

    /** The name Axolotl writes a type with, without type arguments: `Int` for `int` and `Integer`; null if unknown. */
    static String axlName(TypeMirror type) {
        if (type == null || type.getKind() == TypeKind.ERROR) {
            return null;
        }
        String name = type instanceof DeclaredType declared ? declared.asElement().getSimpleName().toString()
                : type.toString();
        return AXL_NAMES.getOrDefault(name, name);
    }

    /**
     * A type as Axolotl writes it, for hovers: `Int` for `int` and `Integer`, nested classes by their
     * simple name, `?` after a type that may be null; a single `?` when it is unknown.
     */
    static String display(TypeMirror type) {
        if (type == null || type.getKind() == TypeKind.ERROR) {
            return "?";
        }
        String text = switch (type) {
            case DeclaredType declared -> {
                String name = declared.asElement().getSimpleName().toString();
                String arguments = declared.getTypeArguments().isEmpty() ? ""
                        : declared.getTypeArguments().stream().map(JavaModel::display).collect(Collectors.joining(", ", "<", ">"));
                yield AXL_NAMES.getOrDefault(name, name) + arguments;
            }
            case ArrayType array -> display(array.getComponentType()) + "[]";
            case WildcardType wildcard -> wildcard.getExtendsBound() != null ? display(wildcard.getExtendsBound()) : "?";
            default -> AXL_NAMES.getOrDefault(type.toString(), simple(type.toString()));
        };
        return isNullable(type) && !text.endsWith("?") ? text + "?" : text;
    }

    static String simple(String type) {
        return type.replace("java.lang.", "");
    }
}
