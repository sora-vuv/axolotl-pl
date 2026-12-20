package org.axl.quarkus.deployment;

import io.quarkus.deployment.dev.CompilationProvider;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;
import org.antlr.v4.runtime.Lexer;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.Options;
import org.axl.compiler.Translator;
import org.axl.javac.DiagnosticTranslator;
import org.axl.javac.DiagnosticsPlugin;
import org.axl.javac.GeneratedSource;
import org.axl.javac.JavaCompilation;
import org.axl.javac.RuntimeClasspath;
import org.axl.javac.Translation;
import org.axl.smap.SmapInjector;

/**
 * Quarkus dev mode for .axl files: translates the changed files of `src/main/axl` as `axl build` does, compiles their
 * Java into the module's classes and makes the classes report .axl lines. The other .axl files are read for their
 * declarations, and their classes stay, as dev mode does with unchanged Java. The options are the compiler options
 * named `axl`, such as `strictNull=false`, which the Gradle plugin sets from its `axl` block; Error Prone and NullAway
 * are left to the build.
 */
public final class AxlCompilationProvider implements CompilationProvider {

    static final String KEY = "axl";

    /** The generated Java of this session, kept out of the build's directories, which dev mode compiles as Java. */
    private Path generatedDir;

    @Override
    public String getProviderKey() {
        return KEY;
    }

    @Override
    public Set<String> handledExtensions() {
        return Set.of(".axl");
    }

    @Override
    public Set<String> handledSourcePaths() {
        return Set.of("src/main/axl");
    }

