package org.axl.maven;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.ErrorCode;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.Options;
import org.axl.compiler.Translator;
import org.axl.compiler.ast.SourceFile;
import org.axl.javac.DiagnosticsPlugin;
import org.axl.javac.JavaCompilation;
import org.axl.javac.ParsedSources;
import org.axl.javac.Translation;
import org.apache.maven.artifact.DependencyResolutionRequiredException;

/** Translates changed .axl files of one source directory and registers the output as a source root. */
abstract class AbstractGenerateMojo extends AbstractMojo {

    /** Project property holding the `-Xplugin:AxlDiagnostics ...` javac argument for `compilerArgs`. */
    static final String DIAGNOSTICS_PROPERTY = "axl.javacPlugin";

    /** Project property holding the options for the end of the `-Xplugin:ErrorProne ...` javac argument. */
    static final String ERROR_PRONE_PROPERTY = "axl.errorProneArgs";

    /** The output directories of the executions so far, whose Java Error Prone checks. */
    private static final String GENERATED_ROOTS = "axl.generatedRoots";

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    MavenProject project;

    /** Expand statement-level `?:` without a lambda. */
    @Parameter(property = "axl.inlineElvis", defaultValue = "false")
    boolean inlineElvis;

    /**
     * Check the non-null parameters of public functions and constructors on entry, so that a null passed
     * from Java fails there and names the parameter.
     */
    @Parameter(property = "axl.paramChecks", defaultValue = "true")
    boolean paramChecks = true;

    /**
     * The canonical names of annotations that leave a class open to the subclasses frameworks make, also through
     * the annotations that carry them, and of classes to leave open, such as those that tests mock; Spring's proxied
     * annotations, such as `@Component` and `@Transactional`, and Micronaut's advice always do.
     */
    @Parameter(property = "axl.allOpen")
    List<String> allOpen = new ArrayList<>();

    /** Treat values from Java code without nullness annotations as nullable; `false` takes them as non-null, as NullAway does. */
    @Parameter(property = "axl.strictNull", defaultValue = "true")
    boolean strictNull = true;

    /**
     * In strict null mode, the packages, classes or members, such as `com.fasterxml.jackson` or `picocli`, whose
     * methods count as annotated non-null, except where they say `@Nullable`.
     */
    @Parameter(property = "axl.trustedPackages")
    List<String> trustedPackages = new ArrayList<>();

    /** `--release` for compilation; sets `maven.compiler.release` unless the project defines it. */
    @Parameter(property = "axl.javaRelease", defaultValue = "21")
    int javaRelease;

    /**
     * Run Error Prone and NullAway on the hand-written Java too; by default `axl.errorProneArgs` keeps
     * them to the Java generated from .axl files.
     */
    @Parameter(property = "axl.checkJava", defaultValue = "false")
    boolean checkJava;

    @Parameter(property = "axl.skip", defaultValue = "false")
    boolean skip;

    abstract Path sourceDirectory();

    abstract Path outputDirectory();

    /**
     * Kept out of the output directory, which goes into the sources jar, and named after both
     * directories, so that executions sharing an output directory do not delete each other's files.
     */
    Path stateFile() {
        Path build = Path.of(project.getBuild().getDirectory()).toAbsolutePath().normalize();
        String name = fileName(build, outputDirectory()) + "-from-" + fileName(build.getParent(), sourceDirectory());
        return build.resolve("axl").resolve(name + ".state.json");
    }

    private static String fileName(Path base, Path dir) {
        Path absolute = dir.toAbsolutePath().normalize();
        Path name = absolute.startsWith(base) ? base.relativize(absolute) : absolute;
        return name.toString().replaceAll("[/\\\\:]", "_");
    }

    @Parameter(defaultValue = "${plugin.version}", readonly = true)
    String pluginVersion;

    abstract void addSourceRoot(String path);

    /** Classpath and Java source roots, for the types of top-level values that depend on them. */
    abstract List<String> classpath() throws DependencyResolutionRequiredException;

    abstract List<String> javaRoots();

