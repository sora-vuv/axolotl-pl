package org.axl.lsp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.ErrorCode;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.Options;
import org.axl.compiler.Translator;
import org.axl.javac.AxlBuild;
import org.axl.javac.GeneratedSource;
import org.axl.javac.JavaCompilation;
import org.axl.javac.RuntimeClasspath;
import org.axl.javac.Translation;

/**
 * Compiles a whole module with javac, Error Prone and NullAway, as the build does, and returns the
 * errors of every .axl file and Java source. Runs when a file is saved. The module is translated as a
 * build translates it, with the types javac finds for values and reads, and Error Prone and NullAway
 * check what they check there: the code translated from .axl files, and the Java too with `checkJava`.
 */
final class ModuleCompiler {

    private final Path work;
    private boolean nullChecks = true;
    private volatile boolean closed;

    ModuleCompiler() throws IOException {
        this.work = Files.createTempDirectory("axl-lsp");
    }

    /** The directory of the generated Java and classes, deleted on close. */
    Path work() {
        return work;
    }

    /**
     * documents: every .axl file of the module. standIns: by URI, the Java compiled for documents that
     * do not translate, whose own errors are the translator's. One at a
     * time: a save and a change on disk can start two, which would clean each other's directories.
     */
    synchronized Map<String, List<AxlDiagnostic>> compile(Module module, List<Document> documents, Map<String, GeneratedUnit> standIns)
            throws IOException {
        return compile(module, documents, standIns, true);
    }

    /** translatorMessages: false when the client shows the translator's messages itself, so that only javac's are returned. */
    synchronized Map<String, List<AxlDiagnostic>> compile(Module module, List<Document> documents, Map<String, GeneratedUnit> standIns,
                                                          boolean translatorMessages) throws IOException {
        try {
            return compileIn(module, documents, standIns, translatorMessages);
        } finally {
            if (closed) {
                // The compilation outlived the server and wrote the directory again.
                close();
            }
        }
    }

    private Map<String, List<AxlDiagnostic>> compileIn(Module module, List<Document> documents, Map<String, GeneratedUnit> standIns,
                                                      boolean translatorMessages) throws IOException {
        Path generatedDir = clean(work.resolve("gen"));
        Path classes = clean(work.resolve("classes"));
        List<GeneratedSource> generated = new ArrayList<>();
        Map<String, List<AxlDiagnostic>> result = new HashMap<>();
        Map<String, List<Document>> byClass = new LinkedHashMap<>();
        List<AxlDiagnostic> translated = new ArrayList<>();
        Map<String, GeneratedUnit> built = translate(module, documents, generatedDir, translated);
        List<AxlDiagnostic> own = translatorMessages ? translated : List.of();
        for (Document document : documents) {
            result.put(document.uri, new ArrayList<>());
            GeneratedUnit unit = unitOf(document, built, standIns);
            if (unit != null) {
                byClass.computeIfAbsent(unit.qualifiedName(), k -> new ArrayList<>()).add(document);
            }
        }
        for (var entry : byClass.entrySet()) {
            List<Document> same = entry.getValue();
            if (same.size() > 1) {
                // Their Java would overwrite each other's, so none of them is compiled.
                String files = same.stream().map(d -> d.sourcePath).collect(Collectors.joining(", "));
                for (Document document : same) {
                    result.get(document.uri).add(AxlDiagnostic.error(document.uri, 1, 1, ErrorCode.DUPLICATE_CLASS,
                            "the class `" + entry.getKey() + "` is declared by several files: " + files));
                }
                continue;
            }
            Document document = same.getFirst();
            GeneratedUnit unit = unitOf(document, built, standIns);
            generated.add(new GeneratedSource(unit, unit.writeTo(generatedDir), document.uri, document.lines));
        }
        own.stream().filter(d -> result.containsKey(d.file())).forEach(d -> result.get(d.file()).add(d));
        List<Path> sources = new ArrayList<>(JavaSources.of(module));
        sources.forEach(java -> result.put(uri(java), new ArrayList<>()));
        generated.forEach(g -> sources.add(g.javaFile()));
        if (sources.isEmpty()) {
            return result;
        }
        List<Path> classpath = new ArrayList<>(RuntimeClasspath.entries());
        classpath.addAll(module.classpath());
        // Error Prone and NullAway skip the hand-written Java, as in the build, unless it asks for them there too.
        List<Path> unchecked = module.checkJava() ? List.of() : sources.stream().filter(java -> !generatedJava(java, generatedDir)).toList();
        JavaCompilation.Outcome outcome;
        try {
            outcome = JavaCompilation.compile(sources, classpath, List.of(), classes, module.javaSourcepathOptions(),
                    nullChecks && module.nullAway(), module.strictNull(), module.trustedPackages(), module.allOpen(), unchecked,
                    module.testCode());
        } catch (IllegalStateException e) {
            // Started without the JVM options Error Prone needs: plain javac still finds type errors.
            nullChecks = false;
            outcome = JavaCompilation.compile(sources, classpath, List.of(), classes, module.javaSourcepathOptions(), false,
                    module.strictNull(), module.trustedPackages(), module.allOpen(), unchecked, module.testCode());
        }
        // The messages as the build gives them: the repeats and the messages that another one explains better are left out.
        for (AxlDiagnostic d : AxlBuild.report(own, outcome.diagnostics(), generated, ModuleCompiler::uri, module.classpath())) {
            List<AxlDiagnostic> file = result.get(d.file());
            if (file != null && !file.contains(d) && (!standIns.containsKey(d.file()) || own.contains(d))) {
                file.add(d);
            }
        }
        return result;
    }

