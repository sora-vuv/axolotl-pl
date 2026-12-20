package org.axl.javac;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.util.Elements;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.axl.compiler.JavaTypes;

/** Reads the types javac gives the locals of a probe method, with a classpath and Java sources. */
public final class JavacTypes implements JavaTypes {

    private final List<Path> classpath;
    private final List<Path> sourcepath;
    private final boolean strictNull;
    private final List<String> trusted;

    public JavacTypes(List<Path> classpath, List<Path> sourcepath) {
        this(classpath, sourcepath, false);
    }

    /** strictNull: values from Java code without nullness annotations are typed nullable. */
    public JavacTypes(List<Path> classpath, List<Path> sourcepath, boolean strictNull) {
        this(classpath, sourcepath, strictNull, List.of());
    }

    /** trusted: the packages, classes and members strict null mode trusts as if they were annotated non-null. */
    public JavacTypes(List<Path> classpath, List<Path> sourcepath, boolean strictNull, List<String> trusted) {
        this.strictNull = strictNull;
        this.trusted = List.copyOf(trusted);
        this.classpath = new ArrayList<>(RuntimeClasspath.entries());
        this.classpath.addAll(classpath);
        this.sourcepath = sourcepath.stream().filter(Files::isDirectory).toList();
    }

    @Override
    public Map<String, String> localTypes(String qualifiedClassName, String javaSource) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        var errors = new DiagnosticCollector<JavaFileObject>();
        try (var files = compiler.getStandardFileManager(errors, Locale.ROOT, StandardCharsets.UTF_8)) {
            return localTypes(compiler, files, errors, qualifiedClassName, javaSource);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Map<String, String> localTypes(JavaCompiler compiler, StandardJavaFileManager files,
                                           DiagnosticCollector<JavaFileObject> errors, String qualifiedClassName,
                                           String javaSource) {
        List<String> options = new ArrayList<>(List.of("-proc:none", "-processorpath", "", "-implicit:none", "-XDaddTypeAnnotationsToSymbol=true",
                "-classpath", join(classpath)));
        if (!sourcepath.isEmpty()) {
            options.addAll(List.of("-sourcepath", join(sourcepath)));
        }
        JavaFileObject source = source(qualifiedClassName, withoutOtherBodies(compiler, files, qualifiedClassName, javaSource));
        JavacTask task = (JavacTask) compiler.getTask(null, files, errors, options, null, List.of(source));
        String[] lines = javaSource.split("\n", -1);
        try {
            Iterable<? extends CompilationUnitTree> units = task.parse();
            task.analyze();
            Map<String, String> types = new LinkedHashMap<>();
            Trees trees = Trees.instance(task);
            Elements elements = task.getElements();
            for (CompilationUnitTree unit : units) {
                new TreePathScanner<Void, Void>() {
                    private boolean inProbe;
                    // `Name.` for the probe method `$infer$Name` of a class, whose locals are its properties.
                    private String prefix = "";
                    // Probe locals typed nullable: javac drops the annotation from the type of a `var`.
                    private final Set<Element> nullableLocals = new HashSet<>();

                    @Override
                    public Void visitMethod(MethodTree method, Void unused) {
                        String name = method.getName().toString();
                        inProbe = name.equals(PROBE_METHOD) || name.startsWith(PROBE_METHOD + "$");
                        prefix = name.startsWith(PROBE_METHOD + "$") ? name.substring(PROBE_METHOD.length() + 1) + "." : "";
                        super.visitMethod(method, unused);
                        inProbe = false;
                        return null;
                    }

                    @Override
                    public Void visitVariable(VariableTree variable, Void unused) {
                        if (inProbe) {
                            TreePath path = new TreePath(getCurrentPath(), variable);
                            String type = text(trees.getTypeMirror(path));
                            if (type != null) {
                                boolean nullable = variable.getInitializer() != null && isNullable(trees, elements,
                                        new TreePath(path, variable.getInitializer()), nullableLocals);
                                if (nullable) {
                                    nullableLocals.add(trees.getElement(path));
                                }
                                String unannotated = nullable
                                        ? unannotatedMember(trees, elements, new TreePath(path, variable.getInitializer())) : null;
                                types.put(prefix + variable.getName(), unannotated != null
                                        ? UNANNOTATED + unannotated + ":" + Messages.axlType(type) + ":" + NULLABLE + type
                                        : nullable ? NULLABLE + type : type);
                            } else if (variable.getInitializer() != null) {
                                String reason = reason(trees, unit, variable.getInitializer(), errors, lines);
                                if (reason != null) {
                                    types.put(prefix + variable.getName(), ERROR + reason);
                                }
                            }
                        }
                        return null;
                    }
                }.scan(unit, null);
            }
            return types;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JavaFileObject source(String qualifiedClassName, String javaSource) {
        return new SimpleJavaFileObject(URI.create("string:///" + qualifiedClassName.replace('.', '/') + ".java"),
                JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return javaSource;
            }
        };
    }

    /**
     * The source with the bodies of the methods other than the probe methods and constructors left out, on the same
     * lines. The types of the probe locals follow from the declarations alone, and javac took most of its time with
     * the rest, such as the lambdas of tests that call overloaded methods like AssertJ's `assertThat`.
     */
    private static String withoutOtherBodies(JavaCompiler compiler, StandardJavaFileManager files, String qualifiedClassName,
                                             String javaSource) {
        JavacTask task = (JavacTask) compiler.getTask(null, files, diagnostic -> {}, List.of("-proc:none"), null,
                List.of(source(qualifiedClassName, javaSource)));
        List<long[]> bodies = new ArrayList<>();
        try {
            Trees trees = Trees.instance(task);
            for (CompilationUnitTree unit : task.parse()) {
                new TreePathScanner<Void, Void>() {
                    @Override
                    public Void visitMethod(MethodTree method, Void unused) {
                        String name = method.getName().toString();
                        if (method.getBody() == null || name.equals("<init>") || name.equals(PROBE_METHOD)
                                || name.startsWith(PROBE_METHOD + "$")) {
                            return super.visitMethod(method, unused);
                        }
                        long start = trees.getSourcePositions().getStartPosition(unit, method.getBody());
                        long end = trees.getSourcePositions().getEndPosition(unit, method.getBody());
                        if (start >= 0 && end > start) {
                            bodies.add(new long[] {start, end});
                        }
                        // The classes declared in the body go with it.
                        return null;
                    }
                }.scan(unit, null);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        StringBuilder result = new StringBuilder();
        int at = 0;
        for (long[] body : bodies) {
            result.append(javaSource, at, (int) body[0]).append("{ throw null;");
            javaSource.substring((int) body[0], (int) body[1]).chars().filter(c -> c == '\n').forEach(c -> result.append('\n'));
            result.append('}');
            at = (int) body[1];
        }
        return result.append(javaSource, at, javaSource.length()).toString();
    }

    /** The first error javac reports inside an initializer, in Axolotl terms. */
    private static String reason(Trees trees, CompilationUnitTree unit, ExpressionTree init,
                                 DiagnosticCollector<JavaFileObject> errors, String[] lines) {
        long start = trees.getSourcePositions().getStartPosition(unit, init);
        long end = trees.getSourcePositions().getEndPosition(unit, init);
        for (Diagnostic<? extends JavaFileObject> d : errors.getDiagnostics()) {
            if (d.getKind() == Diagnostic.Kind.ERROR && d.getPosition() >= start && d.getPosition() <= end) {
                String message = DiagnosticTranslator.oneLine(d.getMessage(Locale.ROOT));
                int line = (int) d.getLineNumber();
                return line + ":" + nameAt(lines[line - 1], (int) d.getColumnNumber() - 1) + ":"
                        + Messages.translate(message, lines, line).message();
            }
        }
        return null;
    }

    /** The name at or right after the index, or before it when javac points at a call's parenthesis. */
    private static String nameAt(String line, int index) {
        int at = Math.max(0, Math.min(index, line.length()));
        if (at < line.length() && line.charAt(at) == '(') {
            int end = at;
            while (at > 0 && Character.isJavaIdentifierPart(line.charAt(at - 1))) {
                at--;
            }
            return line.substring(at, end);
        }
        if (at < line.length() && Character.isLetterOrDigit(line.charAt(at)) && !Character.isJavaIdentifierStart(line.charAt(at))) {
            // A number literal.
            int end = at;
            while (end < line.length() && Character.isLetterOrDigit(line.charAt(end))) {
                end++;
            }
            return line.substring(at, end);
        }
        while (at < line.length() && !Character.isJavaIdentifierStart(line.charAt(at))) {
            at++;
        }
        int end = at;
        while (end < line.length() && Character.isJavaIdentifierPart(line.charAt(end))) {
            end++;
        }
        // `new StringBuilder(...)` is `StringBuilder(...)` in Axolotl.
        return line.substring(at, end).equals("new") ? nameAt(line, end) : line.substring(at, end);
    }

    /**
     * Whether an initializer may be null as far as its declarations say. javac drops type-use
     * annotations from inferred types, so this reads the declarations instead.
     */
    private boolean isNullable(Trees trees, Elements elements, TreePath path, Set<Element> nullableLocals) {
        ExpressionTree expression = (ExpressionTree) path.getLeaf();
        return switch (expression) {
            case ParenthesizedTree p -> isNullable(trees, elements, new TreePath(path, p.getExpression()), nullableLocals);
            case ConditionalExpressionTree c -> isNullable(trees, elements, new TreePath(path, c.getTrueExpression()), nullableLocals)
                    || isNullable(trees, elements, new TreePath(path, c.getFalseExpression()), nullableLocals);
            case LiteralTree l -> l.getKind() == Tree.Kind.NULL_LITERAL;
            case MethodInvocationTree call -> isNullableCall(trees, elements, path, call, nullableLocals) || hasNullableType(trees, path);
            case IdentifierTree i -> declaredNullable(elements, trees.getElement(path)) || hasNullableType(trees, path)
                    || nullableLocals.contains(trees.getElement(path));
            case MemberSelectTree m -> declaredNullable(elements, trees.getElement(path)) || hasNullableType(trees, path);
            default -> false;
        };
    }

    /**
     * The name of the method or field of Java code without nullness annotations whose value the initializer is, when
     * only strict null mode makes it nullable; null otherwise.
     */
    private String unannotatedMember(Trees trees, Elements elements, TreePath path) {
        ExpressionTree expression = (ExpressionTree) path.getLeaf();
        if (expression instanceof ParenthesizedTree p) {
            return unannotatedMember(trees, elements, new TreePath(path, p.getExpression()));
        }
        if (!(expression instanceof MethodInvocationTree || expression instanceof MemberSelectTree) || hasNullableType(trees, path)) {
            return null;
        }
        Element element = trees.getElement(path);
        if (expression instanceof MethodInvocationTree call && element instanceof ExecutableElement method
                && PlatformValues.returnsDefault(method) && !call.getArguments().isEmpty()) {
            return unannotatedMember(trees, elements, new TreePath(path, call.getArguments().getLast()));
        }
        if (element == null || !strictNull || !PlatformValues.isPlatform(element, trusted, elements)) {
            return null;
        }
        TypeMirror type = element instanceof ExecutableElement method ? method.getReturnType() : element.asType();
        boolean declared = PlatformValues.isNullable(element, type)
                || element instanceof ExecutableElement method && PlatformValues.returnsNullByContract(method);
        return declared ? null : element.getSimpleName().toString();
    }

    /** `xs.get(0)` on a `List<String?>`: the type argument's annotation reaches the result. */
    private static boolean hasNullableType(Trees trees, TreePath path) {
        TypeMirror type = trees.getTypeMirror(path);
        return type != null && PlatformValues.hasAnnotation(type.getAnnotationMirrors(), "Nullable");
    }

    private boolean isNullableCall(Trees trees, Elements elements, TreePath path, MethodInvocationTree call, Set<Element> nullableLocals) {
        Element method = trees.getElement(path);
        if (method == null) {
            return false;
        }
        String name = method.getSimpleName().toString();
        String owner = method.getEnclosingElement().toString();
        // `a ?: b` is Nulls.or(a, () -> b): null only when the fallback may be.
        if (owner.equals("axl.lang.Nulls") && name.equals("or") && call.getArguments().size() == 2
                && call.getArguments().get(1) instanceof LambdaExpressionTree lambda
                && lambda.getBody() instanceof ExpressionTree body) {
            return isNullable(trees, elements, new TreePath(new TreePath(path, lambda), body), nullableLocals);
        }
        // `getProperty("k", "d")` gives the default when the property is missing.
        if (strictNull && method instanceof ExecutableElement executable && PlatformValues.returnsDefault(executable)
                && !call.getArguments().isEmpty() && !PlatformValues.isNullable(method, executable.getReturnType())) {
            return isNullable(trees, elements, new TreePath(path, call.getArguments().getLast()), nullableLocals);
        }
        if (method instanceof ExecutableElement executable && returnsWrittenTypeArgument(trees, path, call, executable)) {
            return PlatformValues.isNullable(method, executable.getReturnType()) || PlatformValues.returnsNullByContract(executable);
        }
        return declaredNullable(elements, method);
    }

    /**
     * `Map.entry("k", 1).getKey()`: a JDK class gives back what went in, so a method that returns a type variable of its
     * class is as nullable as the type argument the receiver's type writes there, as NullChecker takes it. A wildcard or
     * a raw type says nothing.
     */
    private static boolean returnsWrittenTypeArgument(Trees trees, TreePath path, MethodInvocationTree call, ExecutableElement method) {
        if (!(method.getReturnType() instanceof TypeVariable variable) || !(method.getEnclosingElement() instanceof TypeElement owner)
                || !variable.asElement().getEnclosingElement().equals(owner) || !PlatformValues.isJdk(owner)
                || !(call.getMethodSelect() instanceof MemberSelectTree select)) {
            return false;
        }
        TreePath receiver = new TreePath(new TreePath(path, select), select.getExpression());
        Element named = trees.getElement(receiver);
        if (named != null && (named.getKind().isClass() || named.getKind().isInterface())) {
            return false;
        }
        boolean raw = trees.getTypeMirror(receiver) instanceof DeclaredType declared && declared.getTypeArguments().isEmpty()
                && !((TypeElement) declared.asElement()).getTypeParameters().isEmpty();
        TypeMirror result = trees.getTypeMirror(path);
        return !raw && result != null && (result.getKind() == TypeKind.DECLARED
                || result.getKind() == TypeKind.TYPEVAR && !result.toString().startsWith("capture#"));
    }

    private boolean declaredNullable(Elements elements, Element element) {
        if (element == null) {
            return false;
        }
        TypeMirror type = element instanceof ExecutableElement method ? method.getReturnType() : element.asType();
        return PlatformValues.isNullable(element, type) || strictNull && PlatformValues.isPlatform(element, trusted, elements)
                || element instanceof ExecutableElement method && PlatformValues.returnsNullByContract(method);
    }

    /** Java source text for a type, or null when it has no such text (errors, captures, intersections). */
    static String text(TypeMirror type) {
        if (type == null || type.getKind() == TypeKind.ERROR || type.getKind() == TypeKind.INTERSECTION) {
            return null;
        }
        String text = type.toString();
        if (text.contains("capture#") || text.contains("<any>") || text.contains("&")) {
            return null;
        }
        return text.replace("@org.jspecify.annotations.", "@").replaceAll("\\bjava\\.lang\\.(?=[@A-Z])", "")
                .replace(",", ", ");
    }

    private static String join(List<Path> paths) {
        return paths.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator));
    }
}
