package org.axl.javac;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.LargeStack;
import org.axl.compiler.Translator;

/** Where `axl fix` can switch between an instance call and `Objects.equals` without changing dispatch. */
final class ValueCalls {

    private static final Set<String> VALUES = Set.of("java.lang.String", "java.lang.Boolean", "java.lang.Character",
            "java.lang.Byte", "java.lang.Short", "java.lang.Integer", "java.lang.Long", "java.lang.Float", "java.lang.Double");

    private final List<Translator.Result> results;
    private final List<Path> classpath;
    private final List<Path> javaSources;
    private Map<URI, Set<Integer>> lines;

    ValueCalls(List<Translator.Result> results, List<Path> classpath, List<Path> javaSources) {
        this.results = results;
        this.classpath = classpath;
        this.javaSources = javaSources;
    }

    /** Analyze a translation at most once, only when a rewrite changes the form of an equality call. */
    IntPredicate in(int index) {
        return line -> {
            if (lines == null) {
                lines = analyze();
            }
            return lines.getOrDefault(uri(results.get(index).unit()), Set.of()).contains(line);
        };
    }

    private static URI uri(GeneratedUnit unit) {
        return URI.create("string:///" + unit.javaPath());
    }

    private static JavaFileObject source(GeneratedUnit unit) {
        return new SimpleJavaFileObject(uri(unit), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return unit.javaSource();
            }
        };
    }

    /**
     * Use the same source set as a build. A superclass may be in another translated file or a .java file outside
     * its package directory. With that class missing, javac can resolve an inherited field as an imported type.
     */
    private Map<URI, Set<Integer>> analyze() {
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            files.setLocationFromPaths(StandardLocation.CLASS_PATH, classpath);
            List<JavaFileObject> sources = new ArrayList<>();
            files.getJavaFileObjectsFromPaths(javaSources).forEach(sources::add);
            for (Translator.Result result : results) {
                if (result.unit() == null || result.draft()) {
                    return Map.of();
                }
                sources.add(source(result.unit()));
            }
            var task = (JavacTask) compiler.getTask(null, files, diagnostics,
                    List.of("--release", "21", "-proc:none", "-processorpath", "", "-implicit:none"), null, sources);
            return LargeStack.call(() -> {
                try {
                    Iterable<? extends CompilationUnitTree> units = task.parse();
                    task.analyze();
                    if (diagnostics.getDiagnostics().stream().anyMatch(d -> d.getKind() == Diagnostic.Kind.ERROR)) {
                        return Map.of();
                    }
                    Trees trees = Trees.instance(task);
                    Map<URI, Set<Integer>> known = new HashMap<>();
                    for (CompilationUnitTree unit : units) {
                        URI uri = unit.getSourceFile().toUri();
                        if (uri.getScheme().equals("string")) {
                            known.put(uri, lines(trees, unit));
                        }
                    }
                    return known;
                } catch (IOException e) {
                    return Map.of();
                }
            }, Map::of);
        } catch (IOException e) {
            return Map.of();
        }
    }

    private static Set<Integer> lines(Trees trees, CompilationUnitTree tree) {
        Set<Integer> values = new HashSet<>();
        Set<Integer> other = new HashSet<>();
        var positions = trees.getSourcePositions();
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
                if (call.getMethodSelect() instanceof MemberSelectTree select && select.getIdentifier().contentEquals("equals")) {
                    long start = positions.getStartPosition(tree, call);
                    long end = positions.getEndPosition(tree, call);
                    if (start >= 0 && end > start) {
                        int first = (int) tree.getLineMap().getLineNumber(start);
                        int last = (int) tree.getLineMap().getLineNumber(end - 1);
                        if (first == last && knownValue(call, select)) {
                            values.add(first);
                        } else {
                            for (int i = first; i <= last; i++) {
                                other.add(i);
                            }
                        }
                    }
                }
                return super.visitMethodInvocation(call, unused);
            }

            private boolean knownValue(MethodInvocationTree call, MemberSelectTree select) {
                if (!(trees.getElement(getCurrentPath()) instanceof ExecutableElement method)
                        || !(method.getEnclosingElement() instanceof TypeElement owner)) {
                    return false;
                }
                if (call.getArguments().size() == 1) {
                    return VALUES.contains(owner.getQualifiedName().toString());
                }
                TreePath qualifier = new TreePath(new TreePath(getCurrentPath(), select), select.getExpression());
                return call.getArguments().size() == 2 && owner.getQualifiedName().contentEquals("java.util.Objects")
                        && owner.equals(trees.getElement(qualifier));
            }
        }.scan(tree, null);
        values.removeAll(other);
        return values;
    }
}
