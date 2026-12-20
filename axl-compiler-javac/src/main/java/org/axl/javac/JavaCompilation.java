package org.axl.javac;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import org.axl.compiler.LargeStack;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/**
 * Runs javac in process with `--release 21`, optionally with Error Prone and NullAway in JSpecify mode.
 * Error Prone needs the JVM flags listed in {@link #ERROR_PRONE_JVM_ARGS}.
 */
public final class JavaCompilation {

    public static final List<String> ERROR_PRONE_JVM_ARGS = List.of("api", "code", "comp", "file", "main", "model",
                    "parser", "processing", "tree", "util").stream()
            .flatMap(p -> Stream.of("--add-exports=jdk.compiler/com.sun.tools.javac." + p + "=ALL-UNNAMED",
                    "--add-opens=jdk.compiler/com.sun.tools.javac." + p + "=ALL-UNNAMED"))
            .toList();

    /**
     * MultipleNullnessAnnotations matches annotations by simple name, so Bean Validation's `@NotNull` on a nullable field,
     * `@NotNull val year: Int?`, conflicts with JSpecify's `@Nullable` for it: its `@Target` includes TYPE_USE, and javac
     * puts such an annotation on the type also before a qualified name, where the JLS would keep it on the declaration
     * alone. The generated Java has no other nullness annotations than JSpecify's, since the checker rejects the others.
     */
    public static final String MULTIPLE_NULLNESS_OFF = "-Xep:MultipleNullnessAnnotations:OFF";

    /**
     * A doc comment becomes the Javadoc of the generated declaration. Error Prone's checks of its tags take text that is
     * fine in Axolotl for a tag, such as a line that starts with `@Transactional`, and do not know that the parameter of
     * a `vararg` is named with a `$` in Java; a data class whose fields alone are documented has a Javadoc of `@param`
     * tags without a summary.
     */
    public static final String JAVADOC_OFF = "-Xep:InvalidBlockTag:OFF -Xep:InvalidInlineTag:OFF -Xep:InvalidParam:OFF "
            + "-Xep:MissingSummary:OFF";

    /**
     * The plugin argument; NullAway only checks classes annotated with {@code @NullMarked}. `f() == f()`
     * is only a warning, since the two calls can give different values, and `import fn` is meant to
     * import a static method by its plain name, which BadImport would flag. InlineMeSuggester asks for
     * an annotation on every deprecated function. `==` on strings and other values with their own
     * `equals` is an error: the program compiles but compares the wrong thing. A call that always fails is a warning here and made
     * an error again when it is not inside `attempt`, which handles the failure (see Messages).
     * AlreadyChecked crashes on the `var` of a record pattern, `x instanceof Ok(var v)`, inside an `if`.
     * LoopOverCharArray asks for `charAt` in place of `for (c in s.toCharArray())`, Axolotl's only loop over
     * the characters of a string. For MultipleNullnessAnnotations, see {@link #MULTIPLE_NULLNESS_OFF}, and for the checks
     * of Javadoc {@link #JAVADOC_OFF}.
     */
    public static final String ERROR_PRONE_PLUGIN = "-Xplugin:ErrorProne -Xep:NullAway:ERROR -Xep:NarrowingCompoundAssignment:ERROR "
            + "-Xep:ReferenceEquality:ERROR -Xep:IdentityBinaryExpression:WARN -Xep:AlwaysThrows:WARN -Xep:AlreadyChecked:OFF -Xep:BadImport:OFF "
            + "-Xep:InlineMeSuggester:OFF -Xep:LoopOverCharArray:OFF -XepOpt:NullAway:JSpecifyMode=true -XepOpt:NullAway:OnlyNullMarked=true "
            + MULTIPLE_NULLNESS_OFF + " " + JAVADOC_OFF;

    public record Outcome(boolean success, List<Diagnostic<? extends JavaFileObject>> diagnostics) {}

    private JavaCompilation() {}

    public static Outcome compile(List<Path> sources, List<Path> classpath, Path classesDir, List<String> extraOptions,
                                  boolean nullChecks) {
        return compile(sources, classpath, classesDir, extraOptions, nullChecks, false);
    }

    /** strictNull: values from Java code without nullness annotations may be null (see NullChecker). */
    public static Outcome compile(List<Path> sources, List<Path> classpath, Path classesDir, List<String> extraOptions,
                                  boolean nullChecks, boolean strictNull) {
        return compile(sources, classpath, classesDir, extraOptions, nullChecks, strictNull, List.of());
    }

    /**
     * unchecked: sources that Error Prone and NullAway skip, such as the hand-written Java next to .axl
     * files; javac still compiles them and reports their errors.
     */
    public static Outcome compile(List<Path> sources, List<Path> classpath, Path classesDir, List<String> extraOptions,
                                  boolean nullChecks, boolean strictNull, List<Path> unchecked) {
        return compile(sources, classpath, classesDir, extraOptions, nullChecks, strictNull, List.of(), unchecked);
    }

