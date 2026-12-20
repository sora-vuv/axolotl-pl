package org.axl.javac;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.ErrorCode;
import org.axl.compiler.LargeStack;
import org.axl.compiler.LineMap;
import org.axl.compiler.Options;
import org.axl.compiler.Translator;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.gen.References;
import org.axl.compiler.parse.SourceParser;

/**
 * Translates a set of .axl files and writes the Java to a directory. The translator reads the
 * declarations of the other files of the build as well: an interface a class implements, a data
 * class a pattern takes apart. Top-level values whose type depends on library code are first written
 * as drafts typed `Object`; javac then reads their types with the drafts of the other files on its
 * source path. javac also tells which reads of values the translator could not type are data class fields,
 * and what the functions that are only referred to throw (see Completions).
 */
public final class Translation {

    /** An .axl file: its path relative to its source root, how diagnostics name it, and its text. */
    public record Input(String sourcePath, String displayPath, String text) {}

    private static SourceParser.Result parse(Input input) {
        return ParsedSources.parse(input);
    }

    /** The other files of the build that parsed, so that the translator reads their declarations. */
    private static Options withSiblings(Options options, List<SourceParser.Result> parsed, int own) {
        List<SourceFile> siblings = new ArrayList<>();
        for (int i = 0; i < parsed.size(); i++) {
            if (i != own && parsed.get(i).file() != null) {
                siblings.add(parsed.get(i).file());
            }
        }
        return options.withSiblings(siblings);
    }

    /** By package, the functions its files only refer to, with what the interfaces they are referred to as allow. */
    private static Map<String, Map<String, List<String>>> references(List<SourceParser.Result> parsed, Options options) {
        Map<String, List<SourceFile>> byPackage = new HashMap<>();
        for (SourceParser.Result result : parsed) {
            SourceFile file = result.file();
            if (file != null) {
                byPackage.computeIfAbsent(file.packageName() == null ? "" : file.packageName(), k -> new ArrayList<>()).add(file);
            }
        }
        Map<String, Map<String, List<String>>> result = new HashMap<>();
        for (var entry : byPackage.entrySet()) {
            // The code is walked as deep as it nests, as the translator walks it.
            Map<String, List<String>> referred = LargeStack.call(
                    () -> References.packageReferenceThrows(entry.getValue(), options.classes()), Map::of);
            if (!referred.isEmpty()) {
                result.put(entry.getKey(), referred);
            }
        }
        return result;
    }

    /** Two files that declare the same class would overwrite each other's Java. */
    private static void rejectDuplicateClasses(List<Input> inputs, List<Translator.Result> results, Path outputDir)
            throws IOException {
        Map<String, List<Integer>> byClass = new HashMap<>();
        for (int i = 0; i < results.size(); i++) {
            if (results.get(i).unit() != null) {
                byClass.computeIfAbsent(results.get(i).unit().qualifiedName(), k -> new ArrayList<>()).add(i);
            }
        }
        for (var entry : byClass.entrySet()) {
            List<Integer> same = entry.getValue();
            if (same.size() < 2) {
                continue;
            }
            Translator.Result first = results.get(same.getFirst());
            Files.deleteIfExists(outputDir.resolve(first.unit().javaPath()));
            Files.deleteIfExists(outputDir.resolve(first.unit().mapPath()));
            String files = same.stream().map(i -> inputs.get(i).displayPath()).collect(Collectors.joining(", "));
            for (int i : same) {
                List<AxlDiagnostic> diagnostics = new ArrayList<>(results.get(i).diagnostics());
                diagnostics.add(AxlDiagnostic.error(inputs.get(i).displayPath(), 1, 1, ErrorCode.DUPLICATE_CLASS,
                        "the class `" + entry.getKey() + "` is declared by several files: " + files));
                results.set(i, new Translator.Result(null, diagnostics, false));
            }
        }
    }

    private Translation() {}

    /** Whether every error is about a value typed `Object` or a class whose own types are unknown. */
    private static boolean fromDrafts(Translator.Result result, Set<String> drafts) {
        return result.diagnostics().stream().filter(AxlDiagnostic::isError).allMatch(d -> d.message().contains("`Object`")
                || drafts.stream().anyMatch(name -> d.message().startsWith("unknown name `" + simpleName(name) + "`")));
    }