    /**
     * Translates the documents together as a build does, which repeats the translation of the files whose values javac
     * types until the types stop changing, and has javac tell the reads of data class fields it could not type. Returns
     * the Java by URI, and adds the translator's messages, which the documents may not have shown, to messages.
     */
    private Map<String, GeneratedUnit> translate(Module module, List<Document> documents, Path generatedDir,
                                                 List<AxlDiagnostic> messages) throws IOException {
        List<Translation.Input> inputs = documents.stream()
                .map(d -> new Translation.Input(d.sourcePath, d.uri, d.text)).toList();
        List<Translator.Result> results = Translation.run(inputs, List.of(), new Options(false).withAllOpen(module.allOpen()),
                module.classpath(), module.sourcepath(), generatedDir, module.strictNull(), module.trustedPackages());
        Map<String, GeneratedUnit> units = new HashMap<>();
        for (int i = 0; i < results.size(); i++) {
            Translator.Result result = results.get(i);
            if (result.unit() != null) {
                units.put(documents.get(i).uri, result.unit());
            }
            result.diagnostics().stream().filter(d -> d.code() != ErrorCode.DUPLICATE_CLASS).forEach(messages::add);
        }
        return units;
    }

    private static boolean generatedJava(Path java, Path generatedDir) {
        return java.toAbsolutePath().normalize().startsWith(generatedDir.toAbsolutePath().normalize());
    }

    private static String uri(Path file) {
        return file.toAbsolutePath().normalize().toUri().toString();
    }

    private static GeneratedUnit unitOf(Document document, Map<String, GeneratedUnit> built, Map<String, GeneratedUnit> standIns) {
        GeneratedUnit unit = built.get(document.uri);
        if (unit == null) {
            unit = document.translation.unit();
        }
        return unit != null ? unit : standIns.get(document.uri);
    }

    /** Deletes the work directory. */
    void close() {
        closed = true;
        try {
            delete(work);
        } catch (IOException | UncheckedIOException e) {
            // A temporary directory left behind does no harm.
        }
    }

    private static Path clean(Path dir) throws IOException {
        delete(dir);
        return Files.createDirectories(dir);
    }

    static void delete(Path dir) throws IOException {
        if (Files.exists(dir)) {
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            }
        }
    }
}
