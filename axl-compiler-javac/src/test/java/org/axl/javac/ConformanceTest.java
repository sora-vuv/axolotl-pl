package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.Options;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Runs every case in tests/conformance. A case has a `src` tree and any of:
 * `expected/` with the exact generated .java files, `expected.err` with the expected errors
 * (`CODE file:line:column: error: message`, one per line), `expected.out` with the output of the
 * `main` class named in `case.properties`, which may also set `inlineElvis=true`, `strictNull=false` for the null mode
 * that trusts Java code without nullness annotations (strict is the default), `paramChecks=false`,
 * `allOpen=<annotations>`, the canonical names, separated by commas, of annotations that open a class,
 * `trust=<names>`, the packages, classes and members, separated by commas, that strict null mode trusts,
 * `classpathCase=<case>`: the source tree of that case is compiled first and put on the classpath,
 * as a jar when `classpathJar=true` is set as well, `contextCase=<case>`: that case is compiled first and put on the
 * classpath, and its sources are read for their declarations too, as the main sources are when a test source set is
 * built, `javaLibrary=true`: the .java files of the case are compiled first and
 * put on the classpath as a jar, as a library's, where strict null mode does not trust them as the build's own Java, and
 * `javacOptions=<options>`, which javac gets. `expected.warn`
 * holds the expected warnings as `expected.err` the errors; an empty one expects none.
 */
class ConformanceTest {

    private static final Path CASES = Path.of(System.getProperty("axl.conformance", "../tests/conformance"));
    private static final boolean UPDATE = Boolean.getBoolean("axl.updateGolden");

    @TestFactory
    Stream<DynamicTest> conformance() throws IOException {
        try (Stream<Path> dirs = Files.list(CASES)) {
            return dirs.filter(Files::isDirectory).sorted()
                    .map(dir -> DynamicTest.dynamicTest(dir.getFileName().toString(), () -> runCase(dir)))
                    .toList().stream();
        }
    }

    private void runCase(Path dir) throws Exception {
        Path work = Files.createTempDirectory("axl-conformance");
        try {
            runCase(dir, work);
        } finally {
            deleteQuietly(work);
        }
    }

