package org.axl.javac;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.CompoundAssignmentTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.LabelSites;
import org.axl.compiler.LargeStack;
import org.axl.compiler.Translator;

/**
 * What the translator leaves to javac in the Java it writes, javac being the one that knows the types:
 * <ul>
 * <li>`p.name` reads a data class field or an interface `val`, which Java reads through the accessor `p.name()`. Where the
 * translator does not know the type of `p`, such as a lambda parameter or a local set from a generic Java method, it writes
 * `p.name`, and the parentheses are added where javac finds a record with a component of that name, or an interface of the
 * build with such a method.</li>
 * <li>A function or method that the code of its package only refers to, as `app.get("/x", controller::show)` does where
 * Javalin's `Handler` is expected, declares the checked exceptions that its body throws and every interface it is referred
 * to as allows, as the Java method would. javac then checks each reference, and a call from another package handles them.</li>
 * </ul>
 * Only the files with such reads or functions are analyzed.
 */
final class Completions {

    private static final Pattern UNREPORTED = Pattern.compile("^unreported exception ([\\w.$]+); must be caught or declared to be thrown");

    private Completions() {}

    /** Completes the units of the results and their .java files in outputDir. */
    static void add(List<Translation.Input> inputs, List<Translator.Result> results,
                    List<Path> classpath, List<Path> sourcepath, Path outputDir, List<Path> labelRoots) throws IOException {
        analyze(inputs, results, classpath, sourcepath, outputDir, false);
        // The types of completed record accessors can change overload resolution.
        List<Path> labelSources = new ArrayList<>(sourcepath);
        labelSources.addAll(labelRoots);
        analyze(inputs, results, classpath, labelSources, outputDir, true);
    }