    /** The generated Java and the Java sources, which javac reads the classes of the build from. */
    private static List<Path> sourcepath(Path outputDir, List<Path> javaRoots) {
        List<Path> sourcepath = new ArrayList<>(List.of(outputDir));
        sourcepath.addAll(javaRoots);
        return sourcepath.stream().filter(Files::isDirectory).toList();
    }

    private static String simpleName(String qualified) {
        return qualified.substring(qualified.lastIndexOf('.') + 1);
    }

    /**
     * @param classpath  the classpath of the code
     * @param javaRoots  directories with the Java sources of the code
     * @param outputDir  where .java and .axlmap files are written
     */
    public static List<Translator.Result> run(List<Input> inputs, Options options, List<Path> classpath,
                                              List<Path> javaRoots, Path outputDir) throws IOException {
        return run(inputs, List.of(), options, classpath, javaRoots, outputDir, false);
    }

    /** strictNull: top-level values inferred from Java code without nullness annotations are nullable. */
    public static List<Translator.Result> run(List<Input> inputs, Options options, List<Path> classpath,
                                              List<Path> javaRoots, Path outputDir, boolean strictNull) throws IOException {
        return run(inputs, List.of(), options, classpath, javaRoots, outputDir, strictNull);
    }

    /**
     * @param context the other files of the build, read for their declarations but not translated,
     *                such as the unchanged files of an incremental build
     */
    public static List<Translator.Result> run(List<Input> inputs, List<Input> context, Options options, List<Path> classpath,
                                              List<Path> javaRoots, Path outputDir, boolean strictNull) throws IOException {
        return run(inputs, context, options, classpath, javaRoots, outputDir, strictNull, List.of());
    }

    /** trusted: the packages, classes and members strict null mode trusts as if they were annotated non-null. */
    public static List<Translator.Result> run(List<Input> inputs, List<Input> context, Options options, List<Path> classpath,
                                              List<Path> javaRoots, Path outputDir, boolean strictNull, List<String> trusted)
            throws IOException {
        return run(inputs, context, options, classpath, javaRoots, outputDir, strictNull, trusted, Translation::parse);
    }

    /**
     * parser: gives each file as {@link Translator#parse} does, such as from the parses of an earlier build of a
     * build tool that keeps them; the translation does not change the trees.
     */
    public static List<Translator.Result> run(List<Input> inputs, List<Input> context, Options options, List<Path> classpath,
                                              List<Path> javaRoots, Path outputDir, boolean strictNull, List<String> trusted,
                                              Function<Input, SourceParser.Result> parser) throws IOException {
        // The classes of the classpath and of the Java sources are read when a type test or a Java interface asks.
        return run(inputs, context, options, classpath, javaRoots, outputDir, strictNull, trusted, parser,
                new JavacClasses(classpath, javaRoots));
    }

    /**
     * classes: the classes of the classpath and the Java sources, such as kept from an earlier build of the same ones
     * with the answers it gave; it is closed at the end, which releases the compiler and keeps the answers.
     */
    public static List<Translator.Result> run(List<Input> inputs, List<Input> context, Options options, List<Path> classpath,
                                              List<Path> javaRoots, Path outputDir, boolean strictNull, List<String> trusted,
                                              Function<Input, SourceParser.Result> parser, JavacClasses classes)
            throws IOException {
        return run(inputs, context, options, classpath, javaRoots, outputDir, strictNull, trusted, parser, classes, List.of());
    }

    /** labelRoots: Java generated for other source sets, consulted only to check labels on overloads. */
    public static List<Translator.Result> run(List<Input> inputs, List<Input> context, Options options, List<Path> classpath,
                                              List<Path> javaRoots, Path outputDir, boolean strictNull, List<String> trusted,
                                              Function<Input, SourceParser.Result> parser, JavacClasses classes, List<Path> labelRoots)
            throws IOException {
        try (classes) {
            if (inputs.isEmpty()) {
                return List.of();
            }
            List<Translator.Result> results = translate(inputs, context, options.withClasses(classes), classpath, javaRoots,
                    outputDir, strictNull, trusted, parser);
            Completions.add(inputs, results, classpath, sourcepath(outputDir, javaRoots), outputDir, labelRoots);
            return results;
        }
    }

