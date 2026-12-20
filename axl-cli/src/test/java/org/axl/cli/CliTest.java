package org.axl.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import javax.tools.ToolProvider;
import org.axl.compiler.LineMap;
import org.axl.javac.RuntimeClasspath;
import org.axl.smap.Smap;
import org.axl.smap.SmapInjector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

class CliTest {

    private static final Path CASES = Path.of(System.getProperty("axl.conformance"));

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int axl(String... args) {
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));
        try {
            return commandLine().execute(args);
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }
    }

    CommandLine commandLine() {
        return Main.commandLine();
    }

    @Test
    void runPrintsGreetingAndResult() {
        int exit = axl("run", CASES.resolve("hello/src/app/Main.axl").toString());
        assertEquals(0, exit, err.toString());
        assertEquals("Hello, stranger\nOk[value=42]\n", out.toString(StandardCharsets.UTF_8).replace("\r\n", "\n"));
    }

    @Test
    void runPassesEverythingAfterTheFileToTheProgram() {
        CommandLine commandLine = Main.commandLine();
        commandLine.parseArgs("run", "--no-null-checks", "A.axl", "one", "--verbose", "--", "-x");
        RunCommand run = commandLine.getSubcommands().get("run").getCommand();
        assertTrue(run.noNullChecks);
        assertEquals(Path.of("A.axl"), run.file);
        assertEquals(List.of("one", "--verbose", "--", "-x"), run.args);

        commandLine = Main.commandLine();
        commandLine.parseArgs("run", "--", "-A.axl", "-x");
        run = commandLine.getSubcommands().get("run").getCommand();
        assertEquals(Path.of("-A.axl"), run.file);
        assertEquals(List.of("-x"), run.args);
    }

    @Test
    void everyCommandHasHelp() {
        for (String command : List.of("build", "run", "check", "fmt", "fix", "retrace", "setup")) {
            out.reset();
            assertEquals(0, axl(command, "--help"), err.toString());
            assertTrue(out.toString().startsWith("Usage: axl " + command), out.toString());
        }
        out.reset();
        assertEquals(0, axl("help", "run"), err.toString());
        assertTrue(out.toString().startsWith("Usage: axl run"), out.toString());
        out.reset();
        assertEquals(0, axl("daemon", "--help"), err.toString());
        assertFalse(out.toString().contains("[--no-daemon]") || out.toString().contains("--verbose"), out.toString());
        assertTrue(out.toString().contains("--stop"), out.toString());
        out.reset();
        assertEquals(0, axl("fmt", "--help"), err.toString());
        assertFalse(out.toString().contains("[--no-daemon]") || out.toString().contains("--verbose"), out.toString());
        out.reset();
        assertEquals(0, axl("fix", "--help"), err.toString());
        assertFalse(out.toString().contains("[--no-daemon]") || out.toString().contains("--verbose"), out.toString());
        assertTrue(out.toString().contains("--check") && out.toString().contains("--explain"), out.toString());
    }

    @Test
    void fmtKeepsTheExactPriceWhenTwoFilesOverloadPrice(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(app.resolve("Exact.axl"), """
                package app
                fn price(amount: Int, vararg tags: String) -> Int = amount
                """);
        Files.writeString(app.resolve("Bulk.axl"), """
                package app
                fn price(amount: Float, vararg tags: Object) -> Int = Math.round(amount)
                """);
        Path main = Files.writeString(app.resolve("Main.axl"), """
                package app
                import fn app.Exact.price
                import fn app.Bulk.price
                import java.util.List
                fn main() {
                    val tags: List<String> = List.of("invoice")
                    println(price(16_777_217, *tags))
                }
                """);
        assertEquals(0, axl("run", main.toString()), err.toString());
        assertEquals("16777217", out.toString().strip());
        out.reset();
        assertEquals(0, axl("fmt", app.toString()), err.toString());
        assertEquals(0, axl("fmt", "--check", app.toString()), err.toString());
        assertEquals(0, axl("run", main.toString()), err.toString());
        assertEquals("16777217", out.toString().strip());
    }

    @Test
    void fmtRewritesFilesAndCheckListsThoseItWouldChange(@TempDir Path tmp) throws Exception {
        Path messy = Files.createDirectories(tmp.resolve("src/app")).resolve("Messy.axl");
        Path tidy = tmp.resolve("src/app/Tidy.axl");
        Files.writeString(messy, "package app\nfn f(a:Int)->Int{\n  return a+1\n}\n");
        Files.writeString(tidy, "package app\n\nfn g() = 1\n");

        assertEquals(1, axl("fmt", "--check", tmp.resolve("src").toString()), err.toString());
        assertEquals(messy + "\n", out.toString().replace("\r\n", "\n"));
        assertTrue(Files.readString(messy).contains("a+1"));

        out.reset();
        assertEquals(0, axl("fmt", tmp.resolve("src").toString(), tidy.toString()), err.toString());
        assertEquals("", out.toString());
        assertEquals("package app\n\nfn f(a: Int) -> Int {\n    return a + 1\n}\n", Files.readString(messy));
        assertEquals(0, axl("fmt", "--check", tmp.resolve("src").toString()), out.toString());
    }

    private static final String FIX_DATA = "package app\n\ndata class Item(val name: String, val size: Int)\n\nenum Color { RED, GREEN }\n";

    private static final String FIX_MAIN = """
            package app

            fn same(a: String, b: String, c: Color, xs: java.util.List<Item>) -> Boolean {
                println(c.equals(Color.RED))
                println(xs.size() + xs.getFirst().size())
                return !a.equals(b)
            }
            """;

    @Test
    void fixRewritesFilesAndCheckListsThoseItWouldChange(@TempDir Path tmp) throws Exception {
        Path data = Files.writeString(Files.createDirectories(tmp.resolve("src/app")).resolve("Data.axl"), FIX_DATA);
        Path main = Files.writeString(tmp.resolve("src/app/Main.axl"), FIX_MAIN);
        Path src = tmp.resolve("src");

        assertEquals(1, axl("fix", "--check", src.toString()), err.toString());
        assertEquals(main + ": 1 equals, 1 field reads\naxl fix: would rewrite 1 equals, 1 field reads in 1 file\n",
                out.toString().replace("\r\n", "\n"));
        assertEquals(FIX_MAIN, Files.readString(main));

        out.reset();
        err.reset();
        assertEquals(0, axl("fix", src.toString()), err.toString());
        assertEquals(main + ": 1 equals, 1 field reads\naxl fix: rewrote 1 equals, 1 field reads in 1 file\n",
                out.toString().replace("\r\n", "\n"));
        assertEquals(FIX_MAIN.replace("!a.equals(b)", "a != b").replace("xs.getFirst().size()", "xs.getFirst().size"),
                Files.readString(main));
        assertEquals(FIX_DATA, Files.readString(data));
        String refusal = main + ":4:13: not rewritten: `==` would not call `equals` there: an enum constant is compared as Java's `==` does";
        assertTrue(err.toString().replace("\r\n", "\n").contains(refusal), err.toString());
        assertTrue(err.toString().contains("1 calls of the name of a field or val are not reads of it there and stay"), err.toString());

        out.reset();
        err.reset();
        assertEquals(0, axl("fix", "--check", src.toString()), err.toString());
        assertEquals("", out.toString());

        err.reset();
        assertEquals(0, axl("fix", "--explain", "--check", src.toString()), err.toString());
        assertTrue(err.toString().replace("\r\n", "\n").contains(main + ":5:16: not rewritten: the compiler does not read `xs.size` as a field there"), err.toString());
    }

    @Test
    void fixTakesAFileAndReadsItsNeighboursAsTheCodeAroundIt(@TempDir Path tmp) throws Exception {
        Files.writeString(Files.createDirectories(tmp.resolve("src/app")).resolve("Data.axl"), FIX_DATA);
        Path main = Files.writeString(tmp.resolve("src/app/Main.axl"), "package app\n\nfn f(a: Item) -> Int = a.size()\n");
        Path other = Files.writeString(tmp.resolve("src/app/Other.axl"), "package app\n\nfn g(a: Item) -> Int = a.size()\n");
        assertEquals(0, axl("fix", main.toString()), err.toString());
        assertEquals("package app\n\nfn f(a: Item) -> Int = a.size\n", Files.readString(main));
        assertEquals("package app\n\nfn g(a: Item) -> Int = a.size()\n", Files.readString(other));
    }

    @Test
    void fixLeavesFilesWithErrorsAndReportsThem(@TempDir Path tmp) throws Exception {
        Files.writeString(Files.createDirectories(tmp.resolve("src/app")).resolve("Data.axl"), FIX_DATA);
        Path broken = Files.writeString(tmp.resolve("src/app/Broken.axl"), "package app\nfn f( {\n");
        Path fine = Files.writeString(tmp.resolve("src/app/Fine.axl"), "package app\n\nfn f(a: Item) -> Int = a.size()\n");
        assertEquals(1, axl("fix", tmp.resolve("src").toString()));
        assertEquals("package app\nfn f( {\n", Files.readString(broken));
        assertTrue(err.toString().contains(broken + " has errors; it is left unchanged"), err.toString());
        assertEquals("package app\n\nfn f(a: Item) -> Int = a.size\n", Files.readString(fine));
        assertEquals(2, axl("fix", tmp.resolve("Missing.axl").toString()));
    }

    @Test
    void fixMigratesAParenthesizedIdentityCheckInEquals(@TempDir Path tmp) throws Exception {
        String text = """
                package app
                class Key(val id: Int) {
                    fn equals(other: Object?) -> Boolean {
                        if (((this /* same object */)) == other) { return true }
                        return other is Key && id == other.id
                    }
                    fn hashCode() -> Int = id
                }
                """;
        Path file = Files.writeString(tmp.resolve("Key.axl"), text);
        assertEquals(1, axl("fix", "--check", file.toString()), err.toString());
        assertEquals(text, Files.readString(file));
        assertEquals(0, axl("fix", file.toString()), err.toString());
        assertEquals(text.replace(")) == other", ")) === other"), Files.readString(file));
        assertEquals(0, axl("check", tmp.toString()), err.toString());
        out.reset();
        assertEquals(0, axl("fix", "--check", file.toString()), err.toString());
        assertEquals("", out.toString());
    }

    @Test
    void fmtLeavesFilesWithSyntaxErrorsAndReportsThem(@TempDir Path tmp) throws Exception {
        Path broken = Files.writeString(tmp.resolve("Broken.axl"), "package app\nfn f( {\n");
        assertEquals(1, axl("fmt", broken.toString()));
        assertEquals("package app\nfn f( {\n", Files.readString(broken));
        assertTrue(err.toString().contains("Broken.axl:2:"), err.toString());
        assertEquals(2, axl("fmt", tmp.resolve("Missing.axl").toString()));
    }

    @Test
    void fmtFormatsStandardInputToStandardOutput() {
        assertEquals(0, axlWithInput("package app\nval x=1\n", "fmt", "-"), err.toString());
        assertEquals("package app\n\nval x = 1\n", out.toString(StandardCharsets.UTF_8));

        out.reset();
        assertEquals(1, axlWithInput("package app\nval x=1\n", "fmt", "--check", "-"), err.toString());
        assertEquals("<stdin>\n", out.toString(StandardCharsets.UTF_8).replace("\r\n", "\n"));

        out.reset();
        assertEquals(1, axlWithInput("package app\nval x = (\n", "fmt", "-"));
        assertEquals("package app\nval x = (\n", out.toString(StandardCharsets.UTF_8));
        assertTrue(err.toString().contains("<stdin>:"), err.toString());
    }

    private int axlWithInput(String input, String... args) {
        InputStream originalIn = System.in;
        System.setIn(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
        try {
            return axl(args);
        } finally {
            System.setIn(originalIn);
        }
    }

    @Test
    void runExplainsThatMainTakesNoParameters(@TempDir Path tmp) throws Exception {
        Path file = Files.writeString(tmp.resolve("Main.axl"),
                "package app\n\nimport java.util.List\n\nfn main(args: List<String>) {\n    println(args)\n}\n");
        assertEquals(1, axl("run", "--no-null-checks", file.toString()));
        assertTrue(err.toString().contains("`fn main` must have no parameters"), err.toString());
    }

    @Test
    void runExplainsThatMainTakesNoResultType(@TempDir Path tmp) throws Exception {
        Path file = Files.writeString(tmp.resolve("Main.axl"),
                "package app\n\nfn main() -> Int {\n    println(\"hi\")\n    return 5\n}\n");
        assertEquals(1, axl("run", "--no-null-checks", file.toString()));
        assertTrue(err.toString().contains("`fn main` must have no result type"), err.toString());
        assertFalse(err.toString().contains("must have no parameters"), err.toString());
    }

    @Test
    void runKeepsItsClassesUntilALaterRunFindsThemUnused() throws Exception {
        Path finished = Files.createTempDirectory(WorkDirectories.RUN);
        Files.createFile(finished.resolve(".lock"));
        Path running = WorkDirectories.create(WorkDirectories.RUN);
        assertTrue(Files.notExists(finished));
        WorkDirectories.create(WorkDirectories.RUN);
        assertTrue(Files.exists(running));
    }

    @Test
    void severalProcessesMayDeleteTheSameDirectory(@TempDir Path tmp) throws Exception {
        for (int round = 0; round < 20; round++) {
            Path dir = Files.createDirectories(tmp.resolve("work" + round + "/classes"));
            for (int i = 0; i < 200; i++) {
                Files.createFile(dir.resolve("F" + i + ".class"));
            }
            List<Thread> threads = new ArrayList<>();
            List<Throwable> failures = new CopyOnWriteArrayList<>();
            for (int t = 0; t < 4; t++) {
                Thread thread = new Thread(() -> Paths.deleteRecursively(dir.getParent()));
                thread.setUncaughtExceptionHandler((th, e) -> failures.add(e));
                threads.add(thread);
                thread.start();
            }
            for (Thread thread : threads) {
                thread.join();
            }
            assertEquals(List.of(), failures);
            assertTrue(Files.notExists(dir.getParent()));
        }
    }

    @Test
    void aWorkDirectoryBeingCreatedIsNotDeleted() throws Exception {
        Path creating = Files.createTempDirectory(WorkDirectories.RUN);
        Files.createFile(creating.resolve(".lock.new"));
        Path created = WorkDirectories.create(WorkDirectories.RUN);
        assertTrue(Files.exists(creating));
        assertTrue(Files.exists(created.resolve(".lock")));
        assertTrue(Files.notExists(created.resolve(".lock.new")));
        assertTrue(WorkDirectories.holds(created));
        Paths.deleteRecursively(creating);
    }

    @Test
    void missingFilesWithGarbledNamesGetTheLocaleHint() {
        String encoding = System.getProperty("sun.jnu.encoding");
        System.setProperty("sun.jnu.encoding", "ANSI_X3.4-1968");
        try {
            String message = Main.withEncodingHint("axl: no such file: ??n??/A.axl", "??n??/A.axl");
            assertEquals(File.separatorChar == '/', message.contains("LANG=C.UTF-8"), message);
        } finally {
            System.setProperty("sun.jnu.encoding", encoding);
        }
        assertEquals("axl: no such file: A.axl", Main.withEncodingHint("axl: no such file: A.axl", "A.axl"));
    }

    @Test
    void setupExplainsWhereTheLibrariesComeFromWithoutABundledRepository() {
        assertEquals(1, axl("setup"));
        assertTrue(err.toString().contains("publishToMavenLocal"), err.toString());
    }

    @Test
    void setupRejectsABlankRepository() {
        assertEquals(2, axl("setup", "--repository", ""));
        assertTrue(err.toString().contains("--repository needs a directory"), err.toString());
    }

    @Test
    void setupCopiesTheBundledRepositoryOverOlderFiles(@TempDir Path tmp) throws Exception {
        Path bundled = Files.createDirectories(tmp.resolve("bundled/org/axl/axl-runtime/0.1.0"));
        Files.writeString(bundled.resolve("axl-runtime-0.1.0.pom"), "new");
        Path old = Files.createDirectories(tmp.resolve("m2/org/axl/axl-runtime/0.1.0")).resolve("axl-runtime-0.1.0.pom");
        Files.writeString(old, "old");
        assertEquals(1, SetupCommand.copy(tmp.resolve("bundled"), tmp.resolve("m2")));
        assertEquals("new", Files.readString(old));
    }

    @Test
    void checkShowsWarningsOfHandWrittenJavaOnlyWithCheckJava(@TempDir Path tmp) throws Exception {
        Files.createDirectories(tmp.resolve("app"));
        Files.writeString(tmp.resolve("app/Main.axl"), "package app\n\nfn main() {\n    val s: String? = J.name()\n"
                + "    println(J.f(s.length()))\n}\n");
        Files.writeString(tmp.resolve("app/J.java"), "package app;\n\nclass J {\n    static int f(int x) {\n"
                + "        int it = 5;\n        return x;\n    }\n\n    static String name() {\n        return \"j\";\n    }\n}\n");
        assertEquals(1, axl("check", tmp.toString()), err.toString());
        String printed = out.toString(StandardCharsets.UTF_8) + err;
        assertTrue(printed.contains("Main.axl:5:19: error: value `s` may be null"), printed);
        assertFalse(printed.contains("J.java"), printed);

        out.reset();
        assertEquals(1, axl("check", "--check-java", tmp.toString()), err.toString());
        printed = out.toString(StandardCharsets.UTF_8) + err;
        assertTrue(printed.contains("Main.axl:5:19: error: value `s` may be null"), printed);
        assertTrue(printed.contains("J.java:5:13: warning: [UnusedVariable]"), printed);

        out.reset();
        Path classes = tmp.resolve("out");
        assertEquals(1, axl("build", tmp.toString(), "-d", classes.toString()), err.toString());
        assertFalse((out.toString(StandardCharsets.UTF_8) + err).contains("J.java"), out.toString() + err);
        err.reset();
        assertEquals(1, axl("build", "--check-java", tmp.toString(), "-d", classes.toString()), err.toString());
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("J.java:5:13: warning: [UnusedVariable]"), err.toString());
        err.reset();
        assertEquals(1, axl("run", "--check-java", tmp.resolve("app/Main.axl").toString()), err.toString());
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("J.java:5:13: warning: [UnusedVariable]"), err.toString());
    }

    @Test
    void checkReportsJavacErrorsOfHandWrittenJava(@TempDir Path tmp) throws Exception {
        Files.createDirectories(tmp.resolve("app"));
        Files.writeString(tmp.resolve("app/Main.axl"), "package app\n\nfn main() {\n    println(J.f(1))\n}\n");
        Files.writeString(tmp.resolve("app/J.java"), "package app;\n\nclass J {\n    static int f(int x) {\n"
                + "        return \"x\";\n    }\n}\n");
        assertEquals(1, axl("check", tmp.toString()), err.toString());
        String printed = out.toString(StandardCharsets.UTF_8) + err;
        assertTrue(printed.contains("J.java:5:16: error: incompatible types"), printed);
    }

    @Test
    void checkDeletesDirectoriesLeftByAKilledCheck(@TempDir Path tmp) throws Exception {
        Path killed = Files.createTempDirectory(WorkDirectories.CHECK);
        Files.createFile(killed.resolve(".lock"));
        Files.writeString(tmp.resolve("Main.axl"), "package app\n\nfn main() {\n    println(1)\n}\n");
        assertEquals(0, axl("check", tmp.toString(), "--no-null-checks"), out.toString());
        assertTrue(Files.notExists(killed));
    }

    @Test
    void workDirectoriesOfOtherRunsAreNotSources() throws Exception {
        Path run = WorkDirectories.create(WorkDirectories.RUN);
        Path check = WorkDirectories.create(WorkDirectories.CHECK);
        assertTrue(Paths.isInWorkDirectory(run.resolve("generated/app/Main.java")));
        assertTrue(Paths.isInWorkDirectory(check.resolve("generated/Main.java")));
        WorkDirectories.delete(check);
        assertTrue(!Paths.isInWorkDirectory(Paths.TEMP.resolve("axl-check7/generated/Main.java")));
        assertTrue(!Paths.isInWorkDirectory(Paths.TEMP.resolve("app/Main.axl")));
        assertTrue(!Paths.isInWorkDirectory(Path.of("src/axl-run1/Main.axl")));
    }

    @Test
    void checksSourcesInATemporaryDirectoryNamedLikeAWorkDirectory() throws Exception {
        Path dir = Files.createTempDirectory(WorkDirectories.CHECK + "s-");
        Files.writeString(dir.resolve("Bad.axl"), "package app\n\nfn f() -> Int = \"x\"\n");
        try {
            assertEquals(1, axl("check", dir.toString(), "--no-null-checks"));
            assertTrue(out.toString(StandardCharsets.UTF_8).contains("Bad.axl:3:"), out.toString());
        } finally {
            Paths.deleteRecursively(dir);
        }
    }

    @Test
    void buildWritesClassesSourcesAndLineMaps(@TempDir Path tmp) {
        int exit = axl("build", CASES.resolve("hello/src").toString(), "-d", tmp.resolve("classes").toString(),
                "-s", tmp.resolve("gen").toString());
        assertEquals(0, exit, err.toString());
        assertTrue(Files.exists(tmp.resolve("classes/util/Parse.class")));
        assertTrue(Files.exists(tmp.resolve("gen/util/Parse.java")));
        assertTrue(Files.exists(tmp.resolve("gen/util/Parse.axlmap")));
    }

    @Test
    void buildReportsErrorsOnAxlLines(@TempDir Path tmp) {
        int exit = axl("build", CASES.resolve("javac_error_mapping/src").toString(), "-d", tmp.toString());
        assertEquals(1, exit);
        String message = err.toString(StandardCharsets.UTF_8).strip();
        assertTrue(message.endsWith("Main.axl:6:22: error: `greeting` of type `String` has no method `lenght()`; did you mean `length`? [AXL100]"), message);
    }

    @Test
    void runShowsAxlLinesInStackTraces(@TempDir Path tmp) throws Exception {
        Path main = Files.createDirectories(tmp.resolve("app")).resolve("Main.axl");
        Files.writeString(main, "package app\n\nfn main() {\n    println(Integer.parseInt(\"x\"))\n}\n");
        assertEquals(1, axl("run", main.toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("at app.Main.main(Main.axl:4)"), err.toString());
    }

    @Test
    void runReportsCircularCauses(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("app"));
        Path main = Files.writeString(app.resolve("Main.axl"), "package app\n\nfn main() { Events.publish() }\n");
        Files.writeString(app.resolve("Events.java"), """
                package app;
                public class Events {
                    public static void publish() {
                        var failure = new IllegalStateException("publish failed") {
                            private int reads;
                            @Override public Throwable getCause() {
                                // Bound the test even if the launcher loops again.
                                if (++reads > 10) throw new AssertionError("cause loop");
                                return super.getCause();
                            }
                        };
                        failure.initCause(new IllegalArgumentException("bad event", failure));
                        throw failure;
                    }
                }
                """);
        assertEquals(1, axl("run", main.toString()), err.toString());
        String trace = err.toString(StandardCharsets.UTF_8);
        assertTrue(trace.contains("at app.Main.main(Main.axl:3)"), trace);
        assertTrue(trace.contains("Caused by: java.lang.IllegalArgumentException: bad event"), trace);
        assertTrue(trace.contains("[CIRCULAR REFERENCE:"), trace);
        assertFalse(trace.contains("RunCommand") || trace.contains("picocli"), trace);
    }

    @Test
    void runKeepsProgramReflectionAndTrimsSuppressedExceptions(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("app"));
        Path main = Files.writeString(app.resolve("Main.axl"), """
                package app

                fn main() { Events.publish() }
                fn listener() { println(Integer.parseInt("bad event")) }
                """);
        Files.writeString(app.resolve("Events.java"), """
                package app;
                public class Events implements AutoCloseable {
                    public static void publish() {
                        try (var events = new Events()) {
                            Main.class.getMethod("listener").invoke(null);
                        } catch (ReflectiveOperationException e) {
                            throw new IllegalStateException("publish failed", e);
                        }
                    }
                    public void close() { throw new IllegalStateException("close failed"); }
                }
                """);
        assertEquals(1, axl("run", main.toString()), err.toString());
        String trace = err.toString(StandardCharsets.UTF_8);
        assertTrue(trace.contains("at app.Main.main(Main.axl:3)"), trace);
        assertTrue(trace.contains("at app.Main.listener(Main.axl:4)"), trace);
        assertTrue(trace.contains("Suppressed: java.lang.IllegalStateException: close failed"), trace);
        assertTrue(trace.contains("at app.Events.close(Events.java:"), trace);
        assertTrue(trace.contains("java.lang.reflect.Method.invoke("), trace);
        assertTrue(trace.contains("at app.Events.publish(Events.java:5)"), trace);
        assertFalse(trace.contains("RunCommand") || trace.contains("picocli"), trace);
    }

    @Test
    void runKeepsReflectionOnAWorkerWithoutLauncherFrames(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("app"));
        Path main = Files.writeString(app.resolve("Main.axl"), """
                package app

                fn main() { Dispatch.run() }
                fn consume() { println(Integer.parseInt("missing")) }
                """);
        Files.writeString(app.resolve("Dispatch.java"), """
                package app;
                import java.util.concurrent.FutureTask;
                public class Dispatch {
                    public static void run() {
                        var job = new FutureTask<>(() -> Main.class.getMethod("consume").invoke(null));
                        Thread.ofPlatform().start(job);
                        try { job.get(); }
                        catch (Exception e) { throw new IllegalStateException("job failed", e); }
                    }
                }
                """);
        assertEquals(1, axl("run", main.toString()), err.toString());
        String trace = err.toString(StandardCharsets.UTF_8);
        assertTrue(trace.contains("at app.Main.consume(Main.axl:4)"), trace);
        assertTrue(trace.contains("java.lang.reflect.Method.invoke("), trace);
        assertTrue(trace.contains("java.util.concurrent.FutureTask.run("), trace);
        assertFalse(trace.contains("RunCommand") || trace.contains("picocli"), trace);
    }

    @Test
    void buildMakesPlainStackTracesNameAxlFilesAndLines(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Main.axl"),
                "package app\n\nfn parse(s: String) -> Int = Integer.parseInt(s)\n\nfn main() {\n    println(\"start\")\n    println(parse(\"x\"))\n}\n");
        assertEquals(0, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("classes").toString(),
                "-s", tmp.resolve("gen").toString()), err.toString());

        String trace = runJava(tmp.resolve("classes"), "app.Main");
        assertTrue(trace.contains("java.lang.NumberFormatException: For input string: \"x\""), trace);
        assertTrue(trace.contains("at app.Main.parse(Main.axl:3)"), trace);
        assertTrue(trace.contains("at app.Main.main(Main.axl:7)"), trace);
        assertTrue(!trace.contains("Main.java"), trace);
    }

    @Test
    void buildWithoutSmapKeepsGeneratedJavaLines(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Main.axl"),
                "package app\n\nfn main() {\n    println(Integer.parseInt(\"x\"))\n}\n");
        assertEquals(0, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("classes").toString(),
                "-s", tmp.resolve("gen").toString(), "--no-smap"), err.toString());

        String trace = runJava(tmp.resolve("classes"), "app.Main");
        assertTrue(trace.contains("at app.Main.main(Main.java:"), trace);
        assertTrue(!trace.contains("Main.axl"), trace);

        // Such a trace is what `axl retrace` is for.
        Path file = Files.writeString(tmp.resolve("trace.txt"), trace);
        out.reset();
        assertEquals(0, axl("retrace", "--map-dir", tmp.resolve("gen").toString(), file.toString()));
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("at app.Main.main(Main.axl:4)"), out.toString());
    }

    @Test
    void buildChecksParametersAJavaCallerPassesNullFor(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Main.axl"), "package app\n\nfn greet(\n    name: String\n) -> String = \"hi \" + name\n");
        Files.writeString(src.resolve("Caller.java"),
                "package app;\n\npublic class Caller {\n    public static void main(String[] args) {\n        Main.greet(null);\n    }\n}\n");
        assertEquals(0, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("classes").toString(),
                "-s", tmp.resolve("gen").toString()), err.toString());

        String trace = runJava(tmp.resolve("classes"), "app.Caller").replace("\r\n", "\n");
        assertTrue(trace.contains("java.lang.NullPointerException: parameter name of Main.greet must not be null\n"
                + "\tat app.Main.greet(Main.axl:3)\n\tat app.Caller.main(Caller.java:5)"), trace);

        assertEquals(0, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("unchecked").toString(),
                "-s", tmp.resolve("unchecked-gen").toString(), "--no-param-checks"), err.toString());
        assertFalse(Files.readString(tmp.resolve("unchecked-gen/app/Main.java")).contains("Nulls.param"));
        assertTrue(Files.readString(tmp.resolve("gen/app/Main.java")).contains("Nulls.param(name, \"name\");"));
    }

    @Test
    void buildLeavesClassesOpenForTheAnnotationsOfAllOpen(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Main.axl"), "package app\n\n@Proxied\nclass Service {\n    fn name() -> String = \"s\"\n}\n");
        Files.writeString(src.resolve("Proxied.java"), "package app;\n\n"
                + "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\npublic @interface Proxied {}\n");
        assertEquals(0, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("final").toString(),
                "-s", tmp.resolve("final-gen").toString()), err.toString());
        assertTrue(Files.readString(tmp.resolve("final-gen/app/Main.java")).contains("@Proxied public static final class Service"));
        assertEquals(0, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("open").toString(),
                "-s", tmp.resolve("open-gen").toString(), "--all-open", "app.Proxied,app.Other"), err.toString());
        assertTrue(Files.readString(tmp.resolve("open-gen/app/Main.java")).contains("@Proxied public static class Service"));
    }

    @Test
    void retraceLeavesTracesThatNameAxlFilesAsTheyAre(@TempDir Path tmp) throws Exception {
        assertEquals(0, axl("build", CASES.resolve("hello/src").toString(), "-d", tmp.resolve("classes").toString(),
                "-s", tmp.resolve("gen").toString()));
        String trace = "java.lang.IllegalStateException\n\tat util.Parse.doubled(Parse.axl:9)\n";
        Path file = Files.writeString(tmp.resolve("trace.txt"), trace);
        out.reset();
        assertEquals(0, axl("retrace", "--map-dir", tmp.resolve("gen").toString(), "--classpath",
                tmp.resolve("classes").toString(), file.toString()));
        assertEquals(trace, out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void retraceRewritesFramesFromClassesWithAnOlderSmap(@TempDir Path tmp) throws Exception {
        assertEquals(0, axl("build", CASES.resolve("hello/src").toString(), "-d", tmp.resolve("classes").toString(),
                "-s", tmp.resolve("gen").toString(), "--no-smap"));
        // What earlier versions of the build added: the SMAP only, with the Java lines kept.
        LineMap lineMap = LineMap.fromJson(Files.readString(tmp.resolve("gen/util/Parse.axlmap")));
        Path parse = tmp.resolve("classes/util/Parse.class");
        Files.write(parse, SmapInjector.withSmap(Files.readAllBytes(parse), Smap.of(lineMap, "Parse.java").format()));
        Path trace = tmp.resolve("trace.txt");
        Files.writeString(trace, "java.lang.IllegalStateException\n\tat util.Parse.doubled(Parse.java:16)\n");
        out.reset();
        assertEquals(0, axl("retrace", "--classpath", tmp.resolve("classes").toString(), trace.toString()));
        assertEquals("java.lang.IllegalStateException\n\tat util.Parse.doubled(Parse.axl:9)\n",
                out.toString(StandardCharsets.UTF_8));
    }

    /** Runs a class in its own JVM, as `java -cp` would, and returns what it printed to standard error. */
    private static String runJava(Path classes, String mainClass) throws Exception {
        String classpath = classes + File.pathSeparator + RuntimeClasspath.entries().getFirst();
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", classpath, mainClass)
                .redirectErrorStream(false)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(1, process.waitFor(), stderr);
        return stderr;
    }

    @Test
    void retraceNamesAJarItCannotRead(@TempDir Path tmp) throws Exception {
        Path jar = Files.writeString(tmp.resolve("bad.jar"), "not a jar");
        Path trace = Files.writeString(tmp.resolve("trace.txt"), "\tat app.Main.main(Main.java:3)\n");
        assertEquals(2, axl("retrace", "-cp", jar.toString(), trace.toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).startsWith("axl: " + jar + ": "), err.toString());
    }

    @Test
    void checkReportsErrorsOfSeveralSourceDirectories(@TempDir Path tmp) throws Exception {
        Path axl = Files.createDirectories(tmp.resolve("axl/app"));
        Path java = Files.createDirectories(tmp.resolve("java/app"));
        Files.writeString(java.resolve("Names.java"), "package app;\npublic class Names { public static String name() { return \"x\"; } }\n");
        Files.writeString(axl.resolve("Main.axl"), "package app\n\nfn main() {\n    val n: String? = null\n    println(n.length() + Names.name())\n}\n");
        assertEquals(1, axl("check", tmp.resolve("axl").toString(), tmp.resolve("java").toString()));
        assertEquals(axl.resolve("Main.axl").toAbsolutePath() + ":5:15: error: value `n` may be null: use `?.`, `?:` or check `if (n != null)` [AXL102]",
                out.toString(StandardCharsets.UTF_8).strip());
    }

    @Test
    void checkShowsPathsWithoutDotDirectories(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(app.resolve("Main.axl"), "package app\n\nfn main() {\n    println(nope)\n}\n");
        assertEquals(1, axl("check", tmp.resolve("src/.").toString(), "--no-null-checks"));
        assertTrue(out.toString(StandardCharsets.UTF_8).startsWith(app.resolve("Main.axl").toAbsolutePath() + ":4:13: "), out.toString());
    }

    @Test
    void checkAndRunShowPathsAsTheCommandLineWritesThem() throws Exception {
        Path dir = Files.createTempDirectory(Files.createDirectories(Path.of("build", "tmp")), "paths");
        try {
            Path app = Files.createDirectories(dir.resolve("src/app"));
            Files.writeString(app.resolve("Main.axl"), "package app\n\nfn main() {\n    println(nope)\n}\n");
            Path main = app.resolve("Main.axl");
            assertEquals(1, axl("check", dir.resolve("src").toString(), "--no-null-checks"));
            assertTrue(out.toString(StandardCharsets.UTF_8).startsWith(main + ":4:13: "), out.toString());
            assertEquals(1, axl("run", main.toString(), "--no-null-checks"));
            assertTrue(err.toString(StandardCharsets.UTF_8).startsWith(main + ":4:13: "), err.toString());
            err.reset();
            assertEquals(1, axl("run", main.toAbsolutePath().toString(), "--no-null-checks"));
            assertTrue(err.toString(StandardCharsets.UTF_8).startsWith(main.toAbsolutePath() + ":4:13: "), err.toString());
        } finally {
            Paths.deleteRecursively(dir);
        }
    }

    @Test
    void checkReadsEachFileOnceWhenSourceDirectoriesOverlap(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(app.resolve("Main.axl"), "package app\n\nfn main() {\n    println(1)\n}\n");
        Path src = tmp.resolve("src");
        assertEquals(0, axl("check", src.toString(), app.toString(), "--no-null-checks"), out.toString());
        assertEquals(0, axl("check", src.toString(), src.resolve(".").toString(), "--no-null-checks"), out.toString());
    }

    @Test
    void strictNullIsOnUnlessTurnedOff(@TempDir Path tmp) {
        String src = CASES.resolve("strict_null_errors/src").toString();
        assertEquals(1, axl("build", src, "-d", tmp.resolve("strict").toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("Main.axl:9:18: error: `name` may be null"), err.toString());
        // Scripts written when it had to be asked for keep working.
        assertEquals(1, axl("build", src, "-d", tmp.resolve("asked").toString(), "--strict-null"));
        assertEquals(0, axl("build", src, "-d", tmp.resolve("lenient").toString(), "--no-strict-null"), err.toString());
    }

    @Test
    void strictNullTrustsThePackagesOfTrust(@TempDir Path tmp) throws Exception {
        Path jar = libraryJar(tmp);
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Main.axl"), "package app\n\nimport lib.Greeter\n\n"
                + "fn name(s: Spec) -> String = s.name()\n\nfn greeting() -> String = Greeter.greet(\"Ann\")\n");
        // The build's own Java is trusted, a library's only when the build says so.
        Files.writeString(src.resolve("Spec.java"), "package app;\n\npublic class Spec {\n"
                + "    public String name() {\n        return \"s\";\n    }\n}\n");
        assertEquals(1, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("strict").toString(), "-cp", jar.toString()));
        String printed = out.toString(StandardCharsets.UTF_8) + err;
        assertTrue(printed.contains("Main.axl:7:"), printed);
        assertFalse(printed.contains("Main.axl:5:"), printed);
        assertEquals(0, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("trusted").toString(), "-cp", jar.toString(),
                "--trust", "org.other,lib"), err.toString());
    }

    @Test
    void rejectsMissingSourceDirectoriesAndFiles(@TempDir Path tmp) throws Exception {
        assertEquals(2, axl("build", tmp.resolve("missing").toString(), "-d", tmp.resolve("out").toString()));
        assertEquals(2, axl("check", tmp.resolve("missing").toString()));
        assertEquals(2, axl("run", tmp.resolve("Missing.axl").toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("axl: no such directory: "), err.toString());
    }

    @Test
    void rejectsDirectoriesWithoutSourcesAndFilesGivenAsSourceDirectory(@TempDir Path tmp) throws Exception {
        Path empty = Files.createDirectories(tmp.resolve("empty"));
        assertEquals(2, axl("check", empty.toString()));
        assertEquals(2, axl("build", empty.toString(), "-d", tmp.resolve("out").toString()));
        Path file = Files.writeString(Files.createDirectories(tmp.resolve("src/app")).resolve("Main.axl"), "package app\n");
        assertEquals(2, axl("check", file.toString()));
        String printed = err.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("axl: no .axl or .java files in " + empty), printed);
        assertTrue(printed.contains("axl: not a directory: " + file + "; give the source directory that holds the package "
                + "directories, such as src"), printed);
    }

    @Test
    void sourceSuffixesOnDirectoriesDoNotCountAsFiles(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectory(tmp.resolve("src"));
        Files.createDirectory(src.resolve("generated.java"));
        assertEquals(2, axl("check", src.toString()));
        Files.createDirectory(src.resolve("empty.axl"));
        assertEquals(2, axl("build", src.toString(), "-d", tmp.resolve("out").toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("axl: no .axl or .java files in " + src));
        Files.writeString(Files.createDirectory(src.resolve("app")).resolve("Main.axl"), "package app\n\nfn answer() -> Int = 42\n");
        assertEquals(0, axl("check", src.toString()), err.toString());
    }

    @Test
    void warnsAboutASourceDirectoryOneLevelTooDeep(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(app.resolve("Main.axl"), "package app\n\nfn main() {\n    println(1)\n}\n");
        assertEquals(0, axl("check", app.toString()));
        String printed = err.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("axl: warning: " + app.resolve("Main.axl") + " is in package `app`; give the source "
                + "directory that holds its package directories, such as " + tmp.resolve("src")), printed);
    }

    @Test
    void reportsUnusableOutputDirectoriesAndNonUtf8Sources(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(app.resolve("Main.axl"), "package app\n\nfn main() {\n    println(1)\n}\n");
        Path file = Files.writeString(tmp.resolve("file"), "");
        assertEquals(2, axl("build", tmp.resolve("src").toString(), "-d", file.resolve("classes").toString(),
                "-s", tmp.resolve("gen").toString(), "--no-null-checks"));
        assertTrue(err.toString(StandardCharsets.UTF_8).startsWith("axl: "), err.toString());

        Files.write(app.resolve("Main.axl"), new byte[] {'f', 'n', ' ', (byte) 0xff});
        err.reset();
        assertEquals(2, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("out").toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("Main.axl is not UTF-8 text"), err.toString());
        err.reset();
        assertEquals(2, axl("run", app.resolve("Main.axl").toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("Main.axl is not UTF-8 text"), err.toString());
    }

    @Test
    void failsOnJavaSourcesThatAreNotUtf8(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        byte[] text = "package app;\nclass L { String s = \"\u00e9\"; }\n".getBytes(StandardCharsets.ISO_8859_1);
        Files.write(app.resolve("L.java"), text);
        assertEquals(1, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("out").toString(), "--no-null-checks"));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("unmappable character"), err.toString());
        assertEquals(1, axl("check", tmp.resolve("src").toString(), "--no-null-checks"));
    }

    @Test
    void runReportsAMissingMainAndInitializerFailures(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("app"));
        Files.writeString(app.resolve("Lib.axl"), "package app\n\nfn f() = println(1)\n");
        assertEquals(1, axl("run", app.resolve("Lib.axl").toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("has no `fn main()`"), err.toString());

        Files.writeString(app.resolve("Init.axl"), "package app\n\nval limit: Int = Integer.parseInt(\"zz\")\n\nfn main() {\n    println(limit)\n}\n");
        err.reset();
        assertEquals(1, axl("run", app.resolve("Init.axl").toString()));
        String trace = err.toString(StandardCharsets.UTF_8);
        assertTrue(trace.contains("at app.Init.<clinit>(Init.axl:3)"), trace);
        assertTrue(!trace.contains("picocli") && !trace.contains("RunCommand"), trace);
    }

    @Test
    void buildsAndRunsMutuallyDependentSourceTrees(@TempDir Path tmp) throws Exception {
        Path axlRoot = Files.createDirectories(tmp.resolve("src/main/axl"));
        Path javaRoot = Files.createDirectories(tmp.resolve("src/main/java"));
        Path common = Files.createDirectories(tmp.resolve("shared sources"));
        Path program = Files.createDirectories(axlRoot.resolve("billing")).resolve("Invoice.axl");
        Files.writeString(program, """
                package billing

                fn total(cents: Int, count: Int) -> Int = cents * count

                fn main() {
                    println(Receipt.render(125, 3))
                    println(java.util.Arrays.toString(args))
                }
                """);
        Files.writeString(Files.createDirectories(common.resolve("billing")).resolve("Units.axl"),
                "package billing\n\nfn unit() -> String = \"cents\"\n");
        Files.writeString(Files.createDirectories(javaRoot.resolve("billing")).resolve("Receipt.java"), """
                package billing;
                import org.jspecify.annotations.NullMarked;
                @NullMarked public final class Receipt {
                    public static String render(int price, int count) {
                        return "total " + Invoice.total(price, count) + " " + Units.unit();
                    }
                }
                """);
        Path generated = tmp.resolve("generated");
        Path classes = tmp.resolve("classes");
        assertEquals(0, axl("build", axlRoot.toString(), javaRoot.toString(), common.toString(), "-s", generated.toString(),
                "-d", classes.toString()), err.toString());
        for (String name : List.of("Invoice", "Receipt", "Units")) {
            assertTrue(Files.isRegularFile(classes.resolve("billing/" + name + ".class")), name);
        }
        assertEquals("billing/Units.axl", LineMap.fromJson(Files.readString(generated.resolve("billing/Units.axlmap"))).source());
        assertEquals(0, axl("run", "--source-dir", javaRoot.toString(), "--source-dir", common.toString(),
                program.toString(), "--source-dir", "test", "--", "--currency", "EUR"), err.toString());
        assertEquals("total 375 cents\n[--source-dir, test, --, --currency, EUR]\n", out.toString().replace("\r\n", "\n"));
        assertFalse(err.toString().contains("AXL014"), err.toString());
    }

    @Test
    void runsAnExplicitNestedSourceTree(@TempDir Path tmp) throws Exception {
        Path root = Files.createDirectories(tmp.resolve("src"));
        Path more = Files.createDirectories(root.resolve("extras"));
        Path program = Files.createDirectories(root.resolve("app")).resolve("Main.axl");
        Files.writeString(program, "package app\n\nfn main() { println(Helper.message()) }\n");
        Files.writeString(Files.createDirectories(more.resolve("app")).resolve("Helper.axl"),
                "package app\n\nfn message() -> String = \"two roots\"\n");
        assertEquals(0, axl("run", "--verbose", "--source-dir", more.toString(), program.toString()), err.toString());
        assertEquals("two roots", out.toString().strip());
        assertFalse(err.toString().contains("not compiled"), err.toString());
        assertFalse(err.toString().contains("AXL014"), err.toString());
    }

    @Test
    void reportsMissingAdditionalSourceDirectories(@TempDir Path tmp) throws Exception {
        Path main = tmp.resolve("Main.axl");
        Files.writeString(main, "fn main() { println(1) }\n");
        String missing = tmp.resolve("missing").toString();
        assertEquals(2, axl("run", "--source-dir", missing, main.toString()));
        assertTrue(err.toString().contains("no such directory: " + missing), err.toString());
        err.reset();
        assertEquals(2, axl("build", tmp.toString(), missing, "-d", tmp.resolve("classes").toString()));
        assertTrue(err.toString().contains("no such directory: " + missing), err.toString());
        assertTrue(Files.notExists(tmp.resolve("classes")));
    }

    @Test
    void buildTracksTheSameRootsInEitherOrder(@TempDir Path tmp) throws Exception {
        Path one = Files.createDirectories(tmp.resolve("one/app"));
        Path two = Files.createDirectories(tmp.resolve("two/app"));
        Path old = two.resolve("Old.axl");
        Files.writeString(one.resolve("Main.axl"), "package app\n\nfn main() { println(1) }\n");
        Files.writeString(old, "package app\n\nclass Box(val v: Int)\n");
        Path out = tmp.resolve("out");
        String first = one.getParent().toString();
        String second = two.getParent().toString();
        assertEquals(0, axl("build", first, second, "-d", out.toString()), err.toString());
        assertTrue(Files.exists(out.resolve("app/Old$Box.class")));
        Files.move(old, one.resolve("Old.axl"));
        assertEquals(0, axl("build", second, first, "-d", out.toString()), err.toString());
        assertTrue(Files.exists(out.resolve("app/Old$Box.class")));
        Files.delete(one.resolve("Old.axl"));
        assertEquals(0, axl("build", first, second, first, "-d", out.toString()), err.toString());
        for (String name : List.of("Old.class", "Old$Box.class", "Old.java", "Old.axlmap")) {
            assertTrue(Files.notExists(out.resolve("app").resolve(name)), name);
        }
        assertTrue(Files.exists(out.resolve("app/Main.class")));
    }

    @Test
    void buildProtectsJavaWhenGeneratingIntoAnotherRoot(@TempDir Path tmp) throws Exception {
        Path axl = Files.createDirectories(tmp.resolve("axl/app"));
        Path java = Files.createDirectories(tmp.resolve("java/app"));
        String[] build = {"build", axl.getParent().toString(), java.getParent().toString(),
                "-s", java.getParent().toString(), "-d", tmp.resolve("classes").toString()};
        String original = "package app;\npublic class Bill { public static int original() { return 23; } }\n";
        Path bill = java.resolve("Bill.java");
        Files.writeString(bill, original);
        Files.writeString(axl.resolve("Bill.axl"), "package app\n\nfn total() -> Int = 24\n");
        assertEquals(1, axl(build));
        assertTrue(err.toString().contains("AXL015"), err.toString());
        assertEquals(original, Files.readString(bill));
        assertTrue(Files.notExists(java.resolve("Bill.axlmap")));

        Files.delete(bill);
        Files.writeString(axl.resolve("Old.axl"), "package app\n\nfn previous() -> Int = 23\n");
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.exists(java.resolve("Old.java")));
        Files.writeString(bill, original);
        assertEquals(1, axl(build));
        assertEquals(original, Files.readString(bill));
        Path added = Files.createDirectories(tmp.resolve("empty"));
        assertEquals(1, axl("build", axl.getParent().toString(), java.getParent().toString(), added.toString(),
                "-s", java.getParent().toString(), "-d", tmp.resolve("classes").toString()));
        assertEquals(original, Files.readString(bill));
        Files.delete(axl.resolve("Old.axl"));
        Files.delete(axl.resolve("Bill.axl"));
        assertEquals(0, axl("build", axl.getParent().toString(), java.getParent().toString(), added.toString(),
                "-s", java.getParent().toString(), "-d", tmp.resolve("classes").toString()), err.toString());
        assertEquals(original, Files.readString(bill));
        assertTrue(Files.notExists(java.resolve("Bill.axlmap")));
        assertTrue(Files.notExists(java.resolve("Old.java")));
        assertTrue(Files.notExists(tmp.resolve("classes/app/Old.class")));
    }

    @Test
    void buildProtectsEditsUnderANestedOutputDirectory(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("axl/app"));
        Path other = Files.createDirectories(tmp.resolve("java"));
        Path generated = other.resolve("gen");
        String[] build = {"build", src.getParent().toString(), other.toString(),
                "-s", generated.toString(), "-d", tmp.resolve("classes").toString()};
        Files.writeString(src.resolve("Main.axl"), "package app\n\nfn main() { println(1) }\n");
        Files.writeString(src.resolve("Bill.axl"), "package app\n\nfn total() -> Int = 24\n");
        assertEquals(0, axl(build), err.toString());
        Path bill = generated.resolve("app/Bill.java");
        String original = "package app;\npublic class Bill {}\n";
        Files.writeString(bill, original);
        Files.delete(src.resolve("Bill.axl"));
        assertEquals(0, axl(build), err.toString());
        assertEquals(original, Files.readString(bill));
        assertTrue(Files.notExists(generated.resolve("app/Bill.axlmap")));
        assertTrue(Files.notExists(tmp.resolve("classes/app/Bill.class")));
    }

    @Test
    void buildProtectsTheTargetOfAJavaSymlink(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("axl/app"));
        Path other = Files.createDirectories(tmp.resolve("java/app"));
        Path original = tmp.resolve("Original.java");
        String text = "package app;\npublic class Bill {}\n";
        Files.writeString(original, text);
        try {
            Files.createSymbolicLink(other.resolve("Bill.java"), original);
        } catch (UnsupportedOperationException | java.nio.file.FileSystemException e) {
            org.junit.jupiter.api.Assumptions.abort("Cannot create a symbolic link on this filesystem: " + e.getMessage());
        }
        Files.writeString(src.resolve("Bill.axl"), "package app\n\nfn total() -> Int = 24\n");
        assertEquals(1, axl("build", src.getParent().toString(), other.getParent().toString(),
                "-s", other.getParent().toString(), "-d", tmp.resolve("classes").toString()));
        assertTrue(err.toString().contains("AXL015"), err.toString());
        assertEquals(text, Files.readString(original));
        assertTrue(Files.isSymbolicLink(other.resolve("Bill.java")));
    }

    @Test
    void buildIgnoresOutputsInsideTheSourceDirectory(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("app"));
        Files.writeString(app.resolve("Main.axl"), "package app\n\nfn main() {\n    println(1)\n}\n");
        assertEquals(0, axl("build", tmp.toString(), "-d", tmp.resolve("out").toString(), "--no-null-checks"), err.toString());
        Files.move(app.resolve("Main.axl"), app.resolve("Start.axl"));
        Files.writeString(app.resolve("Start.axl"), "package app\n\nfn main() {\n    println(2)\n}\n");
        assertEquals(0, axl("build", tmp.toString(), "-d", tmp.resolve("out").toString(), "--no-null-checks"), err.toString());
    }

    @Test
    void buildRemovesOutputsOfDeletedSourcesOnly(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(app.resolve("Main.axl"), "package app\n\nfn main() {\n    println(1)\n}\n");
        Files.writeString(app.resolve("Old.axl"), "package app\n\nfn x() -> Int = 1\n\nclass Box(val v: Int)\n");
        Path out = tmp.resolve("out");
        String src = tmp.resolve("src").toString();
        assertEquals(0, axl("build", src, "-d", out.toString(), "--no-null-checks"), err.toString());
        assertTrue(Files.exists(out.resolve("app/Old$Box.class")));
        Files.writeString(out.resolve("app/Mine.java"), "user file");
        Files.writeString(out.resolve("app/Mine.axlmap"), "{\"source\": \"app/Elsewhere.axl\", \"lines\": []}");

        Files.delete(app.resolve("Old.axl"));
        assertEquals(0, axl("build", src, "-d", out.toString(), "--no-null-checks"), err.toString());

        for (String name : List.of("Old.class", "Old$Box.class", "Old.java", "Old.axlmap")) {
            assertTrue(Files.notExists(out.resolve("app").resolve(name)), name);
        }
        assertTrue(Files.exists(out.resolve("app/Main.class")));
        assertTrue(Files.exists(out.resolve("app/Mine.java")));
        assertTrue(Files.exists(out.resolve("app/Mine.axlmap")));
    }

    @Test
    void buildRemovesClassesAfterAFailedDraft(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Path offer = src.resolve("Offer.axl");
        Files.writeString(src.resolve("Price.axl"), "package app\n\nfn price() -> Int = 1400\n");
        Files.writeString(offer, "package app\n\nclass Rule(val cents: Int)\n");
        Path classes = tmp.resolve("classes");
        Path generated = tmp.resolve("generated");
        String[] build = {"build", src.getParent().toString(), "-d", classes.toString(), "-s", generated.toString()};
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.exists(classes.resolve("app/Offer$Rule.class")));

        // Same prefix, different source. The failed build also encounters a class that axl never built.
        Path plugin = Files.writeString(tmp.resolve("Offer$Plugin.java"), "package app; class Offer$Plugin {}\n");
        Path other = Files.writeString(tmp.resolve("Other.java"), "package app; class Other {}\n");
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-d", classes.toString(),
                plugin.toString(), other.toString()));
        String broken = "package app\n\nval rate = Missing.rate()\n";
        Files.writeString(offer, broken);
        Files.writeString(src.resolve("Other.axl"), broken);
        assertEquals(1, axl(build));
        assertTrue(err.toString().contains("AXL100"), err.toString());
        assertTrue(Files.notExists(generated.resolve("app/Offer.java")));
        assertEquals(1, axl(build));

        Files.delete(offer);
        Files.delete(src.resolve("Other.axl"));
        String handwritten = "package app; public class Offer {}\n";
        Path java = Files.writeString(generated.resolve("app/Offer.java"), handwritten);
        assertEquals(0, axl(build), err.toString());
        assertEquals(handwritten, Files.readString(java));
        for (String name : List.of("Offer.class", "Offer$Rule.class")) {
            assertTrue(Files.notExists(classes.resolve("app").resolve(name)), name);
        }
        assertTrue(Files.notExists(generated.resolve("app/Offer.axlmap")));
        for (String name : List.of("Price.class", "Other.class", "Offer$Plugin.class")) {
            assertTrue(Files.isRegularFile(classes.resolve("app").resolve(name)), name);
        }
    }

    @Test
    void buildRemovesClassesAfterADuplicateDeclaration(@TempDir Path tmp) throws Exception {
        Path one = Files.createDirectories(tmp.resolve("one/app"));
        Path two = Files.createDirectories(tmp.resolve("two/app"));
        Path offer = Files.writeString(one.resolve("Offer.axl"), "package app\n\nclass Rule(val cents: Int)\n");
        Files.writeString(one.resolve("Price.axl"), "package app\n\nfn price() -> Int = 1400\n");
        Path out = tmp.resolve("out");
        String[] build = {"build", one.getParent().toString(), two.getParent().toString(), "-d", out.toString(), "--no-smap"};
        assertEquals(0, axl("build", one.getParent().toString(), "-d", out.toString(), "--no-smap"), err.toString());
        assertTrue(Files.exists(out.resolve("app/Offer$Rule.class")));
        Path copy = Files.copy(offer, two.resolve("Offer.axl"));
        assertEquals(1, axl(build));
        assertTrue(err.toString().contains("AXL015"), err.toString());
        Files.delete(copy);
        Files.delete(offer);
        assertEquals(0, axl(build), err.toString());
        for (String name : List.of("Offer.class", "Offer$Rule.class", "Offer.java", "Offer.axlmap")) {
            assertTrue(Files.notExists(out.resolve("app").resolve(name)), name);
        }
    }

    @Test
    void buildKeepsReplacementClassesAndClassesInOtherDirectories(@TempDir Path tmp) throws Exception {
        for (String scenario : List.of("different-dir", "replacement")) {
            Path project = tmp.resolve(scenario);
            Path src = Files.createDirectories(project.resolve("src/app"));
            Path offer = Files.writeString(src.resolve("Offer.axl"), "package app\n\nclass Rule(val cents: Int)\n");
            Files.writeString(src.resolve("Price.axl"), "package app\n\nfn price() -> Int = 1400\n");
            Path classes = project.resolve("classes");
            String[] build = {"build", src.getParent().toString(), "-s", project.resolve("generated").toString(),
                    "--no-smap", "-d", classes.toString()};
            assertEquals(0, axl(build), err.toString());
            Path original = classes.resolve("app/Offer.class");
            Path foreign;
            if (scenario.equals("different-dir")) {
                // Even identical bytes in a different output directory belong to another build.
                Path other = Files.createDirectories(project.resolve("other/app"));
                foreign = Files.copy(original, other.resolve("Offer.class"));
                build[build.length - 1] = other.getParent().toString();
            } else {
                Path java = Files.writeString(project.resolve("Offer.java"), "package app; public class Offer {}\n");
                assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-d",
                        classes.toString(), java.toString()));
                foreign = original;
            }
            byte[] expected = Files.readAllBytes(foreign);
            Files.writeString(offer, "package app\n\nval rate = Missing.rate()\n");
            assertEquals(1, axl(build));
            assertTrue(err.toString().contains("AXL100"), err.toString());
            assertTrue(Files.exists(foreign));
            Files.delete(offer);
            assertEquals(0, axl(build), err.toString());
            assertTrue(java.util.Arrays.equals(expected, Files.readAllBytes(foreign)), scenario);
            assertEquals(scenario.equals("different-dir"), Files.exists(classes.resolve("app/Offer$Rule.class")));
        }
    }

    @Test
    void buildIgnoresDamagedClassesWithTheSamePrefix(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Path offer = Files.writeString(src.resolve("Offer.axl"), "package app\n\nclass Rule(val cents: Int)\n");
        Files.writeString(src.resolve("Price.axl"), "package app\n\nfn price() -> Int = 1400\n");
        Path classes = Files.createDirectories(tmp.resolve("out/app"));
        Path other = Files.writeString(classes.resolve("Offer$Plugin.class"), "not a class");
        String root = src.getParent().toString();
        String out = classes.getParent().toString();
        assertEquals(0, axl("build", root, "-d", out, "--no-smap"), err.toString());
        assertEquals(0, axl("build", root, "-d", out), err.toString());
        Files.delete(offer);
        assertEquals(0, axl("build", root, "-d", out), err.toString());
        assertTrue(Files.notExists(classes.resolve("Offer$Rule.class")));
        assertEquals("not a class", Files.readString(other));
    }

    @Test
    void buildDoesNotAdoptAnOlderNestedClassFromTheSameJavaFile(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Price.axl"), "package app\n\nfn price() -> Int = 1400\n");
        Path source = Files.writeString(tmp.resolve("Offer.java"),
                "package app; public class Offer { public static class Plugin {} }\n");
        for (boolean smap : List.of(true, false)) {
            Path classes = tmp.resolve(smap ? "debug" : "plain");
            assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-d",
                    classes.toString(), source.toString()));
            Path plugin = classes.resolve("app/Offer$Plugin.class");
            byte[] old = Files.readAllBytes(plugin);
            Path offer = Files.writeString(src.resolve("Offer.axl"), "package app\n\nclass Rule(val cents: Int)\n");
            List<String> args = new ArrayList<>(List.of("build", src.getParent().toString(), "-d", classes.toString()));
            if (!smap) { args.add("--no-smap"); }
            String[] build = args.toArray(String[]::new);
            assertEquals(0, axl(build), err.toString());
            assertTrue(java.util.Arrays.equals(old, Files.readAllBytes(plugin)));
            Files.writeString(offer, "package app\n\nval rate = Missing.rate()\n");
            assertEquals(1, axl(build));
            Files.delete(offer);
            assertEquals(0, axl(build), err.toString());
            assertTrue(java.util.Arrays.equals(old, Files.readAllBytes(plugin)));
            assertTrue(Files.notExists(classes.resolve("app/Offer$Rule.class")));
        }
    }

    @Test
    void buildDropsOnlyItsUnchangedNestedClassesWhenTheirDeclarationsDisappear(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Price.axl"), "package app\n\nfn price() -> Int = 1400\n");
        Path offer = Files.writeString(src.resolve("Offer.axl"),
                "package app\n\nclass Rule(val cents: Int)\nclass Old(val x: Int)\n");
        Path out = tmp.resolve("out");
        String[] build = {"build", src.getParent().toString(), "-d", out.toString()};
        assertEquals(0, axl(build), err.toString());
        Path rule = out.resolve("app/Offer$Rule.class");
        assertTrue(Files.isRegularFile(rule));
        Path replacement = Files.writeString(tmp.resolve("Offer$Old.java"), "package app; public class Offer$Old {}\n");
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-d",
                out.toString(), replacement.toString()));
        Path old = out.resolve("app/Offer$Old.class");
        byte[] other = Files.readAllBytes(old);
        Files.writeString(offer, "package app\n\nfn discount() -> Int = 0\nclass New(val cents: Int)\n");
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.notExists(rule));
        assertTrue(Files.exists(out.resolve("app/Offer$New.class")));
        assertTrue(java.util.Arrays.equals(other, Files.readAllBytes(old)));
        Files.delete(offer);
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.notExists(rule));
        assertTrue(Files.notExists(out.resolve("app/Offer$New.class")));
        assertTrue(java.util.Arrays.equals(other, Files.readAllBytes(old)));
    }

    @Test
    void buildRemovesOutputsInTheDeclaredPackage(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/kiosk"));
        Path offer = Files.writeString(src.resolve("Offer.axl"), "package billing\n\nclass Rate(val amount: Int)\n");
        Files.writeString(src.resolve("Main.axl"), "package kiosk\n\nfn one() -> Int = 1\n");
        Path classes = tmp.resolve("classes");
        Path gen = tmp.resolve("gen");
        String[] build = {"build", src.getParent().toString(), "-s", gen.toString(), "-d", classes.toString()};
        assertEquals(0, axl(build), err.toString());
        assertTrue(err.toString().contains("AXL014"), err.toString());
        assertTrue(Files.exists(classes.resolve("billing/Offer$Rate.class")));
        Path plugin = Files.writeString(tmp.resolve("Offer$Plugin.java"), "package billing; class Offer$Plugin {}\n");
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-d", classes.toString(),
                plugin.toString()));
        Files.delete(offer);
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.notExists(gen.resolve("billing/Offer.java")));
        assertTrue(Files.notExists(gen.resolve("billing/Offer.axlmap")));
        assertTrue(Files.notExists(classes.resolve("billing/Offer.class")));
        assertTrue(Files.notExists(classes.resolve("billing/Offer$Rate.class")));
        assertTrue(Files.exists(classes.resolve("billing/Offer$Plugin.class")));
        assertTrue(Files.exists(classes.resolve("kiosk/Main.class")));
    }

    @Test
    void buildFollowsPackageChangesWithoutRemovingOtherSourcesOfTheSameName(@TempDir Path tmp) throws Exception {
        Path kiosk = Files.createDirectories(tmp.resolve("src/kiosk"));
        Path other = Files.createDirectories(tmp.resolve("src/other"));
        Path offer = Files.writeString(kiosk.resolve("Offer.axl"), "package billing\n\nclass Rate(val amount: Int)\n");
        Files.writeString(other.resolve("Offer.axl"), "package other\n\nclass Rate(val amount: Int)\n");
        Path out = tmp.resolve("out");
        String[] build = {"build", kiosk.getParent().toString(), "-d", out.toString(), "--no-smap"};
        assertEquals(0, axl(build), err.toString());
        Files.writeString(offer, "package sales\n\nclass Rate(val amount: Int)\n");
        assertEquals(0, axl(build), err.toString());
        for (String file : List.of("Offer.java", "Offer.axlmap", "Offer.class", "Offer$Rate.class")) {
            assertTrue(Files.notExists(out.resolve("billing").resolve(file)), file);
            assertTrue(Files.exists(out.resolve("sales").resolve(file)), file);
            assertTrue(Files.exists(out.resolve("other").resolve(file)), file);
        }
        String edited = "package sales; public class Offer {}\n";
        Path java = Files.writeString(out.resolve("sales/Offer.java"), edited);
        Files.writeString(offer, "package kiosk\n\nfn amount() -> Int = 7\n");
        assertEquals(0, axl(build), err.toString());
        assertEquals(edited, Files.readString(java));
        assertTrue(Files.notExists(out.resolve("sales/Offer.axlmap")));
        assertTrue(Files.notExists(out.resolve("sales/Offer$Rate.class")));
        assertTrue(Files.exists(out.resolve("kiosk/Offer.class")));
    }

    @Test
    void buildRemembersTheDeclaredPackageAfterAFailedTranslation(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/kiosk"));
        Files.writeString(src.resolve("Main.axl"), "package kiosk\n\nfn one() -> Int = 1\n");
        Path offer = Files.writeString(src.resolve("Offer.axl"), "package billing\n\nclass Rate(val amount: Int)\n");
        Path out = tmp.resolve("out");
        String[] build = {"build", src.getParent().toString(), "-d", out.toString()};
        assertEquals(0, axl(build), err.toString());
        Files.writeString(offer, "package billing\n\nval rate = Missing.rate()\n");
        assertEquals(1, axl(build));
        assertTrue(Files.notExists(out.resolve("billing/Offer.axlmap")));
        Files.delete(offer);
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.notExists(out.resolve("billing/Offer.class")));
        assertTrue(Files.notExists(out.resolve("billing/Offer$Rate.class")));
    }

    @Test
    void buildRecognizesEarlierClassListsAndReassignedPackages(@TempDir Path tmp) throws Exception {
        Path first = Files.createDirectories(tmp.resolve("src/kiosk")).resolve("Offer.axl");
        Path second = Files.createDirectories(tmp.resolve("src/sales")).resolve("Offer.axl");
        Files.writeString(first, "package sales\n\nclass Rate(val cents: Int)\n");
        Files.writeString(second, "package kiosk\n\nclass Price(val cents: Int)\n");
        Path out = tmp.resolve("out");
        String[] build = {"build", tmp.resolve("src").toString(), "-d", out.toString()};
        assertEquals(0, axl(build), err.toString());
        Path state = out.resolve(".axl-build");
        // The previous format recorded each source and binary but no output-to-source pairs.
        Files.write(state, Files.readAllLines(state).stream().filter(line -> !line.startsWith("output ")).toList());
        Files.delete(first);
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.notExists(out.resolve("sales/Offer.java")));
        assertTrue(Files.notExists(out.resolve("sales/Offer$Rate.class")));
        assertTrue(Files.exists(out.resolve("kiosk/Offer$Price.class")));

        Files.writeString(second, "package sales\n\nclass Price(val cents: Int)\n");
        Files.writeString(first, "package kiosk\n\nclass Rate(val cents: Int)\n");
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.exists(out.resolve("kiosk/Offer.java")));
        assertTrue(Files.exists(out.resolve("kiosk/Offer$Rate.class")));
        assertTrue(Files.notExists(out.resolve("kiosk/Offer$Price.class")));
        assertTrue(Files.exists(out.resolve("sales/Offer$Price.class")));

        // Before class hashes, a matching map established ownership of an ordinary output.
        Files.write(state, Files.readAllLines(state).stream().takeWhile(line -> !line.equals("classes sha256")).toList());
        Files.delete(first);
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.notExists(out.resolve("kiosk/Offer.java")));
        assertTrue(Files.notExists(out.resolve("kiosk/Offer$Rate.class")));
        assertTrue(Files.exists(out.resolve("sales/Offer$Price.class")));
    }

    @Test
    void buildRemovesAMisplacedTranslationThatNeverCompiled(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/kiosk"));
        Files.writeString(src.resolve("Main.axl"), "package kiosk\n\nfn one() -> Int = 1\n");
        Path offer = Files.writeString(src.resolve("Offer.axl"), "package billing\n\nclass Rate(val amount: Int)\n");
        Path broken = Files.writeString(src.resolve("Invalid.java"), "package kiosk; class Invalid { Missing m; }\n");
        Path out = tmp.resolve("out");
        String[] build = {"build", src.getParent().toString(), "-d", out.toString()};
        assertEquals(1, axl(build));
        assertTrue(Files.exists(out.resolve("billing/Offer.java")));
        Files.delete(broken);
        Files.delete(offer);
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.notExists(out.resolve("billing/Offer.java")));
        assertTrue(Files.notExists(out.resolve("billing/Offer.axlmap")));
    }

    @Test
    void buildRemembersClassesWhenAFailedBuildReassignsTheirMap(@TempDir Path tmp) throws Exception {
        Path first = Files.createDirectories(tmp.resolve("src/kiosk")).resolve("Offer.axl");
        Path second = Files.createDirectories(tmp.resolve("src/sales")).resolve("Offer.axl");
        Files.writeString(first, "package kiosk\n\nclass Rate(val cents: Int)\n");
        Path out = tmp.resolve("out");
        String[] build = {"build", tmp.resolve("src").toString(), "-d", out.toString()};
        assertEquals(0, axl(build), err.toString());
        Path rate = out.resolve("kiosk/Offer$Rate.class");
        assertTrue(Files.exists(rate));
        Files.writeString(first, "package kiosk\n\nfn ???\n");
        Files.writeString(second, "package kiosk\n\nfn price() -> Int = 7\n");
        assertEquals(1, axl(build));
        assertTrue(err.toString().contains("AXL001"), err.toString());
        Path map = out.resolve("kiosk/Offer.axlmap");
        assertEquals("sales/Offer.axl", LineMap.fromJson(Files.readString(map)).source());
        Files.delete(first);
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.notExists(rate));
        assertTrue(Files.exists(out.resolve("kiosk/Offer.class")));
        assertEquals("sales/Offer.axl", LineMap.fromJson(Files.readString(map)).source());
    }

    @Test
    void buildChecksThePreviousClassOwnerWhenOneOfTwoMapsIsMissing(@TempDir Path tmp) throws Exception {
        Path first = Files.createDirectories(tmp.resolve("src/kiosk")).resolve("Offer.axl");
        Path second = Files.createDirectories(tmp.resolve("src/sales")).resolve("Offer.axl");
        Files.writeString(first, "package sales\n\nclass Rate(val cents: Int)\n");
        Files.writeString(second, "package kiosk\n\nclass Price(val cents: Int)\n");
        Path out = tmp.resolve("out");
        String[] build = {"build", tmp.resolve("src").toString(), "-d", out.toString(), "--no-smap"};
        assertEquals(0, axl(build), err.toString());
        Path state = out.resolve(".axl-build");
        Files.write(state, Files.readAllLines(state).stream().filter(line -> !line.startsWith("output ")).toList());
        Files.delete(out.resolve("sales/Offer.axlmap"));
        String handwritten = "package sales; public class Offer {}\n";
        Path java = Files.writeString(out.resolve("sales/Offer.java"), handwritten);
        Files.delete(first);
        assertEquals(0, axl(build), err.toString());
        assertTrue(Files.notExists(out.resolve("sales/Offer.class")));
        assertTrue(Files.notExists(out.resolve("sales/Offer$Rate.class")));
        assertEquals(handwritten, Files.readString(java));
        assertTrue(Files.exists(out.resolve("kiosk/Offer$Price.class")));
    }

    @Test
    void buildKeepsOutputsOfAnotherSourceDirectory(@TempDir Path tmp) throws Exception {
        Path one = Files.createDirectories(tmp.resolve("one/app"));
        Path two = Files.createDirectories(tmp.resolve("two/app"));
        Files.writeString(one.resolve("A.axl"), "package app\n\nfn a() -> Int = 1\n");
        Files.writeString(two.resolve("B.axl"), "package app\n\nfn b() -> Int = 2\n");
        String out = tmp.resolve("out").toString();
        assertEquals(0, axl("build", tmp.resolve("one").toString(), "-d", out, "--no-null-checks"), err.toString());
        assertEquals(0, axl("build", tmp.resolve("two").toString(), "-d", out, "--no-null-checks"), err.toString());
        assertEquals(0, axl("build", tmp.resolve("two").toString(), "-d", out, "--no-null-checks"), err.toString());
        assertTrue(Files.exists(tmp.resolve("out/app/A.class")));
        assertTrue(Files.exists(tmp.resolve("out/app/B.class")));
    }

    @Test
    void buildsWithTheOutputInTheSourceDirectoryOrAbove(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(app.resolve("Main.axl"), "package app\n\nfn main() {\n    println(Names.name())\n}\n");
        Files.writeString(app.resolve("Names.java"), "package app;\npublic class Names { public static String name() { return \"x\"; } }\n");
        String src = tmp.resolve("src").toString();
        assertEquals(0, axl("build", src, "-d", src, "--no-null-checks"), err.toString());
        assertTrue(Files.exists(app.resolve("Main.class")));
        assertTrue(Files.exists(app.resolve("Names.class")));
        assertEquals(0, axl("build", src, "-d", src, "--no-null-checks"), err.toString());

        assertEquals(0, axl("build", src, "-d", tmp.toString(), "--no-null-checks"), err.toString());
        assertTrue(Files.exists(tmp.resolve("app/Main.class")));
    }

    @Test
    void warnsAboutMissingClasspathEntries(@TempDir Path tmp) throws Exception {
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(app.resolve("Main.axl"), "package app\n\nfn main() {\n    println(1)\n}\n");
        Path missing = tmp.resolve("missing.jar");
        assertEquals(0, axl("build", tmp.resolve("src").toString(), "-d", tmp.resolve("out").toString(),
                "-cp", missing.toString(), "--no-null-checks"), err.toString());
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("axl: warning: classpath entry not found: " + missing),
                err.toString());
    }

    @Test
    void runFindsClassesOfTheClasspathWhenCompilingAndRunning(@TempDir Path tmp, @TempDir(cleanup = CleanupMode.NEVER) Path libs) throws Exception {
        // The program's loader keeps the jar open, which Windows does not let JUnit delete; libs stays under build/.
        Path jar = libraryJar(libs);
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Path main = Files.writeString(app.resolve("Main.axl"),
                "package app\n\nimport lib.Greeter\n\nfn main() {\n    println(Greeter.greet(\"Ann\"))\n}\n");
        assertEquals(1, axl("run", main.toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("unknown package `lib`"), err.toString());

        err.reset();
        assertEquals(0, axl("run", "-cp", jar.toString(), main.toString(), "ignored"), err.toString());
        assertEquals("Hello, Ann\n", out.toString(StandardCharsets.UTF_8).replace("\r\n", "\n"));
    }

    @Test
    void runGivesTheProgramTheClasspathsLibrariesNotTheCompilers(@TempDir Path tmp, @TempDir(cleanup = CleanupMode.NEVER) Path libs) throws Exception {
        // picocli is one of this tool's libraries; the program's own class of that name must win.
        Path source = Files.createDirectories(libs.resolve("own-src/picocli")).resolve("CommandLine.java");
        Files.writeString(source, "package picocli;\npublic class CommandLine { public static String origin() { return \"the program's\"; } }\n");
        Path classes = libs.resolve("own-classes");
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", classes.toString(), source.toString()));
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Path main = Files.writeString(app.resolve("Main.axl"),
                "package app\n\nimport picocli.CommandLine\n\nfn main() {\n    println(CommandLine.origin())\n}\n");
        assertEquals(0, axl("run", "--no-null-checks", "-cp", classes.toString(), main.toString()), err.toString());
        assertEquals("the program's\n", out.toString(StandardCharsets.UTF_8).replace("\r\n", "\n"));
    }

    @Test
    void readsTheDeclaredPackageFromCodeOnly(@TempDir Path tmp) throws Exception {
        Path file = tmp.resolve("Greeter.axl");
        for (String header : List.of("package lib.util // migrated", "package lib.util;",
                "/*\npackage old\n*/\npackage lib.util", "\uFEFFpackage\tlib /* note */ . util;")) {
            Files.writeString(file, header + "\nfn greet() {}\n");
            assertEquals("lib.util", Paths.declaredPackage(file), header);
        }
        Files.writeString(file, "package lib.`when`\n");
        assertEquals("lib.when", Paths.declaredPackage(file));
        Files.writeString(file, "/*\npackage old\n*/\nfn greet() {}\n");
        assertNull(Paths.declaredPackage(file));
        Files.writeString(file, "package lib.\nfn greet() {}\n");
        assertNull(Paths.declaredPackage(file));
        Files.write(file, new byte[] {(byte) 0xff});
        assertNull(Paths.declaredPackage(file));
    }

    @Test
    void runUsesLocalSourceWhenItsPackageHasAComment(@TempDir Path tmp, @TempDir(cleanup = CleanupMode.NEVER) Path libs)
            throws Exception {
        // The program's loader can keep the JAR open on Windows.
        Path jar = libraryJar(libs);
        Path main = Files.writeString(Files.createDirectories(tmp.resolve("src/app")).resolve("Main.axl"),
                "package app;\n\nimport lib.Greeter\n\nfn main() {\n    println(Greeter.greet(\"Ann\"))\n}\n");
        Files.writeString(Files.createDirectories(tmp.resolve("src/lib")).resolve("Greeter.axl"),
                "package lib // migrated from Java\n\nfn greet(name: String) -> String = \"local \" + name\n");
        assertEquals(0, axl("run", main.toString()), err.toString());
        assertEquals("local Ann\n", out.toString(StandardCharsets.UTF_8).replace("\r\n", "\n"));

        out.reset();
        err.reset();
        Path vendored = Files.writeString(Files.createDirectories(tmp.resolve("src/vendor/lib")).resolve("Greeter.axl"),
                "\uFEFFpackage\tlib;\n\nfn greet(name: String) -> String = \"vendored \" + name\n");
        assertEquals(0, axl("run", "--verbose", "-cp", jar.toString(), main.toString()), err.toString());
        assertEquals("local Ann\n", out.toString(StandardCharsets.UTF_8).replace("\r\n", "\n"));
        assertEquals(List.of("axl: not compiled: " + vendored + " is in package `lib`, which is not its directory under "
                + tmp.resolve("src") + ", so it belongs to another source tree"),
                err.toString(StandardCharsets.UTF_8).lines().filter(line -> line.startsWith("axl: not compiled:")).toList());
    }

    @Test
    void runLeavesOutTheSourcesOfAnotherTreeUnderItsRoot(@TempDir Path tmp, @TempDir(cleanup = CleanupMode.NEVER) Path libs) throws Exception {
        // The program's loader keeps the jar open, which Windows does not let JUnit delete; libs stays under build/.
        Path jar = libraryJar(libs);
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Path main = Files.writeString(app.resolve("Main.axl"),
                "package app\n\nimport lib.Greeter\n\nfn main() {\n    println(Greeter.greet(\"Ann\"))\n}\n");
        Path vendored = Files.createDirectories(tmp.resolve("src/vendor/lib"));
        Files.writeString(vendored.resolve("Greeter.axl"), "package lib\n\nfn greet(name: String) -> String = \"vendored \" + name\n");
        assertEquals(0, axl("run", "--verbose", "--no-null-checks", "-cp", jar.toString(), main.toString()), err.toString());
        assertEquals("Hello, Ann\n", out.toString(StandardCharsets.UTF_8).replace("\r\n", "\n"));
        String note = err.toString(StandardCharsets.UTF_8).lines().findFirst().orElse("");
        assertEquals("axl: not compiled: " + vendored.resolve("Greeter.axl") + " is in package `lib`, which is not its directory under "
                + tmp.resolve("src") + ", so it belongs to another source tree", note);
        assertFalse(err.toString(StandardCharsets.UTF_8).contains("AXL014"), err.toString());
    }

    @Test
    void runSaysWhyItCompiledABrokenFileTheProgramDoesNotImport(@TempDir Path tmp) throws Exception {
        Path main = Files.writeString(Files.createDirectories(tmp.resolve("j")).resolve("J.axl"),
                "package j\n\nfn main() {\n    println(\"hi\")\n}\n");
        Files.writeString(Files.createDirectories(tmp.resolve("t")).resolve("T.axl"), "package t\n\nfn f() -> Int = \"x\"\n");
        assertEquals(1, axl("run", "--no-null-checks", main.toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("axl: note: the errors are in files that J.axl does not import: "
                + "`axl run` compiles the whole source tree at `" + tmp + "`; move the program into a directory of its own, or fix "
                + "those files"), err.toString());
    }

    @Test
    void checkFindsClassesOfTheClasspath(@TempDir Path tmp) throws Exception {
        Path jar = libraryJar(tmp);
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(app.resolve("Main.axl"),
                "package app\n\nimport lib.Greeter\n\nfn main() {\n    println(Greeter.greet(\"Ann\"))\n}\n");
        assertEquals(0, axl("check", "--classpath", jar.toString(), tmp.resolve("src").toString()), out.toString());
        assertEquals("", out.toString(StandardCharsets.UTF_8));
    }

    /** A jar with `lib.Greeter`, a class no source directory of the test has. */
    private static Path libraryJar(Path tmp) throws IOException {
        Path source = Files.createDirectories(tmp.resolve("lib-src/lib")).resolve("Greeter.java");
        Files.writeString(source, "package lib;\npublic class Greeter { public static String greet(String name) { return \"Hello, \" + name; } }\n");
        Path classes = tmp.resolve("lib-classes");
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", classes.toString(), source.toString()));
        Path jar = tmp.resolve("greeter.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("lib/Greeter.class"));
            out.write(Files.readAllBytes(classes.resolve("lib/Greeter.class")));
            out.closeEntry();
        }
        return jar;
    }

    @Test
    void buildRunsTheAnnotationProcessorsOfTheProcessorPath(@TempDir Path tmp) throws Exception {
        Path processors = recordingProcessor(tmp);
        Path app = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(app.resolve("Main.axl"), "package app\n\nfn greet(name: String) -> String = \"hello \" + name\n");
        String src = tmp.resolve("src").toString();
        assertEquals(0, axl("build", src, "-d", tmp.resolve("unprocessed").toString(), "--no-null-checks",
                "-cp", processors.toString()), err.toString());
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("axl: warning: annotation processors on the classpath do not run: "
                + processors + "; put them on --processor-path"), err.toString());
        assertFalse(Files.exists(tmp.resolve("unprocessed/seen.txt")));

        err.reset();
        Path classes = tmp.resolve("processed");
        assertEquals(0, axl("build", src, "-d", classes.toString(), "--processor-path", processors.toString()), err.toString());
        assertEquals("", err.toString(StandardCharsets.UTF_8));
        assertEquals("app.Main\n", Files.readString(classes.resolve("seen.txt")));
        // Spring reads the names of parameters from the classes, which javac keeps with -parameters.
        try (URLClassLoader loader = new URLClassLoader(new URL[] {classes.toUri().toURL()}, getClass().getClassLoader())) {
            Method greet = loader.loadClass("app.Main").getMethod("greet", String.class);
            assertEquals("name", greet.getParameters()[0].getName());
        }
    }

    /** A directory with an annotation processor that writes the names of the classes it saw to seen.txt. */
    private static Path recordingProcessor(Path tmp) throws IOException {
        Path source = Files.createDirectories(tmp.resolve("processor-src/proc")).resolve("Recorder.java");
        Files.writeString(source, """
                package proc;

                import java.io.IOException;
                import java.io.UncheckedIOException;
                import java.io.Writer;
                import java.util.Set;
                import javax.annotation.processing.AbstractProcessor;
                import javax.annotation.processing.RoundEnvironment;
                import javax.annotation.processing.SupportedAnnotationTypes;
                import javax.lang.model.SourceVersion;
                import javax.lang.model.element.TypeElement;
                import javax.tools.StandardLocation;

                @SupportedAnnotationTypes("*")
                public class Recorder extends AbstractProcessor {
                    private final StringBuilder seen = new StringBuilder();

                    @Override
                    public SourceVersion getSupportedSourceVersion() {
                        return SourceVersion.latestSupported();
                    }

                    @Override
                    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
                        round.getRootElements().forEach(e -> seen.append(e).append('\\n'));
                        if (round.processingOver()) {
                            try (Writer out = processingEnv.getFiler().createResource(StandardLocation.CLASS_OUTPUT, "", "seen.txt").openWriter()) {
                                out.write(seen.toString());
                            } catch (IOException e) {
                                throw new UncheckedIOException(e);
                            }
                        }
                        return false;
                    }
                }
                """);
        Path classes = tmp.resolve("processor");
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", classes.toString(), source.toString()));
        Path services = Files.createDirectories(classes.resolve("META-INF/services"));
        Files.writeString(services.resolve("javax.annotation.processing.Processor"), "proc.Recorder\n");
        return classes;
    }

    @Test
    void reportsAnInvalidPathWithoutTheUsage() {
        assertEquals(2, axl("build", "bad\0dir", "-d", "out"));
        String printed = err.toString(StandardCharsets.UTF_8);
        assertTrue(printed.startsWith("axl: invalid path: "), printed);
        assertTrue(!printed.contains("Usage:"), printed);
    }

    @Test
    void runRejectsFilesThatAreNotAxl(@TempDir Path tmp) throws Exception {
        Path java = Files.writeString(tmp.resolve("Util.java"), "class Util {}\n");
        assertEquals(2, axl("run", java.toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("axl: not an .axl file: " + java), err.toString());
    }

    @Test
    void sourceRootStripsPackageDirectories() {
        Path file = Path.of("/work/src/app/util/Main.axl");
        assertEquals(Path.of("/work/src"), RunCommand.sourceRoot(file, "app.util"));
        assertEquals(Path.of("/work/src/app/util"), RunCommand.sourceRoot(file, "other"));
    }
}