    private static void analyze(List<Translation.Input> inputs, List<Translator.Result> results, List<Path> classpath,
                                List<Path> sourcepath, Path outputDir, boolean labels) throws IOException {
        Map<Path, Integer> files = new HashMap<>();
        for (int i = 0; i < results.size(); i++) {
            GeneratedUnit unit = results.get(i).unit();
            if (unit != null && !results.get(i).draft() && (labels ? !LabelSites.of(unit).isEmpty()
                    : !unit.accessorReads().isEmpty() || !unit.referred().isEmpty())) {
                files.put(outputDir.resolve(unit.javaPath()).toAbsolutePath().normalize(), i);
            }
        }
        if (files.isEmpty()) {
            return;
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        var errors = new DiagnosticCollector<JavaFileObject>();
        try (var fileManager = compiler.getStandardFileManager(errors, Locale.ROOT, StandardCharsets.UTF_8)) {
            List<Path> entries = new ArrayList<>(RuntimeClasspath.entries());
            entries.addAll(classpath);
            // The bodies are checked for what they throw also where another file has errors.
            List<String> options = new ArrayList<>(List.of("-proc:none", "-processorpath", "", "-implicit:none", "--should-stop=ifError=FLOW",
                    "-classpath", join(entries)));
            options.addAll(List.of("-sourcepath", join(sourcepath)));
            if (labels) {
                options.addAll(List.of("-Xprefer:source", "-Xmaxerrs", "0"));
            }
            var sources = fileManager.getJavaFileObjectsFromPaths(files.keySet());
            JavacTask task = (JavacTask) compiler.getTask(null, fileManager, errors, options, null, sources);
            Iterable<? extends CompilationUnitTree> units = task.parse();
            // javac recurses once per nesting level; code too deep for it is left as it is.
            boolean analyzed = LargeStack.call(() -> {
                try {
                    task.analyze();
                    return true;
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }, () -> false);
            if (!analyzed) {
                return;
            }
            Trees trees = Trees.instance(task);
            List<GeneratedUnit> rejected = new ArrayList<>();
            for (CompilationUnitTree tree : units) {
                Integer index = files.get(Path.of(tree.getSourceFile().toUri()).toAbsolutePath().normalize());
                if (index == null) {
                    continue;
                }
                Translator.Result result = results.get(index);
                GeneratedUnit unit = result.unit();
                if (labels) {
                    var diagnostics = new ArrayList<>(result.diagnostics());
                    var display = inputs.get(index).displayPath();
                    var failures = errors.getDiagnostics().stream()
                            .filter(d -> d.getKind() == Diagnostic.Kind.ERROR && tree.getSourceFile().equals(d.getSource()))
                            .map(Diagnostic::getPosition).collect(Collectors.toCollection(java.util.TreeSet::new));
                    var check = new ArgumentLabels(trees, tree, LabelSites.of(unit), display, diagnostics, failures);
                    LargeStack.call(() -> check.scan(tree, null), () -> null);
                    if (diagnostics.size() > result.diagnostics().size()) {
                        diagnostics.sort(Comparator.comparingInt(org.axl.compiler.AxlDiagnostic::line)
                                .thenComparingInt(org.axl.compiler.AxlDiagnostic::column));
                        rejected.add(unit);
                        results.set(index, new Translator.Result(null, diagnostics, false));
                    }
                    continue;
                }
                // What to insert, by position.
                TreeMap<Long, String> inserts = new TreeMap<>();
                accessorEnds(trees, task.getElements(), tree, unit.accessorReads()).forEach(end -> inserts.put(end, "()"));
                inserts.putAll(throwsClauses(task, trees, tree, unit.referred(), unreported(errors, tree.getSourceFile().toUri())));
                if (inserts.isEmpty()) {
                    continue;
                }
                StringBuilder java = new StringBuilder(unit.javaSource());
                for (var insert : inserts.descendingMap().entrySet()) {
                    java.insert((int) (long) insert.getKey(), insert.getValue());
                }
                GeneratedUnit completed = LabelSites.complete(unit, java.toString(), inserts);
                completed.writeTo(outputDir);
                results.set(index, new Translator.Result(completed, result.diagnostics(), result.draft()));
            }
            // Other units can still need a rejected file's source and line map until the last check.
            for (var unit : rejected) {
                Files.deleteIfExists(outputDir.resolve(unit.javaPath()));
                Files.deleteIfExists(outputDir.resolve(unit.mapPath()));
            }
        }
    }

    /** Where the reads of record components end in the file: `x.name` of a record with a component `name`. */
    private static Set<Long> accessorEnds(Trees trees, Elements elements, CompilationUnitTree unit, Set<String> names) {
        Set<Long> ends = new LinkedHashSet<>();
        if (names.isEmpty()) {
            return ends;
        }
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMemberSelect(MemberSelectTree select, Void unused) {
                String name = select.getIdentifier().toString();
                if (names.contains(name) && !called(select) && !assigned(select)) {
                    TypeMirror type = trees.getTypeMirror(new TreePath(getCurrentPath(), select.getExpression()));
                    long end = trees.getSourcePositions().getEndPosition(unit, select);
                    if (isAccessor(type, name, elements) && end >= 0) {
                        ends.add(end);
                    }
                }
                return super.visitMemberSelect(select, unused);
            }

            private boolean called(MemberSelectTree select) {
                Tree parent = getCurrentPath().getParentPath().getLeaf();
                return parent instanceof MethodInvocationTree call && call.getMethodSelect() == select;
            }

            private boolean assigned(MemberSelectTree select) {
                Tree parent = getCurrentPath().getParentPath().getLeaf();
                return parent instanceof AssignmentTree a && a.getVariable() == select
                        || parent instanceof CompoundAssignmentTree c && c.getVariable() == select;
            }
        }.scan(unit, null);
        return ends;
    }

    /**
     * Whether `name` of a value of that type is read through an accessor: a component of a record, or a value that an
     * interface of the build requires. An interface of the JDK or of a module has methods, which are called.
     */
    private static boolean isAccessor(TypeMirror type, String name, Elements elements) {
        if (type instanceof TypeVariable variable) {
            type = variable.getUpperBound();
        }
        if (!(type instanceof DeclaredType declared)) {
            return false;
        }
        Element owner = declared.asElement();
        if (owner.getKind() == ElementKind.RECORD) {
            return ((TypeElement) owner).getRecordComponents().stream().anyMatch(c -> c.getSimpleName().contentEquals(name));
        }
        return owner.getKind() == ElementKind.INTERFACE && elements.getModuleOf(owner).isUnnamed()
                && elements.getAllMembers((TypeElement) owner).stream().anyMatch(m -> m instanceof ExecutableElement method
                        && method.getSimpleName().contentEquals(name) && method.getParameters().isEmpty()
                        && method.getModifiers().contains(Modifier.ABSTRACT));
    }

    /** The checked exceptions javac finds the code of the file throws without handling them, by position. */
    private static Map<Long, String> unreported(DiagnosticCollector<JavaFileObject> errors, URI file) {
        Map<Long, String> result = new HashMap<>();
        for (Diagnostic<? extends JavaFileObject> d : errors.getDiagnostics()) {
            Matcher unreported = UNREPORTED.matcher(d.getMessage(Locale.ROOT));
            if (d.getKind() == Diagnostic.Kind.ERROR && d.getSource() != null && d.getSource().toUri().equals(file)
                    && unreported.find()) {
                result.put(d.getPosition(), unreported.group(1));
            }
        }
        return result;
    }

    /**
     * ` throws X ` before the body of each referred method whose body throws X itself, outside its lambdas and classes,
     * where every interface it is referred to as allows X.
     */
    private static Map<Long, String> throwsClauses(JavacTask task, Trees trees, CompilationUnitTree unit,
                                                   Map<String, List<String>> referred, Map<Long, String> unreported) {
        Map<Long, String> result = new HashMap<>();
        if (referred.isEmpty() || unreported.isEmpty()) {
            return result;
        }
        SourcePositions positions = trees.getSourcePositions();
        Elements elements = task.getElements();
        Types types = task.getTypes();
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitMethod(MethodTree method, Void unused) {
                List<String> allowed = referred.get(method.getName().toString());
                // Private overloads can share a name with a public callback. Their throws clauses are already set.
                if (allowed != null && method.getBody() != null && method.getModifiers().getFlags().contains(Modifier.PUBLIC)) {
                    Set<String> thrown = new LinkedHashSet<>();
                    for (var entry : unreported.entrySet()) {
                        if (directlyIn(method, entry.getKey()) && allows(allowed, entry.getValue())) {
                            thrown.add(entry.getValue());
                        }
                    }
                    if (!thrown.isEmpty()) {
                        String names = String.join(", ", thrown);
                        if (method.getThrows().isEmpty()) {
                            result.put(positions.getStartPosition(unit, method.getBody()), "throws " + names + " ");
                        } else {
                            // An explicit @Throws can already have supplied part of the clause.
                            result.put(positions.getEndPosition(unit, method.getThrows().getLast()), ", " + names);
                        }
                    }
                }
                return super.visitMethod(method, unused);
            }

            /** Whether the position is in the body of the method and not in one of its lambdas or classes. */
            private boolean directlyIn(MethodTree method, long position) {
                if (!contains(method.getBody(), position)) {
                    return false;
                }
                boolean[] nested = {false};
                new TreeScanner<Void, Void>() {
                    @Override
                    public Void visitLambdaExpression(LambdaExpressionTree lambda, Void unused) {
                        nested[0] |= contains(lambda, position);
                        return null;
                    }

                    @Override
                    public Void visitClass(ClassTree type, Void unused) {
                        nested[0] |= contains(type, position);
                        return null;
                    }
                }.scan(method.getBody(), null);
                return !nested[0];
            }

            private boolean contains(Tree tree, long position) {
                return positions.getStartPosition(unit, tree) <= position && position < positions.getEndPosition(unit, tree);
            }

            private boolean allows(List<String> allowed, String exception) {
                TypeElement thrown = elements.getTypeElement(exception);
                return thrown != null && allowed.stream().map(elements::getTypeElement)
                        .anyMatch(a -> a != null && types.isSubtype(types.erasure(thrown.asType()), types.erasure(a.asType())));
            }
        }.scan(unit, null);
        return result;
    }

    private static String join(List<Path> paths) {
        return paths.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator));
    }
}