    @Override
    public void compile(Set<File> files, Context context) {
        try {
            List<String> errors = translateAndCompile(files, context);
            if (!errors.isEmpty()) {
                throw new RuntimeException("Compilation failed.\n" + String.join("\n", errors));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private List<String> translateAndCompile(Set<File> files, Context context) throws IOException {
        DevOptions options = DevOptions.parse(context.getCompilerOptions(KEY));
        if (generatedDir == null) {
            generatedDir = Files.createTempDirectory("axl-quarkus-");
        }
        Path sources = context.getSourceDirectory().toPath();
        Path classes = context.getOutputDirectory().toPath();
        Set<Path> classpathEntries = new LinkedHashSet<>();
        classpathEntries.add(classes);
        context.getClasspath().forEach(f -> classpathEntries.add(f.toPath()));
        context.getReloadableClasspath().forEach(f -> classpathEntries.add(f.toPath()));
        List<Path> classpath = List.copyOf(classpathEntries);

        Set<Path> changed = files.stream().map(f -> f.toPath().toAbsolutePath().normalize()).collect(Collectors.toSet());
        List<Translation.Input> inputs = new ArrayList<>();
        List<Translation.Input> others = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(sources)) {
            for (Path file : walk.filter(p -> p.toString().endsWith(".axl") && Files.isRegularFile(p)).sorted().toList()) {
                String sourcePath = sources.relativize(file).toString().replace('\\', '/');
                Translation.Input input = new Translation.Input(sourcePath, file.toString(), read(file));
                (changed.contains(file.toAbsolutePath().normalize()) ? inputs : others).add(input);
            }
        }
        List<Translator.Result> results = Translation.run(inputs, others, options.translation(), classpath, List.of(),
                generatedDir, options.strictNull(), options.trustedPackages());
        List<AxlDiagnostic> errors = new ArrayList<>();
        List<GeneratedSource> generated = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            Translator.Result result = results.get(i);
            result.diagnostics().stream().filter(AxlDiagnostic::isError).forEach(errors::add);
            if (result.unit() != null) {
                Translation.Input input = inputs.get(i);
                generated.add(new GeneratedSource(result.unit(), generatedDir.resolve(result.unit().javaPath()),
                        input.displayPath(), input.text().lines().toList()));
            }
        }
        if (errors.isEmpty() && !generated.isEmpty()) {
            errors.addAll(javac(generated, classpath, classes, options, context));
        }
        if (errors.isEmpty()) {
            SmapInjector.inject(classes, generatedDir);
        }
        return errors.stream().sorted(Comparator.comparing(AxlDiagnostic::file).thenComparingInt(AxlDiagnostic::line))
                .map(AxlDiagnostic::formatWithCode).distinct().toList();
    }

    /** As the build: the javac plugin's checks, without Error Prone, and javac's errors moved to the .axl lines. */
    private static List<AxlDiagnostic> javac(List<GeneratedSource> generated, List<Path> classpath, Path classes,
                                             DevOptions options, Context context) {
        String plugin = "-Xplugin:" + DiagnosticsPlugin.NAME
                + (options.strictNull() ? "" : " " + DiagnosticsPlugin.NO_STRICT)
                + (options.strictNull() && !options.trustedPackages().isEmpty()
                        ? " " + DiagnosticsPlugin.trustArgument(options.trustedPackages()) : "")
                + (options.allOpen().isEmpty() ? "" : " " + DiagnosticsPlugin.openArgument(options.allOpen()));
        List<String> javacOptions = new ArrayList<>(List.of("-parameters", "-XDaddTypeAnnotationsToSymbol=true",
                "-processorpath", pluginPath().stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)),
                plugin));
        JavaCompilation.Outcome outcome = JavaCompilation.compile(generated.stream().map(GeneratedSource::javaFile).toList(),
                classpath, classes, javacOptions, false, false);
        DiagnosticTranslator translator = new DiagnosticTranslator(generated, Path::toString).classpath(classpath);
        List<AxlDiagnostic> errors = new ArrayList<>();
        for (Diagnostic<? extends JavaFileObject> d : outcome.diagnostics()) {
            AxlDiagnostic translated = translator.translate(d);
            if (translated != null && translated.isError()) {
                errors.add(translated);
            }
        }
        return errors;
    }

    /** The jars of the javac plugin: axl-compiler-javac and what it loads. */
    private static List<Path> pluginPath() {
        List<Path> path = new ArrayList<>(List.of(location(DiagnosticsPlugin.class), location(Translator.class),
                location(Lexer.class)));
        path.addAll(RuntimeClasspath.entries());
        return path;
    }

    private static Path location(Class<?> type) {
        try {
            return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException("cannot locate " + type.getName(), e);
        }
    }

    private static String read(Path file) throws IOException {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            throw new IOException(file + " is not UTF-8 text", e);
        }
    }

    @Override
    public void close() throws IOException {
        if (generatedDir != null) {
            try (Stream<Path> walk = Files.walk(generatedDir)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(p);
                }
            }
        }
    }

    /** The options of the build, as `name=value` compiler options; values that are lists are separated by commas. */
    record DevOptions(boolean strictNull, List<String> trustedPackages, List<String> allOpen, boolean inlineElvis,
                      boolean paramChecks) {

        static DevOptions parse(Set<String> args) {
            DevOptions options = new DevOptions(true, List.of(), List.of(), false, true);
            for (String arg : args) {
                int eq = arg.indexOf('=');
                String name = eq < 0 ? arg : arg.substring(0, eq).trim();
                String value = eq < 0 ? "true" : arg.substring(eq + 1).trim();
                options = switch (name) {
                    case "strictNull" -> new DevOptions(Boolean.parseBoolean(value), options.trustedPackages, options.allOpen,
                            options.inlineElvis, options.paramChecks);
                    case "trustedPackages" -> new DevOptions(options.strictNull, names(value), options.allOpen,
                            options.inlineElvis, options.paramChecks);
                    case "allOpen" -> new DevOptions(options.strictNull, options.trustedPackages, names(value),
                            options.inlineElvis, options.paramChecks);
                    case "inlineElvis" -> new DevOptions(options.strictNull, options.trustedPackages, options.allOpen,
                            Boolean.parseBoolean(value), options.paramChecks);
                    case "paramChecks" -> new DevOptions(options.strictNull, options.trustedPackages, options.allOpen,
                            options.inlineElvis, Boolean.parseBoolean(value));
                    default -> throw new IllegalArgumentException("unknown Axolotl compiler option `" + arg
                            + "`; known: strictNull, trustedPackages, allOpen, inlineElvis, paramChecks");
                };
            }
            return options;
        }

        private static List<String> names(String value) {
            return Stream.of(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        }

        Options translation() {
            return new Options(inlineElvis, paramChecks).withAllOpen(allOpen);
        }
    }
}
