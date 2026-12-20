package org.axl.lsp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.ErrorCode;
import org.axl.compiler.GeneratedUnit;
import org.axl.compiler.Translator;
import org.axl.compiler.ast.SourceFile;
import org.axl.javac.AxlBuild;
import org.axl.javac.GeneratedSource;
import org.axl.javac.JavaCompilation;
import org.axl.javac.JavacClasses;
import org.axl.javac.ParsedSources;
import org.axl.javac.RuntimeClasspath;
import org.axl.javac.Translation;

/**
 * Compiles a whole module with javac, Error Prone and NullAway, as the build does, and returns the
 * errors of every .axl file and Java source. Runs when a file is saved. The module is translated as a
 * build translates it, with the types javac finds for values and reads, and Error Prone and NullAway
 * check what they check there: the code translated from .axl files, and the Java too with `checkJava`.
 */
final class ModuleCompiler {

    /** The start of the messages of the check of the order in which top-level values are set, which reads all the code together. */
    private static final String INIT_ORDER = "init order: ";

    private final Path work;
    private final Map<Module, Built> states = new HashMap<>();
    private boolean nullChecks = true;
    private Set<String> checked = Set.of();
    private volatile boolean closed;

    ModuleCompiler() throws IOException {
        this.work = Files.createTempDirectory("axl-lsp");
    }