    /** Check the file that would be replaced, independently of which source roots the caller supplied. */
    private static boolean wouldOverwriteJava(Path java, Path map, List<Path> roots) throws IOException {
        if (Files.isSymbolicLink(java) || Files.isSymbolicLink(map)) { return true; }
        if (!Files.isRegularFile(java)) { return false; }
        if (Files.isRegularFile(map)) {
            try {
                LineMap previous = LineMap.fromJson(Files.readString(map));
                if (previous.hasJavaHash()) { return !previous.matchesJava(Files.readAllBytes(java)); }
            } catch (IllegalArgumentException e) {
                // An unrecognized map cannot establish ownership of a source file.
            }
        }
        Path real = java.toRealPath();
        for (Path root : roots) {
            if (java.toAbsolutePath().normalize().startsWith(root.toAbsolutePath().normalize())
                    || Files.isDirectory(root) && real.startsWith(root.toRealPath())) { return true; }
        }
        return false;
    }

    private static List<Translator.Result> translate(List<Input> inputs, List<Input> context, Options options,
                                                     List<Path> classpath, List<Path> javaRoots, Path outputDir,
                                                     boolean strictNull, List<String> trusted,
                                                     Function<Input, SourceParser.Result> parser) throws IOException {
        List<Translator.Result> results = new ArrayList<>();
        // Every file is parsed once, for its own translations and as a sibling of the others.
        List<SourceParser.Result> parsed = new ArrayList<>();
        for (Input input : inputs) {
            parsed.add(parser.apply(input));
        }
        for (Input input : context) {
            parsed.add(parser.apply(input));
        }
        options = options.withReferences(references(parsed, options));
        for (int i = 0; i < inputs.size(); i++) {
            Input input = inputs.get(i);
            Translator.Result result = Translator.translate(input.sourcePath(), input.displayPath(), input.text(),
                    parsed.get(i), withSiblings(options, parsed, i).asDraft());
            if (result.unit() != null) {
                Path java = outputDir.resolve(result.unit().javaPath());
                if (wouldOverwriteJava(java, outputDir.resolve(result.unit().mapPath()), javaRoots)) {
                    List<AxlDiagnostic> diagnostics = new ArrayList<>(result.diagnostics());
                    diagnostics.add(AxlDiagnostic.error(input.displayPath(), 1, 1, ErrorCode.DUPLICATE_CLASS,
                            "generating `" + result.unit().javaPath() + "` would overwrite an existing Java source or a symbolic link. "
                                    + "Use a separate directory for generated sources"));
                    result = new Translator.Result(null, diagnostics, false);
                } else {
                    result.unit().writeTo(outputDir);
                }
            }
            results.add(result);
        }
        rejectDuplicateClasses(inputs, results, outputDir);
        if (results.stream().noneMatch(Translator.Result::draft)) {
            return results;
        }
        Options typed = options.withJavaTypes(new JavacTypes(classpath, sourcepath(outputDir, javaRoots), strictNull, trusted));
        // A value may depend on a value of another draft, so repeat while types keep being found.
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < inputs.size(); i++) {
                Translator.Result previous = results.get(i);
                if (!previous.draft()) {
                    continue;
                }
                Input input = inputs.get(i);
                Translator.Result result = Translator.translate(input.sourcePath(), input.displayPath(), input.text(),
                        parsed.get(i), withSiblings(typed, parsed, i).asDraft());
                if (!result.unit().javaSource().equals(previous.unit().javaSource())) {
                    result.unit().writeTo(outputDir);
                    changed = true;
                }
                results.set(i, result);
            }
        }
        Set<String> stillDrafts = new HashSet<>();
        for (int i = 0; i < inputs.size(); i++) {
            if (results.get(i).draft()) {
                stillDrafts.add(results.get(i).unit().qualifiedName());
            }
        }
        for (int i = 0; i < inputs.size(); i++) {
            Translator.Result draft = results.get(i);
            if (draft.draft()) {
                Input input = inputs.get(i);
                Translator.Result result = Translator.translate(input.sourcePath(), input.displayPath(), input.text(),
                        parsed.get(i), withSiblings(typed, parsed, i));
                if (result.unit() == null && fromDrafts(result, stillDrafts)) {
                    // Values of files that read each other stay typed `Object`. javac's errors about
                    // `Object` would not say that; asking for the types does.
                    result = Translator.translate(input.sourcePath(), input.displayPath(), input.text(),
                            parsed.get(i), withSiblings(options, parsed, i));
                }
                results.set(i, result);
                // The draft must not be compiled as if the translation had succeeded.
                Files.deleteIfExists(outputDir.resolve(draft.unit().javaPath()));
                Files.deleteIfExists(outputDir.resolve(draft.unit().mapPath()));
                if (result.unit() != null) {
                    result.unit().writeTo(outputDir);
                }
            }
        }
        return results;
    }
}
