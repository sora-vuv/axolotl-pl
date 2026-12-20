package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import javax.tools.ToolProvider;
import org.axl.compiler.AxlDiagnostic;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Compiles every ```axl block of docs/*.md with the default settings, strict null mode included. A page is one build.
 *
 * <p>A block that starts with `package` is a complete file, put at `<package>/B<line>.axl`. Any other block is a
 * fragment and becomes the file `app/B<line>.axl` with `package app`, {@link #COMMON_IMPORTS}, the imports the page
 * needs ({@link #PAGE_IMPORTS}) and the block's own: its declarations (`fn`, `class`, `data class`, ... and
 * `import`, found by the keyword that starts a line in the first column) stay at the top level, and the other
 * statements go into `fn snippet(...)`, whose parameters are the names a `with` marker lists. The files of a page
 * are in one package, so the declarations of one block are visible to the next, as the pages say about the files of a
 * package. The blocks of {@link #TOGETHER} pages are one program instead: the first is the file, the others are
 * appended to it. {@link #FIXTURES} are the files of a page that its examples name but do not show.
 *
 * <p>A block can be preceded by markers, HTML comments that mkdocs does not render, one per line:
 * <ul>
 * <li>`<!-- axl: skip (reason) -->`: not checked; the reason says why, such as a library that is not on the classpath.
 * <li>`<!-- axl: error AXL104 -->`: the block must fail with exactly these errors (codes separated by commas).
 * <li>`<!-- axl: with name: Type, ... -->`: the parameters of `snippet`, the values the text before the block
 *     is said to have made.
 * <li>`<!-- axl: file app/Name.axl -->`: where a block is put, for a file the other examples name.
 * </ul>
 */
class DocsExamplesTest {

    private static final Path DOCS = Path.of(System.getProperty("axl.docs", "../docs"));

    /** Axolotl imports one type at a time. */
    private static final List<String> COMMON_IMPORTS = List.of("java.io.File", "java.io.FileInputStream",
            "java.io.FileOutputStream", "java.io.IOException", "java.nio.file.Files", "java.nio.file.Path",
            "java.time.LocalDate", "java.util.ArrayList", "java.util.HashMap", "java.util.HashSet", "java.util.List",
            "java.util.Map", "java.util.Optional", "java.util.Set", "java.util.concurrent.CompletableFuture",
            "java.util.concurrent.ExecutionException", "java.util.concurrent.Executors", "java.util.concurrent.Future",
            "java.util.concurrent.Semaphore", "java.util.concurrent.atomic.AtomicInteger",
            "java.util.concurrent.atomic.LongAdder", "java.util.concurrent.locks.Lock",
            "java.util.concurrent.locks.ReentrantLock");

    /** Imports a page's fragments need beyond the common ones, such as a library's types. */
    private static final Map<String, List<String>> PAGE_IMPORTS = Map.of();

    /** The pages whose blocks make one program together. */
    private static final Set<String> TOGETHER = Set.of("tour.md");

    /** Files that a page's examples use but do not show: page, then path and text. */
    private static final Map<String, Map<String, String>> FIXTURES = Map.of(
            "language.md", Map.of(
                    "text/Strings.axl", "package text\n\nfn shout(s: String) -> String = s.toUpperCase()\n",
                    "config/Config.axl", "package config\n\nval limit: Int = 10\n",
                    "app/Parse.axl", "package app\n\nfn number(s: String) -> Result<Int, String> = attempt Integer.parseInt(s) else e -> \"no\"\n"),
            "recipes.md", Map.of(
                    "app/Fetch.axl", "package app\n\nfn fetch(url: String) -> Int = url.length()\n"));

    /** Java libraries of a page, compiled and put on the classpath: page, then path and text. */
    private static final Map<String, Map<String, String>> JAVA_LIBRARIES = Map.of(
            "language.md", Map.of(
                    "app/Legacy.java", "package app;\n\npublic class Legacy {\n    public static String userName() {\n"
                            + "        return System.getProperty(\"user.name\");\n    }\n}\n"));

    private static final Pattern MARKER = Pattern.compile("<!-- axl: (.*) -->");
    private static final Pattern DECLARATION = Pattern.compile(
            "^((private|public|internal|open|sealed|data|enum|abstract|final|static|inline)\\s+)*(fn|class|interface|enum|object|annotation)\\b.*"
                    + "|^(import|package)\\b.*");
    private static final Pattern PACKAGE = Pattern.compile("^package\\s+([\\w.]+)", Pattern.MULTILINE);
    private static final Pattern CODE = Pattern.compile("AXL\\d+");

    /** A block of a page: the lines of its text are `first` + 1 and on (`first` is the line of the opening fence). */
    private record Block(int first, List<String> lines, List<String> markers) {

        int last() {
            return first + lines.size();
        }

        String marker(String name) {
            for (String marker : markers) {
                if (marker.equals(name) || marker.startsWith(name + " ")) {
                    return marker.substring(name.length()).strip();
                }
            }
            return null;
        }
    }

    /** A source file of a build, and the line of the markdown page each of its lines comes from (0 if none). */
    private static final class Source {
        final String path;
        final List<String> lines = new ArrayList<>();
        final List<Integer> origin = new ArrayList<>();

        Source(String path) {
            this.path = path;
        }

        void add(String line, int docLine) {
            lines.add(line);
            origin.add(docLine);
        }
    }

    @TestFactory
    Stream<DynamicTest> pages() throws IOException {
        List<DynamicTest> tests = new ArrayList<>();
        try (Stream<Path> files = Files.walk(DOCS)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".md")).sorted().toList()) {
                String page = DOCS.relativize(file).toString().replace('\\', '/');
                List<Block> blocks = blocks(file);
                if (!blocks.isEmpty()) {
                    tests.add(DynamicTest.dynamicTest(page, () -> checkPage(page, blocks)));
                }
            }
        }
        return tests.stream();
    }

    private static List<Block> blocks(Path file) {
        List<String> lines;
        try {
            lines = Files.readAllLines(file);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        List<Block> blocks = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).startsWith("```axl")) {
                continue;
            }
            List<String> markers = new ArrayList<>();
            for (int j = i - 1; j >= 0; j--) {
                Matcher marker = MARKER.matcher(lines.get(j).strip());
                if (!marker.matches()) {
                    break;
                }
                markers.add(0, marker.group(1).strip());
            }
            int end = i + 1;
            while (!lines.get(end).startsWith("```")) {
                end++;
            }
            blocks.add(new Block(i + 1, List.copyOf(lines.subList(i + 1, end)), markers));
            i = end;
        }
        return blocks;
    }

    private void checkPage(String page, List<Block> blocks) throws Exception {
        List<String> problems = new ArrayList<>();
        List<Block> checked = new ArrayList<>();
        List<Block> failing = new ArrayList<>();
        for (Block block : blocks) {
            String skip = block.marker("skip");
            if (skip != null) {
                if (!skip.startsWith("(")) {
                    problems.add(location(page, block.first()) + ": a skip marker needs its reason in parentheses");
                }
            } else if (block.marker("error") != null) {
                failing.add(block);
            } else {
                checked.add(block);
            }
        }
        List<Source> sources = TOGETHER.contains(page) ? together(page, checked) : separate(page, checked);
        for (Map.Entry<String, String> fixture : FIXTURES.getOrDefault(page, Map.of()).entrySet()) {
            Source source = new Source(fixture.getKey());
            fixture.getValue().lines().forEach(l -> source.add(l, 0));
            sources.add(source);
        }
        for (AxlDiagnostic d : build(page, sources).diagnostics()) {
            if (d.isError()) {
                problems.add(describe(page, sources, d));
            }
        }
        for (Block block : failing) {
            List<Source> withBlock = new ArrayList<>(sources);
            Source source = fragment(page, block);
            withBlock.add(source);
            List<String> expected = Stream.of(block.marker("error").split("[,\\s]+")).filter(c -> CODE.matcher(c).matches()).sorted().toList();
            List<String> actual = new ArrayList<>();
            for (AxlDiagnostic d : build(page, withBlock).diagnostics()) {
                if (d.isError() && d.file().equals(source.path)) {
                    actual.add(d.code().id());
                }
            }
            if (expected.isEmpty() || !expected.equals(actual.stream().sorted().toList())) {
                problems.add(location(page, block.first()) + ": expected the errors " + expected + ", got " + actual);
            }
        }
        assertEquals(List.of(), problems);
    }

    private static String location(String page, int line) {
        return "docs/" + page + ":" + line;
    }

    private static String describe(String page, List<Source> sources, AxlDiagnostic d) {
        for (Source source : sources) {
            if (source.path.equals(d.file()) && d.line() >= 1 && d.line() <= source.origin.size()) {
                int docLine = source.origin.get(d.line() - 1);
                String where = docLine > 0 ? location(page, docLine) : "the wrapper of " + d.file() + ":" + d.line();
                return where + ": " + d.code().id() + " " + d.message();
            }
        }
        return d.formatWithCode();
    }

    private List<Source> separate(String page, List<Block> blocks) {
        List<Source> sources = new ArrayList<>();
        for (Block block : blocks) {
            sources.add(fragment(page, block));
        }
        return sources;
    }

    private List<Source> together(String page, List<Block> blocks) {
        Source source = new Source("app/" + page.substring(0, 1).toUpperCase() + page.substring(1, page.indexOf('.')) + ".axl");
        for (Block block : blocks) {
            for (int i = 0; i < block.lines().size(); i++) {
                source.add(block.lines().get(i), block.first() + 1 + i);
            }
            source.add("", 0);
        }
        List<Source> sources = new ArrayList<>();
        sources.add(source);
        return sources;
    }

    /** The file of one block; see the class comment. */
    private static Source fragment(String page, Block block) {
        String text = String.join("\n", block.lines());
        Matcher pkg = PACKAGE.matcher(text);
        String file = block.marker("file");
        if (pkg.find()) {
            Source source = new Source(file != null ? file : pkg.group(1).replace('.', '/') + "/B" + block.first() + ".axl");
            for (int i = 0; i < block.lines().size(); i++) {
                source.add(block.lines().get(i), block.first() + 1 + i);
            }
            return source;
        }
        List<int[]> imports = new ArrayList<>();
        List<int[]> declarations = new ArrayList<>();
        List<int[]> statements = new ArrayList<>();
        split(block.lines(), imports, declarations, statements);
        Source source = new Source(file != null ? file : "app/B" + block.first() + ".axl");
        source.add("package app", 0);
        for (String common : COMMON_IMPORTS) {
            source.add("import " + common, 0);
        }
        for (String extra : PAGE_IMPORTS.getOrDefault(page, List.of())) {
            source.add("import " + extra, 0);
        }
        append(source, block, imports);
        append(source, block, declarations);
        if (!statements.isEmpty()) {
            String with = block.marker("with");
            source.add("fn snippet(" + (with == null ? "" : with) + ") {", 0);
            append(source, block, statements);
            source.add("}", 0);
        }
        return source;
    }

    private static void append(Source source, Block block, List<int[]> ranges) {
        for (int[] range : ranges) {
            for (int i = range[0]; i < range[1]; i++) {
                source.add(block.lines().get(i), block.first() + 1 + i);
            }
        }
    }

    /**
     * Cuts the lines of a fragment into chunks, each starting at a line in the first column that is not a closing bracket;
     * comment and annotation lines belong to the chunk that follows. A chunk is an import, a declaration or statements by
     * its first line. The ranges are line indexes, from inclusive to exclusive.
     */
    private static void split(List<String> lines, List<int[]> imports, List<int[]> declarations, List<int[]> statements) {
        int start = -1;
        int pending = -1;
        boolean declaration = false;
        boolean imported = false;
        for (int i = 0; i <= lines.size(); i++) {
            String line = i < lines.size() ? lines.get(i) : null;
            boolean top = line != null && !line.isEmpty() && !Character.isWhitespace(line.charAt(0))
                    && line.charAt(0) != '}' && line.charAt(0) != ')';
            boolean prefix = top && (line.startsWith("//") || line.matches("@\\w+(\\(.*\\))?\\s*"));
            if (line != null && !(top && !prefix)) {
                if (prefix && pending < 0) {
                    pending = i;
                }
                continue;
            }
            if (start >= 0) {
                int end = pending >= 0 ? pending : i;
                (imported ? imports : declaration ? declarations : statements).add(new int[] {start, end});
                start = end;
            }
            if (line == null) {
                break;
            }
            if (start < 0) {
                start = pending >= 0 ? pending : i;
            }
            pending = -1;
            imported = line.startsWith("import ");
            declaration = DECLARATION.matcher(line).matches();
        }
    }

    private AxlBuild.Result build(String page, List<Source> sources) throws IOException {
        Path work = Files.createTempDirectory("axl-docs");
        try {
            Path src = work.resolve("src");
            for (Source source : sources) {
                Path file = src.resolve(source.path);
                Files.createDirectories(file.getParent());
                Files.writeString(file, String.join("\n", source.lines) + "\n");
            }
            List<Path> classpath = new ArrayList<>(junitClasspath());
            Map<String, String> java = JAVA_LIBRARIES.get(page);
            if (java != null) {
                classpath.add(compileJava(java, work.resolve("library")));
            }
            return new AxlBuild(src, work.resolve("generated"), work.resolve("classes"))
                    .classpath(classpath)
                    .display(p -> src.relativize(p).toString().replace('\\', '/'))
                    .run();
        } finally {
            try (Stream<Path> files = Files.walk(work)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(file);
                }
            }
        }
    }

    private static Path compileJava(Map<String, String> sources, Path dir) throws IOException {
        Path src = dir.resolve("src");
        Path classes = dir.resolve("classes");
        Files.createDirectories(classes);
        List<String> args = new ArrayList<>(List.of("-d", classes.toString()));
        for (Map.Entry<String, String> source : sources.entrySet()) {
            Path file = src.resolve(source.getKey());
            Files.createDirectories(file.getParent());
            Files.writeString(file, source.getValue());
            args.add(file.toString());
        }
        int status = ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(String[]::new));
        assertEquals(0, status, "the Java library of the page does not compile");
        Path jar = dir.resolve("library.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar)); Stream<Path> files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                out.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, out);
                out.closeEntry();
            }
        }
        return jar;
    }

    /** The JUnit API jars the tests of this module run with, for the pages that write tests. */
    private static List<Path> junitClasspath() {
        return Stream.of(System.getProperty("java.class.path").split(java.io.File.pathSeparator))
                .map(Path::of)
                .filter(p -> p.getFileName().toString().matches("(junit-jupiter-api|junit-platform-commons|opentest4j|apiguardian-api)-.*\\.jar"))
                .toList();
    }
}