    /** Directories with .axl files whose declarations the sources read, such as the main sources for the tests. */
    abstract List<Path> contextDirectories();

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Skipping Axolotl generation");
            return;
        }
        if (project.getProperties().getProperty("maven.compiler.release") == null) {
            project.getProperties().setProperty("maven.compiler.release", Integer.toString(javaRelease));
        }
        // As `axl build`: frameworks such as Jackson's ParameterNamesModule read the parameter names of constructors.
        if (project.getProperties().getProperty("maven.compiler.parameters") == null) {
            project.getProperties().setProperty("maven.compiler.parameters", "true");
        }
        Path sources = sourceDirectory();
        Path output = outputDirectory();
        addSourceRoot(output.toString());
        addDiagnosticsRoot(output, sources);
        try {
            if (Files.isDirectory(sources)) {
                generate(sources, output);
            } else {
                getLog().debug("No .axl sources in " + sources);
                deleteGenerated(output);
            }
        } catch (IOException e) {
            throw new MojoExecutionException("Axolotl generation failed", e);
        }
        // After the generation, which creates the directory: the pattern names its real path too.
        addErrorProneRoot(output);
    }

    /** Without the source directory, what earlier runs generated from it must not be compiled. */
    private void deleteGenerated(Path output) throws IOException {
        for (GenerationState.Entry entry : GenerationState.read(stateFile()).files.values()) {
            deleteOutputs(output, entry);
        }
        Files.deleteIfExists(stateFile());
    }

    private void generate(Path sources, Path output) throws IOException, MojoFailureException {
        GenerationState previous = GenerationState.read(stateFile());
        GenerationState next = new GenerationState();
        Map<String, Path> current = axlFiles(sources);
        List<Path> generatedRoots = List.of(output.toAbsolutePath().normalize());
        List<Path> javaRoots = javaRoots().stream().map(Path::of)
                .filter(p -> !generatedRoots.contains(p.toAbsolutePath().normalize())).toList();
        List<Path> classpath;
        try {
            classpath = classpath().stream().map(Path::of).toList();
        } catch (DependencyResolutionRequiredException e) {
            throw new IOException(e);
        }
        // Options, the plugin and the code the files read: when they change, everything is redone.
        next.environment = environment(classpath, javaRoots, contextDirectories());
        boolean sameEnvironment = next.version == previous.version && next.environment.equals(previous.environment);
        List<AxlDiagnostic> diagnostics = new ArrayList<>();
        // A failed source may disappear before the next run. Its draft can still have affected other files.
        Set<String> changedPackages = new HashSet<>(previous.failedPackages);
        for (Map.Entry<String, GenerationState.Entry> old : previous.files.entrySet()) {
            if (!current.containsKey(old.getKey())) {
                deleteOutputs(output, old.getValue());
                changedPackages.add(packageOf(old.getValue()));
            }
        }
        Map<String, String> texts = readAll(current);
        Map<String, SourceFile> parsed = parseAll(current, texts);
        Map<String, String> duplicates = duplicateClasses(current, parsed);
        List<Translation.Input> inputs = new ArrayList<>();
        Map<String, String> hashes = new TreeMap<>();
        for (Map.Entry<String, Path> file : current.entrySet()) {
            String text = texts.get(file.getKey());
            String hash = sha256(text);
            GenerationState.Entry old = previous.files.get(file.getKey());
            if (duplicates.containsKey(file.getKey())) {
                if (old != null) {
                    deleteOutputs(output, old);
                    changedPackages.add(packageOf(old));
                }
                diagnostics.add(AxlDiagnostic.error(file.getValue().toString(), 1, 1, ErrorCode.DUPLICATE_CLASS,
                        duplicates.get(file.getKey())));
                continue;
            }
            if (sameEnvironment && old != null && old.hash.equals(hash) && outputsExist(output, old)) {
                next.files.put(file.getKey(), old);
                continue;
            }
            if (old != null) {
                deleteOutputs(output, old);
                // A file can change its declared package without moving.
                changedPackages.add(packageOf(old));
            }
            inputs.add(new Translation.Input(file.getKey(), file.getValue().toString(), text));
            hashes.put(file.getKey(), hash);
            changedPackages.add(packageOf(parsed.get(file.getKey())));
        }
        if (!changedPackages.isEmpty()) {
            addDependentFiles(current, texts, parsed, changedPackages, inputs, hashes, next, output);
        }
        List<Translation.Input> context = new ArrayList<>();
        for (String sourcePath : next.files.keySet()) {
            context.add(new Translation.Input(sourcePath, current.get(sourcePath).toString(), texts.get(sourcePath)));
        }
        Map<String, Path> contextFiles = new TreeMap<>();
        for (Path dir : contextDirectories()) {
            if (Files.isDirectory(dir)) {
                contextFiles.putAll(axlFiles(dir));
            }
        }
        for (Map.Entry<String, String> file : readAll(contextFiles).entrySet()) {
            context.add(new Translation.Input(file.getKey(), contextFiles.get(file.getKey()).toString(), file.getValue()));
        }
        List<Translator.Result> results = Translation.run(inputs, context, new Options(inlineElvis, paramChecks).withAllOpen(allOpen), classpath, javaRoots,
                output, strictNull, trustedPackages);
        for (int i = 0; i < results.size(); i++) {
            Translator.Result result = results.get(i);
            diagnostics.addAll(result.diagnostics());
            if (result.hasErrors()) {
                next.failedPackages.add(packageOf(parsed.get(inputs.get(i).sourcePath())));
            }
            GeneratedUnit unit = result.unit();
            if (unit != null) {
                String source = inputs.get(i).sourcePath();
                GenerationState.Entry entry = new GenerationState.Entry(hashes.get(source), List.of(unit.javaPath(), unit.mapPath()));
                // Inference can report an error after the translator has produced Java.
                if (result.hasErrors()) {
                    deleteOutputs(output, entry);
                } else {
                    next.files.put(source, entry);
                }
            }
        }
        int translated = inputs.size();
        next.write(stateFile());
        getLog().info("Translated " + translated + " of " + current.size() + " .axl file(s)");
        report(diagnostics);
    }

    private void report(List<AxlDiagnostic> diagnostics) throws MojoFailureException {
        for (AxlDiagnostic d : diagnostics) {
            if (d.isError()) {
                getLog().error(d.formatWithCode());
            } else {
                getLog().warn(d.formatWithCode());
            }
        }
        if (diagnostics.stream().anyMatch(AxlDiagnostic::isError)) {
            throw new MojoFailureException("Axolotl translation failed; see the errors above.");
        }
    }

    private static Map<String, String> readAll(Map<String, Path> files) throws IOException {
        Map<String, String> texts = new TreeMap<>();
        for (Map.Entry<String, Path> file : files.entrySet()) {
            try {
                texts.put(file.getKey(), Files.readString(file.getValue(), StandardCharsets.UTF_8));
            } catch (CharacterCodingException e) {
                throw new IOException(file.getValue() + " is not UTF-8 text", e);
            }
        }
        return texts;
    }

    /**
     * Recheck the packages of changed or removed files and the files with inferred top-level types
     * or argument labels, which may depend on declarations in other packages.
     */
    private void addDependentFiles(Map<String, Path> current, Map<String, String> texts, Map<String, SourceFile> parsed,
                                   Set<String> changedPackages, List<Translation.Input> inputs, Map<String, String> hashes,
                                   GenerationState next, Path output) throws IOException {
        for (String sourcePath : List.copyOf(next.files.keySet())) {
            SourceFile file = parsed.get(sourcePath);
            Translation.Input input = new Translation.Input(sourcePath, current.get(sourcePath).toString(), texts.get(sourcePath));
            if (changedPackages.contains(packageOf(file)) || ParsedSources.dependsOnOtherPackages(input)) {
                deleteOutputs(output, next.files.remove(sourcePath));
                inputs.add(input);
                hashes.put(sourcePath, sha256(input.text()));
            }
        }
    }

    private static Map<String, SourceFile> parseAll(Map<String, Path> current, Map<String, String> texts) {
        Map<String, SourceFile> result = new TreeMap<>();
        texts.forEach((sourcePath, text) -> result.put(sourcePath,
                ParsedSources.parse(new Translation.Input(sourcePath, current.get(sourcePath).toString(), text)).file()));
        return result;
    }

    private static String packageOf(SourceFile file) {
        return file == null || file.packageName() == null ? "" : file.packageName();
    }

    /** The previous package of a source file, from the directory of the Java it generated. */
    private static String packageOf(GenerationState.Entry entry) {
        String java = entry.outputs.isEmpty() ? "" : entry.outputs.getFirst();
        int slash = java.lastIndexOf('/');
        return slash < 0 ? "" : java.substring(0, slash).replace('/', '.');
    }

    /**
     * Files that declare the same class, with the error for each. Two such files overwrite each
     * other's Java, and only all files together show it, not just the changed ones.
     */
    private static Map<String, String> duplicateClasses(Map<String, Path> current, Map<String, SourceFile> parsed) {
        Map<String, List<String>> byClass = new TreeMap<>();
        parsed.forEach((sourcePath, file) -> {
            if (file != null) {
                String name = packageOf(file).isEmpty() ? file.className() : packageOf(file) + "." + file.className();
                byClass.computeIfAbsent(name, k -> new ArrayList<>()).add(sourcePath);
            }
        });
        Map<String, String> result = new TreeMap<>();
        byClass.forEach((name, sourcePaths) -> {
            if (sourcePaths.size() > 1) {
                String files = sourcePaths.stream().map(p -> current.get(p).toString()).collect(Collectors.joining(", "));
                sourcePaths.forEach(p -> result.put(p, "the class `" + name + "` is declared by several files: " + files));
            }
        });
        return result;
    }

    private String environment(List<Path> classpath, List<Path> javaRoots, List<Path> contextDirs) throws IOException {
        StringBuilder sb = new StringBuilder("inlineElvis=" + inlineElvis + " paramChecks=" + paramChecks + " allOpen=" + allOpen
                + " strictNull=" + strictNull + " trustedPackages=" + trustedPackages + " plugin=" + pluginVersion);
        for (Path dir : contextDirs) {
            sb.append('\n').append(dir);
            if (Files.isDirectory(dir)) {
                appendFiles(sb, dir, ".axl");
            }
        }
        List<Path> ownOutputs = ownOutputDirectories();
        for (Path entry : classpath) {
            if (ownOutputs.contains(entry.toAbsolutePath().normalize())) {
                continue;
            }
            sb.append('\n').append(entry);
            if (Files.isDirectory(entry)) {
                appendFiles(sb, entry, ".class");
            } else {
                sb.append(' ').append(Files.exists(entry) ? Files.getLastModifiedTime(entry) : "-");
            }
        }
        for (Path root : javaRoots) {
            sb.append('\n').append(root);
            if (Files.isDirectory(root)) {
                appendFiles(sb, root, ".java");
            }
        }
        return sha256(sb.toString());
    }

    /** The time of a directory does not change when a file in a subdirectory does, so the files are listed. */
    private static void appendFiles(StringBuilder sb, Path dir, String extension) throws IOException {
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(extension)).sorted().toList()) {
                sb.append('\n').append(dir.relativize(file)).append(' ').append(Files.getLastModifiedTime(file))
                        .append(' ').append(Files.size(file));
            }
        }
    }

    /**
     * The classes this module compiles: missing after a clean and present after the build, they would
     * make every second build translate everything again. Its Java sources are hashed instead.
     */
    private List<Path> ownOutputDirectories() {
        return Stream.of(project.getBuild().getOutputDirectory(), project.getBuild().getTestOutputDirectory())
                .filter(Objects::nonNull)
                .map(dir -> Path.of(dir).toAbsolutePath().normalize())
                .toList();
    }

    /** Collects every root as `generated=sources` in one javac plugin argument. */
    private void addDiagnosticsRoot(Path output, Path sources) {
        String root = new DiagnosticsPlugin.Root(output, sources).argument();
        String option = project.getProperties().getProperty(DIAGNOSTICS_PROPERTY, "-Xplugin:AxlDiagnostics");
        if (!option.contains(root)) {
            option += " " + root;
        }
        // The null mode is this execution's: generate and generate-test may differ, and each runs before its compilation.
        // The roots are URIs, which escape spaces.
        List<String> words = Stream.of(option.split(" "))
                .filter(w -> !w.equals(DiagnosticsPlugin.STRICT) && !w.equals(DiagnosticsPlugin.NO_STRICT)
                        && !w.startsWith(DiagnosticsPlugin.TRUST) && !w.startsWith(DiagnosticsPlugin.OPEN))
                .collect(Collectors.toCollection(ArrayList::new));
        if (!strictNull) {
            words.add(DiagnosticsPlugin.NO_STRICT);
        } else if (!trustedPackages.isEmpty()) {
            words.add(DiagnosticsPlugin.trustArgument(trustedPackages));
        }
        if (!allOpen.isEmpty()) {
            words.add(DiagnosticsPlugin.openArgument(allOpen));
        }
        project.getProperties().setProperty(DIAGNOSTICS_PROPERTY, String.join(" ", words));
    }

    /**
     * Keeps Error Prone and NullAway to the generated Java of every execution so far: the hand-written
     * Java of a mixed module keeps the warnings of plain javac, which a migration would otherwise drown in.
     * The property also turns off the checks that the pom's list of the docs does not, so that a pom written
     * for an earlier version gets them too.
     */
    private void addErrorProneRoot(Path output) {
        @SuppressWarnings("unchecked")
        List<Path> roots = (List<Path>) project.getContextValue(GENERATED_ROOTS);
        roots = roots == null ? new ArrayList<>() : new ArrayList<>(roots);
        Path root = output.toAbsolutePath().normalize();
        if (!roots.contains(root)) {
            roots.add(root);
        }
        project.setContextValue(GENERATED_ROOTS, roots);
        project.getProperties().setProperty(ERROR_PRONE_PROPERTY, JavaCompilation.MULTIPLE_NULLNESS_OFF
                + " " + JavaCompilation.JAVADOC_OFF + (checkJava ? "" : " -XepExcludedPaths:" + JavaCompilation.outsidePattern(roots)));
    }

    private static Map<String, Path> axlFiles(Path sources) throws IOException {
        Map<String, Path> result = new TreeMap<>();
        try (Stream<Path> files = Files.walk(sources)) {
            files.filter(p -> p.toString().endsWith(".axl") && Files.isRegularFile(p))
                    .forEach(p -> result.put(sources.relativize(p).toString().replace('\\', '/'), p));
        }
        return result;
    }

    private static boolean outputsExist(Path output, GenerationState.Entry entry) {
        return entry.outputs.stream().allMatch(o -> Files.exists(output.resolve(o)));
    }

    private static void deleteOutputs(Path output, GenerationState.Entry entry) throws IOException {
        for (String o : entry.outputs) {
            Files.deleteIfExists(output.resolve(o));
        }
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