    /** The URIs of the sources Error Prone and NullAway checked in the last compilation: none when nothing changed. */
    synchronized Set<String> checked() {
        return checked;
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
        Built state = built(module);
        Path generatedDir = state.generated;
        Path classes = clean(state.classes);
        List<GeneratedSource> generated = new ArrayList<>();
        Map<String, List<AxlDiagnostic>> result = new HashMap<>();
        Map<String, List<Document>> byClass = new LinkedHashMap<>();
        List<AxlDiagnostic> translated = new ArrayList<>();
        Map<String, GeneratedUnit> built = translate(state, module, documents, standIns, translated);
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
            generated.add(new GeneratedSource(unit, state.write(document.uri, unit), document.uri, document.lines));
        }
        state.deleteUnused(generated.stream().map(g -> g.displayPath()).collect(Collectors.toSet()));
        own.stream().filter(d -> result.containsKey(d.file())).forEach(d -> result.get(d.file()).add(d));
        List<Path> sources = new ArrayList<>(JavaSources.of(module));
        sources.forEach(java -> result.put(uri(java), new ArrayList<>()));
        generated.forEach(g -> sources.add(g.javaFile()));
        if (sources.isEmpty()) {
            return result;
        }
        List<Path> handWritten = sources.stream().filter(java -> !generatedJava(java, generatedDir)).toList();
        Map<String, String> texts = new LinkedHashMap<>();
        for (Path java : handWritten) {
            texts.put(uri(java), new String(Files.readAllBytes(java), StandardCharsets.UTF_8));
        }
        generated.forEach(g -> texts.put(uri(g.javaFile()), g.unit().javaSource()));
        List<JavacMessage> javac = check(state, module, sources, handWritten, texts, classes);
        // The messages as the build gives them: the repeats and the messages that another one explains better are left out.
        for (AxlDiagnostic d : AxlBuild.report(own, List.<Diagnostic<? extends JavaFileObject>>copyOf(javac), generated, ModuleCompiler::uri, module.classpath())) {
            List<AxlDiagnostic> file = result.get(d.file());
            if (file != null && !file.contains(d) && (!standIns.containsKey(d.file()) || own.contains(d))) {
                file.add(d);
            }
        }
        return result;
    }

    /**
     * The messages of javac, Error Prone and NullAway for the sources, texts by URI. A source whose text did not change
     * keeps the messages of the save before, as long as no other source changed what it can see of it: Error Prone and
     * NullAway check only the sources that changed, when the declarations of all of them are as before, and the
     * messages that read the sources together, such as the order in which values are set, are taken from this
     * compilation. javac still reads every source, since the checks of the build look at the code of the others too.
     */
    private List<JavacMessage> check(Built state, Module module, List<Path> sources, List<Path> handWritten,
                                     Map<String, String> texts, Path classes) throws IOException {
        Map<String, String> before = state.checked;
        boolean sameSources = before != null && before.keySet().equals(texts.keySet()) && state.nullChecks == nullChecks;
        Set<String> changed = new LinkedHashSet<>(texts.keySet());
        if (sameSources) {
            changed.removeIf(uri -> texts.get(uri).equals(before.get(uri)));
        }
        if (sameSources && changed.isEmpty()) {
            checked = Set.of();
            return state.messages();
        }
        boolean narrow = sameSources && changed.stream().allMatch(uri -> {
            String api = JavaApi.of(texts.get(uri));
            return api != null && api.equals(JavaApi.of(before.get(uri)));
        });
        state.checked = null;
        checked = narrow ? changed : texts.keySet();
        List<JavacMessage> fresh = compile(module, sources, handWritten, narrow ? changed : null, classes);
        if (narrow) {
            Map<String, List<JavacMessage>> kept = state.kept;
            boolean agrees = fresh.stream().noneMatch(m -> m.kind() == Diagnostic.Kind.ERROR && m.source() != null
                    && !changed.contains(m.source()) && !m.message().startsWith(INIT_ORDER)
                    && !kept.getOrDefault(m.source(), List.of()).contains(m));
            if (!agrees) {
                // An error in a source that did not change, which it did not have: what it sees of the others changed.
                narrow = false;
                checked = texts.keySet();
                fresh = compile(module, sources, handWritten, null, classes);
            }
        }
        Map<String, List<JavacMessage>> grouped = new LinkedHashMap<>();
        for (JavacMessage m : fresh) {
            grouped.computeIfAbsent(m.source() == null ? "" : m.source(), k -> new ArrayList<>()).add(m);
        }
        if (narrow) {
            Set<String> files = new LinkedHashSet<>(grouped.keySet());
            files.addAll(state.kept.keySet());
            for (String file : files) {
                if (!changed.contains(file) && !file.isEmpty()) {
                    List<JavacMessage> own = new ArrayList<>(state.kept.getOrDefault(file, List.of()).stream()
                            .filter(m -> !m.message().startsWith(INIT_ORDER)).toList());
                    grouped.getOrDefault(file, List.of()).stream().filter(m -> m.message().startsWith(INIT_ORDER)).forEach(own::add);
                    grouped.put(file, own);
                }
            }
        }
        state.kept = grouped;
        state.checked = texts;
        state.nullChecks = nullChecks;
        return state.messages();
    }

    /** The messages of the build's javac; only: the sources Error Prone and NullAway check, or null for all of them. */
    private List<JavacMessage> compile(Module module, List<Path> sources, List<Path> handWritten, Set<String> only, Path classes) {
        List<Path> classpath = new ArrayList<>(RuntimeClasspath.entries());
        classpath.addAll(module.classpath());
        // Error Prone and NullAway skip the hand-written Java, as in the build, unless it asks for them there too.
        List<Path> unchecked = module.checkJava() ? List.of() : handWritten;
        if (only != null) {
            unchecked = sources.stream().filter(java -> unchecked(java, handWritten, module, only)).toList();
        }
        JavaCompilation.Outcome outcome;
        try {
            outcome = JavaCompilation.compile(sources, classpath, List.of(), classes, module.javacOptions(),
                    nullChecks && module.nullAway(), module.strictNull(), module.trustedPackages(), module.allOpen(), unchecked,
                    module.testCode());
        } catch (IllegalStateException e) {
            // Started without the JVM options Error Prone needs: plain javac still finds type errors.
            nullChecks = false;
            outcome = JavaCompilation.compile(sources, classpath, List.of(), classes, module.javacOptions(), false,
                    module.strictNull(), module.trustedPackages(), module.allOpen(), unchecked, module.testCode());
        }
        return outcome.diagnostics().stream().map(JavacMessage::of).toList();
    }

    private static boolean unchecked(Path java, List<Path> handWritten, Module module, Set<String> only) {
        return !only.contains(uri(java)) || !module.checkJava() && handWritten.contains(java);
    }

    /**
     * What the compiler keeps of a module between saves: the Java it wrote, the translation of each file, and the classes
     * that translating asked javac about, so that a save translates the files its change can affect and not the module.
     * Forgotten when the module's description, its classpath or its Java sources change.
     */
    private static final class Built {
        final Module module;
        final Path generated;
        final Path classes;
        // By URI: the text each file was translated from, its package, its translation and the translator's messages.
        final Map<String, String> texts = new HashMap<>();
        final Map<String, String> packages = new HashMap<>();
        final Map<String, GeneratedUnit> units = new HashMap<>();
        final Map<String, List<AxlDiagnostic>> messages = new HashMap<>();
        // The Java in the generated directory by URI, which is written again only when it changed.
        final Map<String, GeneratedUnit> written = new HashMap<>();
        List<Object> inputs;
        JavacClasses javaClasses;
        // The Java last checked by URI, whether Error Prone and NullAway ran, and the messages of javac by URI of the source.
        Map<String, String> checked;
        boolean nullChecks;
        Map<String, List<JavacMessage>> kept = new HashMap<>();

        List<JavacMessage> messages() {
            return kept.values().stream().flatMap(List::stream).toList();
        }

        Built(Module module, Path directory) throws IOException {
            this.module = module;
            this.generated = clean(directory.resolve("gen"));
            this.classes = directory.resolve("classes");
        }

        Path write(String uri, GeneratedUnit unit) throws IOException {
            GeneratedUnit before = written.get(uri);
            Path java = generated.resolve(unit.javaPath());
            if (before != null && !before.javaPath().equals(unit.javaPath())) {
                deleteOutputs(before);
            }
            if (!unit.equals(before) || !Files.exists(java)) {
                unit.writeTo(generated);
            }
            written.put(uri, unit);
            return java;
        }

        void deleteOutputs(GeneratedUnit unit) throws IOException {
            Files.deleteIfExists(generated.resolve(unit.javaPath()));
            Files.deleteIfExists(generated.resolve(unit.mapPath()));
        }

        /**
         * Translation.run infers the types of values from this directory before the final javac does.
         * Remove stale stand-ins and supply the current ones, leaving cached translations and duplicate names alone.
         */
        void prepareStandIns(List<Document> documents, Map<String, GeneratedUnit> standIns) throws IOException {
            deleteUnused(units.keySet());
            if (standIns.isEmpty()) {
                return;
            }
            Map<String, Long> counts = documents.stream().map(d -> unitOf(d, written, standIns))
                    .filter(unit -> unit != null).collect(Collectors.groupingBy(GeneratedUnit::qualifiedName, Collectors.counting()));
            for (var entry : standIns.entrySet()) {
                if (!written.containsKey(entry.getKey()) && counts.getOrDefault(entry.getValue().qualifiedName(), 0L) == 1) {
                    write(entry.getKey(), entry.getValue());
                }
            }
        }

        /** Deletes the Java of the files that are not compiled any more. */
        void deleteUnused(Set<String> compiled) throws IOException {
            for (var entry : List.copyOf(written.entrySet())) {
                if (!compiled.contains(entry.getKey())) {
                    deleteOutputs(entry.getValue());
                    written.remove(entry.getKey());
                }
            }
        }
    }

    private int directories;

    /** The state kept for a module, new when there is none or when what its translation read has changed. */
    private Built built(Module module) throws IOException {
        Built state = states.get(module);
        List<Object> inputs = inputsOf(module);
        if (state == null || !inputs.equals(state.inputs)) {
            state = new Built(module, clean(work.resolve("module" + directories++)));
            state.inputs = inputs;
            states.put(module, state);
        }
        return state;
    }

    /** The jars, class directories and Java sources the translation read the classes of, with their sizes and times. */
    private static List<Object> inputsOf(Module module) throws IOException {
        List<Object> result = new ArrayList<>(List.of(module));
        List<Path> entries = new ArrayList<>(module.classpath());
        result.add("sources");
        for (Path root : module.sourcepath()) {
            if (Files.isDirectory(root)) {
                try (Stream<Path> walk = Files.walk(root)) {
                    entries.addAll(walk.filter(f -> f.toString().endsWith(".java")).toList());
                }
            }
        }
        for (Path entry : entries) {
            if (Files.isDirectory(entry)) {
                try (Stream<Path> walk = Files.walk(entry)) {
                    for (Path file : walk.sorted().toList()) {
                        result.add(stamp(file));
                    }
                }
            } else {
                result.add(stamp(entry));
            }
        }
        return result;
    }

    private static List<Object> stamp(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return List.of(file.toString());
        }
        return List.of(file.toString(), Files.size(file), Files.getLastModifiedTime(file).toMillis());
    }

    /**
     * Translates the documents as a build does, which repeats the translation of the files whose values javac types until
     * the types stop changing, and has javac tell the reads of data class fields it could not type. As the Gradle task does,
     * only the files that changed are translated, with the others read for their declarations: those of the package of a
     * changed file, those with values whose type is inferred, and those that read a field or a function that javac
     * completed, whose completion may depend on any file. Returns the Java by URI, and adds the translator's messages, which
     * the documents may not have shown, to messages.
     */
    private Map<String, GeneratedUnit> translate(Built state, Module module, List<Document> documents,
                                                 Map<String, GeneratedUnit> standIns, List<AxlDiagnostic> messages) throws IOException {
        Map<String, Translation.Input> all = new LinkedHashMap<>();
        for (Document d : documents) {
            all.put(d.uri, new Translation.Input(d.sourcePath, d.uri, d.text));
        }
        Set<String> changedPackages = new HashSet<>();
        boolean changed = false;
        boolean declarationsChanged = false;
        for (var entry : List.copyOf(state.texts.entrySet())) {
            if (!all.containsKey(entry.getKey())) {
                // A removed file: its Java goes, and the files of its package read its declarations no more.
                changed = true;
                changedPackages.add(state.packages.remove(entry.getKey()));
                state.texts.remove(entry.getKey());
                state.messages.remove(entry.getKey());
                GeneratedUnit unit = state.units.remove(entry.getKey());
                if (unit != null) {
                    state.deleteOutputs(unit);
                    declarationsChanged = true;
                }
            }
        }
        Map<String, String> packages = new HashMap<>();
        for (Translation.Input input : all.values()) {
            SourceFile file = ParsedSources.parse(input).file();
            packages.put(input.displayPath(), file == null || file.packageName() == null ? "" : file.packageName());
            if (!input.text().equals(state.texts.get(input.displayPath()))) {
                changed = true;
                changedPackages.add(packages.get(input.displayPath()));
                String before = state.packages.get(input.displayPath());
                if (before != null) {
                    changedPackages.add(before);
                }
            }
        }
        List<Translation.Input> inputs = new ArrayList<>();
        List<Translation.Input> context = new ArrayList<>();
        for (Translation.Input input : all.values()) {
            String uri = input.displayPath();
            GeneratedUnit before = state.units.get(uri);
            boolean again = !input.text().equals(state.texts.get(uri)) || before == null
                    || !Files.exists(state.generated.resolve(before.javaPath())) || changedPackages.contains(packages.get(uri))
                    || changed && (Translator.infersValueTypes(ParsedSources.parse(input).file())
                    || !before.accessorReads().isEmpty() || !before.referred().isEmpty());
            if (again) {
                inputs.add(input);
                if (before != null) {
                    state.deleteOutputs(before);
                    state.written.remove(uri);
                }
            } else {
                context.add(input);
            }
        }
        state.prepareStandIns(documents, standIns);
        Map<String, GeneratedUnit> units = new HashMap<>(state.units);
        Set<String> edited = inputs.stream().filter(i -> !i.text().equals(state.texts.get(i.displayPath())))
                .map(Translation.Input::displayPath).collect(Collectors.toSet());
        translate(state, module, inputs, context, packages);
        // What the other files read of an edited file is its declarations, in the Java as in the translator.
        for (Translation.Input input : inputs) {
            String uri = input.displayPath();
            declarationsChanged |= edited.contains(uri) && !sameDeclarations(units.get(uri), state.units.get(uri));
        }
        if (declarationsChanged && !context.isEmpty()) {
            for (Translation.Input input : context) {
                GeneratedUnit before = state.units.get(input.displayPath());
                if (before != null) {
                    state.deleteOutputs(before);
                    state.written.remove(input.displayPath());
                }
            }
            translate(state, module, context, inputs, packages);
        }
        for (Document d : documents) {
            messages.addAll(state.messages.getOrDefault(d.uri, List.of()));
        }
        return new HashMap<>(state.units);
    }

    private void translate(Built state, Module module, List<Translation.Input> inputs, List<Translation.Input> context,
                           Map<String, String> packages) throws IOException {
        if (state.javaClasses == null) {
            state.javaClasses = new JavacClasses(module.classpath(), module.sourcepath());
        }
        List<Translator.Result> results = Translation.run(inputs, context, module.options(),
                module.classpath(), module.sourcepath(), state.generated, module.strictNull(), module.trustedPackages(),
                ParsedSources::parse, state.javaClasses);
        for (int i = 0; i < results.size(); i++) {
            String uri = inputs.get(i).displayPath();
            Translator.Result result = results.get(i);
            state.texts.put(uri, inputs.get(i).text());
            state.packages.put(uri, packages.get(uri));
            if (result.unit() != null) {
                state.units.put(uri, result.unit());
            } else {
                state.units.remove(uri);
            }
            state.messages.put(uri, result.diagnostics().stream().filter(d -> d.code() != ErrorCode.DUPLICATE_CLASS).toList());
        }
    }

    private static boolean sameDeclarations(GeneratedUnit before, GeneratedUnit after) {
        if (before == null || after == null) {
            return before == after;
        }
        String api = JavaApi.of(before.javaSource());
        return api != null && api.equals(JavaApi.of(after.javaSource()));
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