    /** trusted: the packages, classes and members strict null mode trusts as if they were annotated non-null. */
    public static Outcome compile(List<Path> sources, List<Path> classpath, Path classesDir, List<String> extraOptions,
                                  boolean nullChecks, boolean strictNull, List<String> trusted, List<Path> unchecked) {
        return compile(sources, classpath, List.of(), classesDir, extraOptions, nullChecks, strictNull, trusted, List.of(),
                unchecked);
    }

    /**
     * processors: the jars and class directories of the annotation processors to run, such as Micronaut's; javac
     * finds them as it does on its own processor path, which also holds Error Prone and NullAway. allOpen: the build's
     * own annotations and classes that leave a class open, which messages name.
     */
    public static Outcome compile(List<Path> sources, List<Path> classpath, List<Path> processors, Path classesDir,
                                  List<String> extraOptions, boolean nullChecks, boolean strictNull, List<String> trusted,
                                  List<String> allOpen, List<Path> unchecked) {
        return compile(sources, classpath, processors, classesDir, extraOptions, nullChecks, strictNull, trusted, allOpen,
                unchecked, false);
    }

    /** testCode: the sources are test code, for which Error Prone skips the checks that do not apply to it. */
    public static Outcome compile(List<Path> sources, List<Path> classpath, List<Path> processors, Path classesDir,
                                  List<String> extraOptions, boolean nullChecks, boolean strictNull, List<String> trusted,
                                  List<String> allOpen, List<Path> unchecked, boolean testCode) {
        return compile(sources, classpath, processors, classesDir, extraOptions, nullChecks, strictNull, trusted, allOpen,
                unchecked, testCode, null);
    }