    private static void deleteQuietly(Path dir) {
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            // A jar still open on Windows stays until the build directory is cleaned.
        }
    }

    private void runCase(Path dir, Path work) throws Exception {
        Path src = dir.resolve("src");
        Path generated = work.resolve("generated");
        Path classes = work.resolve("classes");
        Properties props = caseProperties(dir);
        List<Path> classpath = new ArrayList<>();
        if (props.getProperty("classpathCase") != null) {
            classpath.add(library(CASES.resolve(props.getProperty("classpathCase")).resolve("src"), work.resolve("library"),
                    Boolean.parseBoolean(props.getProperty("classpathJar"))));
        }
        if (Boolean.parseBoolean(props.getProperty("javaLibrary"))) {
            Path axl = work.resolve("src");
            Path java = work.resolve("java");
            copy(src, axl, false);
            copy(src, java, true);
            classpath.add(library(java, work.resolve("java-library"), true));
            src = axl;
        }
        Path sources = src;
        List<Path> context = new ArrayList<>();
        if (props.getProperty("contextCase") != null) {
            Path main = CASES.resolve(props.getProperty("contextCase")).resolve("src");
            classpath.add(library(main, work.resolve("context-library"), false));
            context.add(main);
        }
        AxlBuild.Result result = new AxlBuild(src, generated, classes)
                .context(context)
                .display(p -> sources.relativize(p).toString().replace('\\', '/'))
                .options(new Options(Boolean.parseBoolean(props.getProperty("inlineElvis")),
                        Boolean.parseBoolean(props.getProperty("paramChecks", "true")))
                        .withAllOpen(Stream.of(props.getProperty("allOpen", "").split(",")).filter(a -> !a.isEmpty()).toList()))
                .strictNull(Boolean.parseBoolean(props.getProperty("strictNull", "true")))
                .trust(Stream.of(props.getProperty("trust", "").split(",")).filter(n -> !n.isEmpty()).toList())
                .classpath(classpath)
                .javacOptions(Stream.of(props.getProperty("javacOptions", "").split(" ")).filter(o -> !o.isEmpty()).toList())
                .run();

        List<String> errors = result.diagnostics().stream().filter(AxlDiagnostic::isError)
                .map(d -> d.code().id() + " " + d.format()).toList();
        Path expectedErr = dir.resolve("expected.err");
        if (Files.exists(expectedErr)) {
            assertFalse(result.success(), "expected the build to fail");
            assertEquals(nonBlankLines(Files.readString(expectedErr)), errors);
        } else {
            assertEquals(List.of(), errors);
            assertTrue(result.success());
        }

        Path expectedWarn = dir.resolve("expected.warn");
        if (Files.exists(expectedWarn)) {
            List<String> warnings = result.diagnostics().stream().filter(d -> !d.isError())
                    .map(d -> d.code().id() + " " + d.format()).toList();
            assertEquals(nonBlankLines(Files.readString(expectedWarn)), warnings);
        }

        checkGolden(dir, result, Files.exists(expectedErr));

        Path expectedOut = dir.resolve("expected.out");
        if (Files.exists(expectedOut)) {
            classpath.add(classes);
            assertEquals(Files.readString(expectedOut).strip(), runMain(props.getProperty("main"), classpath).strip());
        }
    }

    /** Compiles a source tree, as a class directory or a jar. */
    private static Path library(Path src, Path work, boolean asJar) throws IOException {
        Path classes = work.resolve("classes");
        AxlBuild.Result result = new AxlBuild(src, work.resolve("generated"), classes).run();
        assertTrue(result.success(), "the library " + src + " does not compile: " + result.diagnostics());
        if (!asJar) {
            return classes;
        }
        Path jar = work.resolve("library.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar)); Stream<Path> files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                out.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, out);
                out.closeEntry();
            }
        }
        return jar;
    }

    /** Copies the .java files of a source tree, or the other files. */
    private static void copy(Path from, Path to, boolean java) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path file : files.filter(Files::isRegularFile).filter(f -> f.toString().endsWith(".java") == java).toList()) {
                Path target = to.resolve(from.relativize(file).toString());
                Files.createDirectories(target.getParent());
                Files.copy(file, target);
            }
        }
    }

    private void checkGolden(Path dir, AxlBuild.Result result, boolean errorCase) throws IOException {
        Path expected = dir.resolve("expected");
        for (GeneratedSource source : result.generated()) {
            Path golden = expected.resolve(source.unit().javaPath());
            String actual = source.unit().javaSource();
            if (UPDATE && !errorCase) {
                Files.createDirectories(golden.getParent());
                Files.writeString(golden, actual);
            } else if (Files.exists(golden)) {
                assertEquals(Files.readString(golden).replace("\r\n", "\n"), actual, "generated " + source.unit().javaPath());
            } else if (!errorCase) {
                fail("missing golden file " + dir.relativize(golden));
            }
        }
    }

    private static Properties caseProperties(Path dir) throws IOException {
        Properties props = new Properties();
        Path file = dir.resolve("case.properties");
        if (Files.exists(file)) {
            props.load(new StringReader(Files.readString(file)));
        }
        return props;
    }

    private String runMain(String mainClass, List<Path> classpath) throws Exception {
        PrintStream original = System.out;
        var out = new ByteArrayOutputStream();
        URL[] urls = classpath.stream().map(ConformanceTest::url).toArray(URL[]::new);
        try (var loader = new URLClassLoader(urls, getClass().getClassLoader())) {
            Method main = loader.loadClass(mainClass).getMethod("main", String[].class);
            System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
            main.invoke(null, (Object) new String[0]);
        } finally {
            System.setOut(original);
        }
        return out.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static URL url(Path path) {
        try {
            return path.toUri().toURL();
        } catch (java.net.MalformedURLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> nonBlankLines(String text) {
        return text.lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
    }
}
