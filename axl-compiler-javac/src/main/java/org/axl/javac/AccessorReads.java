package org.axl.javac;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.CompoundAssignmentTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.Translator;

/**
 * `p.name` reads a data class field, which Java reads through the accessor `p.name()`. Where the translator does not
 * know the type of `p`, such as a lambda parameter or a local set from a generic Java method, it writes `p.name`; javac
 * then tells the type, and where it is a record with a component of that name, the parentheses are added. Only the
 * files with such reads of a name that is a data class field are analyzed.
 */
final class AccessorReads {

    private AccessorReads() {}

    /** Adds the parentheses to the units of the results and to their .java files in outputDir. */
    static void add(List<Translator.Result> results, List<Path> classpath, List<Path> sourcepath, Path outputDir)
            throws IOException {
        Map<Path, Integer> files = new HashMap<>();
        for (int i = 0; i < results.size(); i++) {
            GeneratedUnit unit = results.get(i).unit();
            if (unit != null && !results.get(i).draft() && !unit.accessorReads().isEmpty()) {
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
            List<String> options = new ArrayList<>(List.of("-proc:none", "-implicit:none", "-classpath", join(entries)));
            options.addAll(List.of("-sourcepath", join(sourcepath)));
            var sources = fileManager.getJavaFileObjectsFromPaths(files.keySet());
            JavacTask task = (JavacTask) compiler.getTask(null, fileManager, errors, options, null, sources);
            Iterable<? extends CompilationUnitTree> units = task.parse();
            task.analyze();
            Trees trees = Trees.instance(task);
            for (CompilationUnitTree tree : units) {
                Integer index = files.get(Path.of(tree.getSourceFile().toUri()).toAbsolutePath().normalize());
                if (index == null) {
                    continue;
                }
                Translator.Result result = results.get(index);
                GeneratedUnit unit = result.unit();
                TreeSet<Long> ends = accessorEnds(trees, tree, unit.accessorReads());
                if (ends.isEmpty()) {
                    continue;
                }
                StringBuilder java = new StringBuilder(unit.javaSource());
                for (long end : ends.descendingSet()) {
                    java.insert((int) end, "()");
                }
                GeneratedUnit patched = unit.withJavaSource(java.toString());
                patched.writeTo(outputDir);
                results.set(index, new Translator.Result(patched, result.diagnostics(), result.draft()));
            }
        }
    }

    /** Where the reads of record components end in the file: `x.name` of a record with a component `name`. */
    private static TreeSet<Long> accessorEnds(Trees trees, CompilationUnitTree unit, Set<String> names) {
        TreeSet<Long> ends = new TreeSet<>();
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMemberSelect(MemberSelectTree select, Void unused) {
                String name = select.getIdentifier().toString();
                if (names.contains(name) && !called(select) && !assigned(select)) {
                    TypeMirror type = trees.getTypeMirror(new TreePath(getCurrentPath(), select.getExpression()));
                    if (isComponent(type, name)) {
                        ends.add(trees.getSourcePositions().getEndPosition(unit, select));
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
        ends.remove(-1L);
        return ends;
    }

    private static boolean isComponent(TypeMirror type, String name) {
        return type instanceof DeclaredType declared && declared.asElement().getKind() == ElementKind.RECORD
                && ((TypeElement) declared.asElement()).getRecordComponents().stream()
                        .anyMatch(c -> c.getSimpleName().contentEquals(name));
    }

    private static String join(List<Path> paths) {
        return paths.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator));
    }
}