    static Outcome compile(List<Path> sources, List<Path> classpath, List<Path> processors, Path classesDir,
                           List<String> extraOptions, boolean nullChecks, boolean strictNull, List<String> trusted,
                           List<String> allOpen, List<Path> unchecked, boolean testCode, BiConsumer<Path, Path> classOutput) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            return configurationFailure("no Java compiler available: run with a complete JDK 21 or newer (check JAVA_HOME)");
        }
        var collector = new DiagnosticCollector<JavaFileObject>();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(collector, Locale.ROOT, StandardCharsets.UTF_8)) {
            Files.createDirectories(classesDir);
            List<String> options = new ArrayList<>(List.of(
                    "--release", "21",
                    "-encoding", "UTF-8",
                    processors.isEmpty() ? "-proc:none" : "-proc:full",
                    "-d", classesDir.toString(),
                    "-classpath", classpath.stream().map(Path::toString).collect(Collectors.joining(java.io.File.pathSeparator))));
            if (nullChecks) {
                requireCompilerAccess();
                options.addAll(List.of(
                        "-XDcompilePolicy=simple",
                        "-XDaddTypeAnnotationsToSymbol=true",
                        "--should-stop=ifError=FLOW",
                        ERROR_PRONE_PLUGIN + (testCode ? " -XepCompilingTestOnlyCode" : "")
                                + (unchecked.isEmpty() ? "" : " -XepExcludedPaths:" + filesPattern(unchecked))));
            }
            List<String> processorPath = new ArrayList<>();
            if (nullChecks || strictNull) {
                processorPath.add(processorPath());
            }
            processors.forEach(p -> processorPath.add(p.toString()));
            if (!processorPath.isEmpty()) {
                options.addAll(List.of("-processorpath", String.join(java.io.File.pathSeparator, processorPath)));
            }
            if (nullChecks || strictNull) {
                options.add("-Xplugin:" + DiagnosticsPlugin.NAME + (strictNull ? "" : " " + DiagnosticsPlugin.NO_STRICT)
                        + (strictNull && !trusted.isEmpty() ? " " + DiagnosticsPlugin.trustArgument(trusted) : "")
                        + (allOpen.isEmpty() ? "" : " " + DiagnosticsPlugin.openArgument(allOpen)));
            }
            options.addAll(extraOptions);
            var units = files.getJavaFileObjectsFromPaths(sources);
            JavacTask task;
            try {
                task = (JavacTask) compiler.getTask(null, files, collector, options, null, units);
            } catch (IllegalArgumentException e) {
                // getTask rejects invalid options before there is a task to report their diagnostics.
                // A JRE can expose javac but lack ct.sym, making even --release 21 unavailable.
                return configurationFailure("cannot configure javac: " + e.getMessage()
                        + "; check compiler options and run with a complete JDK 21 or newer (JAVA_HOME)");
            }
            if (classOutput != null) {
                task.addTaskListener(new TaskListener() {
                    @Override
                    public void finished(TaskEvent event) {
                        if (event.getKind() == TaskEvent.Kind.GENERATE && event.getTypeElement() != null
                                && event.getSourceFile() != null && "file".equals(event.getSourceFile().toUri().getScheme())) {
                            String name = task.getElements().getBinaryName(event.getTypeElement()).toString();
                            classOutput.accept(Path.of(event.getSourceFile().toUri()), classesDir.resolve(name.replace('.', '/') + ".class"));
                        }
                    }
                });
            }
            // javac recurses once per nesting level too.
            boolean success = LargeStack.call(task::call, () -> false);
            // The file manager reports a source that is not UTF-8 as an error, but the task still succeeds.
            boolean errors = collector.getDiagnostics().stream().anyMatch(d -> d.getKind() == Diagnostic.Kind.ERROR);
            return new Outcome(success && !errors, collector.getDiagnostics());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Outcome configurationFailure(String message) {
        return new Outcome(false, List.of(new ConfigurationDiagnostic(message)));
    }

    /** A configuration error has no source position and follows the ordinary diagnostic/reporting path. */
    private record ConfigurationDiagnostic(String message) implements Diagnostic<JavaFileObject> {
        @Override public Kind getKind() { return Kind.ERROR; }
        @Override public JavaFileObject getSource() { return null; }
        @Override public long getPosition() { return NOPOS; }
        @Override public long getStartPosition() { return NOPOS; }
        @Override public long getEndPosition() { return NOPOS; }
        @Override public long getLineNumber() { return NOPOS; }
        @Override public long getColumnNumber() { return NOPOS; }
        @Override public String getCode() { return "axl.compiler.configuration"; }
        @Override public String getMessage(Locale locale) { return message; }
    }

    /** A pattern for -XepExcludedPaths that matches these files. */
    public static String filesPattern(Collection<Path> files) {
        return files.stream().flatMap(JavaCompilation::uriPaths).map(JavaCompilation::literal)
                .distinct().collect(Collectors.joining("|"));
    }

    /** A pattern for -XepExcludedPaths that matches every file outside these directories. */
    public static String outsidePattern(Collection<Path> dirs) {
        String inside = dirs.stream().flatMap(JavaCompilation::uriPaths)
                .map(path -> literal(path.endsWith("/") ? path : path + "/"))
                .distinct().collect(Collectors.joining("|"));
        return "(?!(?:" + inside + ")).*";
    }

    /**
     * Error Prone matches the path of a source's URI, which javac makes from the real path of the file:
     * both forms, for a path through a symbolic link.
     */
    private static Stream<String> uriPaths(Path path) {
        Path absolute = path.toAbsolutePath().normalize();
        Path real;
        try {
            real = absolute.toRealPath();
        } catch (IOException e) {
            real = absolute;
        }
        return Stream.of(absolute, real).map(p -> p.toUri().getPath()).distinct();
    }

    /**
     * Escapes every character but ASCII letters, digits, `/`, `_` and `-`: javac splits the Error Prone
     * argument at spaces, so the pattern must have none.
     */
    private static String literal(String text) {
        StringBuilder result = new StringBuilder();
        text.codePoints().forEach(c -> {
            if (c < 128 && (Character.isLetterOrDigit(c) || c == '/' || c == '_' || c == '-')) {
                result.appendCodePoint(c);
            } else {
                result.append("\\x{").append(Integer.toHexString(c)).append('}');
            }
        });
        return result.toString();
    }

    /**
     * Error Prone and NullAway are loaded from the classpath this class came from: the application
     * classpath, or the plugin class loader when running inside a build tool such as Maven.
     */
    private static String processorPath() {
        if (JavaCompilation.class.getClassLoader() instanceof URLClassLoader loader) {
            // Maven keeps the jars it provides itself out of a plugin's class loader; Error Prone needs javax.inject.
            Stream<String> provided = jarOf("javax.inject.Inject", loader).stream();
            return Stream.concat(Arrays.stream(loader.getURLs()).map(JavaCompilation::toPath), provided).distinct()
                    .collect(Collectors.joining(java.io.File.pathSeparator));
        }
        return System.getProperty("java.class.path");
    }

    private static Optional<String> jarOf(String className, ClassLoader loader) {
        try {
            URL location = Class.forName(className, false, loader).getProtectionDomain().getCodeSource().getLocation();
            return Optional.of(toPath(location));
        } catch (ClassNotFoundException e) {
            return Optional.empty();
        }
    }

    private static String toPath(URL url) {
        try {
            return Path.of(url.toURI()).toString();
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void requireCompilerAccess() {
        boolean exported = ModuleLayer.boot().findModule("jdk.compiler")
                .map(m -> m.isOpen("com.sun.tools.javac.comp", JavaCompilation.class.getModule()))
                .orElse(false);
        if (!exported) {
            throw new IllegalStateException("Error Prone needs these JVM options: " + String.join(" ", ERROR_PRONE_JVM_ARGS));
        }
    }
}
