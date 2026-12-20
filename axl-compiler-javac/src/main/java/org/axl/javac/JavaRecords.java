package org.axl.javac;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import javax.lang.model.element.Modifier;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.axl.compiler.JavaClasses;

/** The components of the Java records a module can name: those of its Java sources, and of the classes it imports. */
final class JavaRecords {

    private JavaRecords() {}

    /**
     * @param sourceDirs the directories with the Java sources of the module, all of which are read
     * @param files      Java files found under those directories
     * @param imported   the canonical names of the classes the module imports, among which the records are found on the
     *                   classpath
     */
    static Set<String> components(List<Path> classpath, List<Path> sourceDirs, List<Path> files, Collection<String> imported)
            throws IOException {
        Set<String> names = new HashSet<>(sourceComponents(files));
        if (!imported.isEmpty()) {
            try (JavacClasses classes = new JavacClasses(classpath, sourceDirs)) {
                for (String name : imported) {
                    JavaClasses.ClassShape shape = classes.shape(name);
                    if (shape != null) {
                        names.addAll(shape.components());
                    }
                }
            }
        }
        return names;
    }

    /** Handwritten Java sources, once per file even when source roots overlap. */
    static List<Path> sources(List<Path> sourceDirs) throws IOException {
        List<Path> files = new ArrayList<>();
        for (Path dir : sourceDirs) {
            if (Files.isDirectory(dir)) {
                try (Stream<Path> walk = Files.walk(dir)) {
                    walk.filter(p -> p.toString().endsWith(".java") && Files.isRegularFile(p))
                            .filter(p -> !Files.exists(p.resolveSibling(p.getFileName().toString().replaceFirst("\\.java$", ".axlmap"))))
                            .map(p -> p.toAbsolutePath().normalize()).sorted().forEach(files::add);
                }
            }
        }
        return files.stream().distinct().toList();
    }

    private static Set<String> sourceComponents(List<Path> files) throws IOException {
        Set<String> names = new HashSet<>();
        if (files.isEmpty()) {
            return names;
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (var fileManager = compiler.getStandardFileManager(null, Locale.ROOT, StandardCharsets.UTF_8)) {
            JavacTask task = (JavacTask) compiler.getTask(null, fileManager, d -> { }, List.of("-proc:none"), null,
                    fileManager.getJavaFileObjectsFromPaths(files));
            new TreeScanner<Void, Void>() {
                @Override
                public Void visitClass(ClassTree type, Void unused) {
                    if (type.getKind() == Tree.Kind.RECORD) {
                        for (Tree member : type.getMembers()) {
                            if (member instanceof VariableTree field && !field.getModifiers().getFlags().contains(Modifier.STATIC)) {
                                names.add(field.getName().toString());
                            }
                        }
                    }
                    return super.visitClass(type, unused);
                }
            }.scan(task.parse(), null);
        }
        return names;
    }
}
