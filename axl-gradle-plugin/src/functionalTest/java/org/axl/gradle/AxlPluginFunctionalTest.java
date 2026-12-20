package org.axl.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AxlPluginFunctionalTest {

    private static final Path SAMPLES = Path.of(System.getProperty("axl.samples"));
    private static final Path TEST_REPO = Path.of(System.getProperty("axl.testRepo"));

    @TempDir
    Path project;

    @BeforeEach
    void copySample() throws IOException {
        // Gradle prints the long form of a Windows path; the temporary directory may be in the 8.3 form.
        project = project.toRealPath();
        Path sample = SAMPLES.resolve("multi-module-gradle");
        try (Stream<Path> files = Files.walk(sample)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String relative = sample.relativize(file).toString().replace('\\', '/');
                if (relative.startsWith("build/") || relative.contains("/build/") || relative.startsWith(".gradle/")) {
                    continue;
                }
                Path target = project.resolve(relative);
                Files.createDirectories(target.getParent());
                Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        // The test repository comes first so that no stale snapshot from ~/.m2 is used.
        String repo = TEST_REPO.toUri().toString();
        Files.writeString(project.resolve("init.gradle"), """
                beforeSettings { settings ->
                    settings.pluginManagement.repositories { maven { url = '%s' } }
                    settings.dependencyResolutionManagement.repositories { maven { url = '%s' } }
                }
                """.formatted(repo, repo));
    }

    private static String jsonString(Path path) {
        return "\"" + jsonPath(path) + "\"";
    }

    private static String jsonPath(Path path) {
        return path.toString().replace("\\", "\\\\");
    }

    private GradleRunner gradle(String... args) {
        List<String> arguments = new ArrayList<>(List.of("--init-script", "init.gradle", "--stacktrace"));
        arguments.addAll(List.of(args));
        return GradleRunner.create().withProjectDir(project.toFile()).withArguments(arguments).forwardOutput();
    }

    @Test
    void buildsMixedModulesAndRunsTests() {
        BuildResult result = gradle("build", ":app:run").build();
        assertEquals(TaskOutcome.SUCCESS, result.task(":core:generateAxl").getOutcome());
        assertEquals(TaskOutcome.SUCCESS, result.task(":core:generateTestAxl").getOutcome());
        assertEquals(TaskOutcome.SUCCESS, result.task(":core:test").getOutcome());
        assertTrue(result.getOutput().contains("Ok[value=hello-axolotl]"), result.getOutput());
        assertTrue(result.getOutput().contains("error: missing title"), result.getOutput());
        assertTrue(Files.exists(project.resolve("core/build/generated/axl/main/core/Titles.axlmap")));
    }

    @Test
    void secondBuildIsUpToDateAndCleanBuildComesFromCache() {
        gradle("build", "--build-cache").build();
        BuildResult again = gradle("build", "--build-cache").build();
        assertEquals(TaskOutcome.UP_TO_DATE, again.task(":core:generateAxl").getOutcome());
        assertEquals(TaskOutcome.UP_TO_DATE, again.task(":core:compileJava").getOutcome());

        BuildResult cached = gradle("clean", "build", "--build-cache").build();
        assertEquals(TaskOutcome.FROM_CACHE, cached.task(":core:generateAxl").getOutcome());
        assertEquals(TaskOutcome.FROM_CACHE, cached.task(":core:compileJava").getOutcome());
    }

    @Test
    void changingAFileRetypesValuesInferredFromIt() throws IOException {
        Files.writeString(project.resolve("core/src/main/axl/core/Maker.axl"), "package core\n\nfn make() -> String = \"x\"\n");
        Files.writeString(project.resolve("core/src/main/axl/core/Values.axl"), "package core\n\nval made = Maker.make()\n");
        gradle(":core:compileJava").build();
        Files.writeString(project.resolve("core/src/main/axl/core/Maker.axl"), "package core\n\nfn make() -> Int = 1\n");
        gradle(":core:compileJava").build();
        assertTrue(Files.readString(project.resolve("core/build/generated/axl/main/core/Values.java")).contains("int made"));
    }

    @Test
    void recompilesAFileThatUsesADataClassWithNullableTypeArgumentsFromItsClass() throws IOException {
        Path box = project.resolve("core/src/main/axl/app/Box.axl");
        Path make = project.resolve("core/src/main/axl/app/Make.axl");
        Files.createDirectories(box.getParent());
        Files.writeString(box, "package app\n\nimport java.util.List\n\ndata class Box(val items: List<String?>)\n");
        Files.writeString(make, """
                package app

                import java.util.List

                fn make(xs: List<String?>) -> Box = Box(xs)

                fn count(b: Box) -> Int = b.items().size()
                """);
        gradle(":core:compileJava").build();
        Files.writeString(make, Files.readString(make).replace("size()", "size() + 1"));
        // Only Make is compiled again, and Box is read from its class file.
        BuildResult result = gradle(":core:compileJava").build();
        assertEquals(TaskOutcome.SUCCESS, result.task(":core:compileJava").getOutcome());
    }

    @Test
    void removingAFileRetranslatesValuesInferredFromIt() throws IOException {
        Path maker = project.resolve("core/src/main/axl/core/Maker.axl");
        Path values = project.resolve("core/src/main/axl/core/Values.axl");
        Files.writeString(maker, "package core\n\nfn make() -> String = \"x\"\n");
        Files.writeString(values, "package core\n\nval made = Maker.make()\n");
        gradle(":core:generateAxl").build();
        Files.delete(maker);
        BuildResult result = gradle(":core:generateAxl").buildAndFail();
        assertTrue(result.getOutput().contains(values.toAbsolutePath() + ":3:"), result.getOutput());
    }

    @Test
    void rejectsAClassDeclaredAgainByANewFile() throws IOException {
        Path x = Files.createDirectories(project.resolve("core/src/main/axl/x")).resolve("Util.axl");
        Path y = Files.createDirectories(project.resolve("core/src/main/axl/y")).resolve("Util.axl");
        Files.writeString(x, "package p\n\nfn a() -> Int = 1\n");
        gradle(":core:generateAxl").build();

        Files.writeString(y, "package p\n\nfn b() -> Int = 2\n");
        BuildResult result = gradle(":core:generateAxl").buildAndFail();
        assertTrue(result.getOutput().contains("the class `p.Util` is declared by several files: "
                + x.toAbsolutePath() + ", " + y.toAbsolutePath()), result.getOutput());

        Files.delete(y);
        gradle(":core:generateAxl").build();
        assertTrue(Files.readString(project.resolve("core/build/generated/axl/main/p/Util.java")).contains("a()"));
    }

    @Test
    void rejectsTheSamePathInTwoSourceDirectories() throws IOException {
        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + "\nsourceSets.main { axl.srcDir(\"src/extra/axl\") }\n");
        Path main = Files.createDirectories(project.resolve("core/src/main/axl/lib")).resolve("Lib.axl");
        Path extra = Files.createDirectories(project.resolve("core/src/extra/axl/lib")).resolve("Lib.axl");
        Files.writeString(main, "package lib\n\nfn twice(x: Int) -> Int = x * 3\n");
        Files.writeString(extra, "package lib\n\nfn twice(x: Int) -> Int = x * 2\n");
        BuildResult result = gradle(":core:generateAxl").buildAndFail();
        assertTrue(result.getOutput().contains("the class `lib.Lib` is declared by several files: "
                + main.toAbsolutePath() + ", " + extra.toAbsolutePath()), result.getOutput());
    }

    @Test
    void readsJavaSourcesGeneratedByAnotherTask() throws IOException {
        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + """

                val genJava by tasks.registering {
                    val dir = layout.buildDirectory.dir("gen-java")
                    outputs.dir(dir)
                    doLast {
                        val file = dir.get().file("core/Gen.java").asFile
                        file.parentFile.mkdirs()
                        file.writeText("package core;\\npublic class Gen { public static String name() { return \\"gen\\"; } }\\n")
                    }
                }
                sourceSets.main { java.srcDir(genJava) }
                """);
        Files.writeString(project.resolve("core/src/main/axl/core/UsesGen.axl"), "package core\n\nval genName = Gen.name()\n");
        gradle(":core:compileJava", "--configuration-cache").build();
        assertTrue(Files.readString(project.resolve("core/build/generated/axl/main/core/UsesGen.java")).contains("String genName"));
    }

    @Test
    void customSourceSetsGetTheRuntime() throws IOException {
        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + "\nval integration by sourceSets.creating\n");
        Path dir = Files.createDirectories(project.resolve("core/src/integration/axl/it"));
        Files.writeString(dir.resolve("Check.axl"), "package it\n\nfn check(text: String?) -> String = text ?: \"none\"\n");
        BuildResult result = gradle(":core:compileIntegrationJava", ":core:dependencies", "--configuration", "integrationRuntimeClasspath")
                .build();
        assertEquals(TaskOutcome.SUCCESS, result.task(":core:compileIntegrationJava").getOutcome());
        assertTrue(result.getOutput().contains("org.axl:axl-smap"), result.getOutput());
    }

    @Test
    void togglingSmapRecompiles() throws IOException {
        Path build = project.resolve("core/build.gradle.kts");
        String original = Files.readString(build);
        Path titles = project.resolve("core/build/classes/java/main/core/Titles.class");
        Files.writeString(build, original + "\naxl {\n    smap = false\n}\n");
        gradle(":core:compileJava").build();
        assertTrue(!new String(Files.readAllBytes(titles), java.nio.charset.StandardCharsets.ISO_8859_1).contains("*S Axolotl"));
        Files.writeString(build, original);
        gradle(":core:compileJava").build();
        assertTrue(new String(Files.readAllBytes(titles), java.nio.charset.StandardCharsets.ISO_8859_1).contains("*S Axolotl"));
    }

    @Test
    void javaConsumersOfALibrarySeeTheRuntime() throws IOException {
        Path settings = project.resolve("settings.gradle.kts");
        Files.writeString(settings, Files.readString(settings) + "\ninclude(\"javaapp\")\n");
        Path app = Files.createDirectories(project.resolve("javaapp/src/main/java/javaapp"));
        Files.writeString(project.resolve("javaapp/build.gradle.kts"),
                "plugins {\n    java\n}\n\ndependencies {\n    implementation(project(\":core\"))\n}\n");
        Files.writeString(app.resolve("Use.java"), "package javaapp;\n\nclass Use {\n    String use() {\n"
                + "        return core.Titles.title(\"x\").toString();\n    }\n}\n");
        gradle(":javaapp:compileJava").build();
    }

    @Test
    void changingAFileRegeneratesOnlyItsPackage() throws IOException {
        Path source = Files.createDirectories(project.resolve("core/src/main/axl/extra")).resolve("Extra.axl");
        Files.writeString(source, "package extra\n\nfn extra() -> Int = 1\n");
        gradle(":core:generateAxl").build();
        Path titles = project.resolve("core/build/generated/axl/main/core/Titles.java");
        Path extra = project.resolve("core/build/generated/axl/main/extra/Extra.java");
        long titlesModified = Files.getLastModifiedTime(titles).toMillis();

        Files.writeString(source, "package extra\n\nfn extra() -> Int = 2\n");
        BuildResult result = gradle(":core:generateAxl", "--info").build();

        assertTrue(result.getOutput().contains("Translated 1 .axl file(s)"), result.getOutput());
        assertEquals(titlesModified, Files.getLastModifiedTime(titles).toMillis());
        assertTrue(Files.readString(extra).contains("return 2;"));

        Files.delete(source);
        gradle(":core:generateAxl").build();
        assertTrue(Files.notExists(extra));
        assertTrue(Files.exists(titles));
    }

    @Test
    void aFileChangedBackIsTranslatedFromItsText() throws IOException {
        // The daemon keeps the parses of earlier builds.
        Path source = Files.createDirectories(project.resolve("core/src/main/axl/extra")).resolve("Extra.axl");
        Path extra = project.resolve("core/build/generated/axl/main/extra/Extra.java");
        for (String value : List.of("1", "2", "1")) {
            Files.writeString(source, "package extra\n\nfn extra() -> Int = " + value + "\n");
            gradle(":core:generateAxl").build();
            assertTrue(Files.readString(extra).contains("return " + value + ";"), Files.readString(extra));
        }
    }

    @Test
    void rechecksArgumentLabelsAcrossPackages() throws IOException {
        Path sources = project.resolve("core/src/main/axl");
        Path calc = Files.createDirectories(sources.resolve("util")).resolve("Calc.axl");
        Files.writeString(calc, "package util\n\nfn diff(left: Int, right: Int) -> Int = left - right\n");
        Path main = Files.createDirectories(sources.resolve("app")).resolve("Main.axl");
        Files.writeString(main, "package app\n\nimport fn util.Calc.diff\n\nfn answer() -> Int = diff(left = 5, right = 2)\n");
        gradle(":core:compileJava").build();

        Files.writeString(calc, "package util\n\nfn diff(right: Int, left: Int) -> Int = left - right\n");
        BuildResult failed = gradle(":core:compileJava", "--info").buildAndFail();
        assertTrue(failed.getOutput().contains("Translated 2 .axl file(s)"), failed.getOutput());
        assertTrue(failed.getOutput().contains(main + ":5:") && failed.getOutput().contains("[AXL001]"), failed.getOutput());
    }

    @Test
    void changingAFileRetranslatesItsPackage() throws IOException {
        Path core = project.resolve("core/src/main/axl/core");
        Path greeter = core.resolve("Greeter.axl");
        Path terse = core.resolve("Terse.axl");
        Files.writeString(greeter, "package core\n\ninterface Greeter {\n    val name: String\n}\n");
        Files.writeString(terse, "package core\n\nclass Terse : Greeter {\n    val name: String = \"terse\"\n}\n");
        gradle(":core:compileJava").build();
        Path generated = project.resolve("core/build/generated/axl/main/core/Terse.java");
        assertTrue(Files.readString(generated).contains("public String name()"));

        // The unchanged interface tells what the changed class gives.
        Files.writeString(terse, "package core\n\nclass Terse : Greeter {\n    val name: String = \"brief\"\n}\n");
        BuildResult result = gradle(":core:compileJava", "--info").build();
        assertTrue(result.getOutput().contains("Translated 3 .axl file(s)"), result.getOutput());
        assertTrue(Files.readString(generated).contains("public String name()"));

        // The changed interface is checked against the unchanged class.
        Files.writeString(greeter, "package core\n\ninterface Greeter {\n    val name: String\n    fn greet() -> String\n}\n");
        BuildResult failed = gradle(":core:compileJava").buildAndFail();
        assertTrue(failed.getOutput().contains(terse + ":3:7: error: `Terse` does not give `fn greet() -> String`"),
                failed.getOutput());
    }

    @Test
    void movingADeclarationRetranslatesItsPreviousPackage() throws IOException {
        Path core = project.resolve("core/src/main/axl/core");
        Path percent = core.resolve("Percent.axl");
        Files.writeString(core.resolve("Offer.axl"), "package core\n\nsealed interface Offer {\n    val cents: Int\n}\n");
        Files.writeString(core.resolve("Flat.axl"), "package core\n\ndata class Flat(val cents: Int) : Offer\n");
        Files.writeString(percent, "package core\n\ndata class Percent(val cents: Int) : Offer\n");
        Path stock = Files.createDirectories(core.resolveSibling("stock"));
        Files.writeString(stock.resolve("Stock.axl"), "package stock\n\nfn count() -> Int = 20\n");
        Path generated = project.resolve("core/build/generated/axl/main");
        Path offer = generated.resolve("core/Offer.java");
        gradle(":core:compileJava").build();
        assertTrue(Files.readString(offer).contains("permits Flat, Percent"));

        // The path has not changed. Only the old outputs still say which package lost a declaration.
        Files.writeString(percent, "package pending\n\ndata class Percent(val cents: Int)\n");
        BuildResult moved = gradle(":core:compileJava", "--info").build();
        assertTrue(moved.getOutput().contains("Translated 4 .axl file(s)"), moved.getOutput());
        assertTrue(Files.notExists(generated.resolve("core/Percent.java")));
        assertTrue(Files.exists(generated.resolve("pending/Percent.java")));
        String updated = Files.readString(offer);
        assertTrue(updated.contains("permits Flat"));
        assertFalse(updated.contains("Percent"));
        assertEquals(TaskOutcome.UP_TO_DATE, gradle(":core:generateAxl").build().task(":core:generateAxl").getOutcome());
        gradle(":core:clean", ":core:compileJava").build();
        assertEquals(updated, Files.readString(offer));
    }

    @Test
    void changingAFileRetranslatesTheFilesOfItsPackageThatNameItsDeclarations() throws IOException {
        Path core = project.resolve("core/src/main/axl/core");
        Path shapes = core.resolve("Shapes.axl");
        Files.writeString(shapes, "package core\n\nfn area(n: Int) -> Int = n * n\n");
        Files.writeString(core.resolve("Sizes.axl"), "package core\n\nfn size(n: Int) -> Int = area(n) + 1\n");
        gradle(":core:compileJava").build();
        Path generated = project.resolve("core/build/generated/axl/main/core/Sizes.java");
        assertTrue(Files.readString(generated).contains("import static core.Shapes.area;"));

        // The unchanged file names the function without an import in the file it moved to.
        Files.writeString(shapes, "package core\n\nfn other() -> Int = 1\n");
        Files.writeString(core.resolve("Areas.axl"), "package core\n\nfn area(n: Int) -> Int = n * n\n");
        gradle(":core:compileJava").build();
        assertTrue(Files.readString(generated).contains("import static core.Areas.area;"));
    }

    @Test
    void changesOfTheCodeOfClassesOnTheClasspathLeaveTheTranslationAlone() throws IOException {
        Path slugs = project.resolve("core/src/main/java/core/Slugs.java");
        Files.writeString(project.resolve("core/src/test/axl/core/Slugged.axl"), "package core\n\nfn slugged() -> String = Slugs.slug(\"A B\")\n");
        gradle(":app:generateAxl", ":core:generateTestAxl").build();
        Path main = project.resolve("app/build/generated/axl/main/app/Main.java");
        Path test = project.resolve("core/build/generated/axl/test/core/Slugged.java");
        long mainModified = Files.getLastModifiedTime(main).toMillis();
        long testModified = Files.getLastModifiedTime(test).toMillis();

        // The code of a class in a class directory is no input of the translation: the files stay as they are.
        Files.writeString(slugs, Files.readString(slugs).replace("replace(' ', '-')", "replace(' ', '_')"));
        BuildResult result = gradle(":app:generateAxl", ":core:generateTestAxl").build();
        assertEquals(TaskOutcome.SUCCESS, result.task(":app:generateAxl").getOutcome());
        assertEquals(TaskOutcome.SUCCESS, result.task(":core:generateTestAxl").getOutcome());
        assertEquals(mainModified, Files.getLastModifiedTime(main).toMillis());
        assertEquals(testModified, Files.getLastModifiedTime(test).toMillis());

        // A new method is read by the files translated against the class.
        Files.writeString(slugs, Files.readString(slugs).replace("private Slugs() {}", "private Slugs() {}\n\n    public static int extra() { return 1; }"));
        gradle(":app:generateAxl", ":core:generateTestAxl").build();
        assertTrue(Files.getLastModifiedTime(main).toMillis() > mainModified);
        assertTrue(Files.getLastModifiedTime(test).toMillis() > testModified);

        // So are a class that goes away and one that comes.
        testModified = Files.getLastModifiedTime(test).toMillis();
        Path extra = Files.writeString(project.resolve("core/src/main/java/core/Extra.java"), "package core;\n\npublic final class Extra {}\n");
        gradle(":app:generateAxl", ":core:generateTestAxl").build();
        assertTrue(Files.getLastModifiedTime(test).toMillis() > testModified);
        testModified = Files.getLastModifiedTime(test).toMillis();
        Files.delete(extra);
        gradle(":app:generateAxl", ":core:generateTestAxl").build();
        assertTrue(Files.getLastModifiedTime(test).toMillis() > testModified);
    }

    @Test
    void checksOverloadLabelsAgainstMainFromTestsAndAnotherProject() throws IOException {
        Path prices = project.resolve("core/src/main/axl/core/Prices.axl");
        Files.writeString(prices, """
                package core

                fn price(tax: Int, net: Int, region: String) -> Int = net + tax + region.length()
                fn price(net: Int, tax: Int, region: Int) -> Int = net + tax + region
                """);
        String call = """
                import fn core.Prices.price

                fn total() -> Int = price(tax = 20, net = 100, region = "EU")
                """;
        Files.writeString(project.resolve("core/src/test/axl/core/Invoice.axl"), "package core\n" + call);
        Files.writeString(project.resolve("app/src/main/axl/app/Order.axl"), "package app\n" + call);
        String[] args = {":core:generateTestAxl", ":app:generateAxl", "--continue", "--configuration-cache"};
        gradle(args).build();
        BuildResult unchanged = gradle(args).build();
        assertEquals(TaskOutcome.UP_TO_DATE, unchanged.task(":core:generateTestAxl").getOutcome());
        assertEquals(TaskOutcome.UP_TO_DATE, unchanged.task(":app:generateAxl").getOutcome());

        // Neither the method descriptors nor the calls change. Another overload still accepts the labels.
        Files.writeString(prices, """
                package core

                fn price(net: Int, tax: Int, region: String) -> Int = net + tax + region.length()
                fn price(tax: Int, net: Int, region: Int) -> Int = net + tax + region
                """);
        BuildResult failed = gradle(args).buildAndFail();
        for (String name : List.of("Invoice.axl", "Order.axl")) {
            assertTrue(failed.getOutput().lines().anyMatch(line -> line.contains(name + ":4:")
                    && line.contains("[AXL001]") && line.contains("`net`") && line.contains("`tax`")), failed.getOutput());
        }
        assertFalse(Files.exists(project.resolve("core/build/generated/axl/test/core/Invoice.java")));
        assertFalse(Files.exists(project.resolve("app/build/generated/axl/main/app/Order.java")));
    }

    @Test
    void aNewConstantOfAnEnumOnTheClasspathTranslatesAgain() throws IOException {
        Path color = project.resolve("core/src/main/java/core/Color.java");
        Files.writeString(color, "package core;\n\npublic enum Color { RED, GREEN }\n");
        Files.writeString(project.resolve("core/src/test/axl/core/Named.axl"),
                "package core\n\nfn named(c: Color) -> String = when (c) {\n    Color.RED -> \"red\"\n    Color.GREEN -> \"green\"\n}\n");
        gradle(":core:generateTestAxl").build();

        // The `when` no longer covers every constant.
        Files.writeString(color, "package core;\n\npublic enum Color { RED, GREEN, BLUE }\n");
        BuildResult failed = gradle(":core:generateTestAxl").buildAndFail();
        assertTrue(failed.getOutput().contains("Named.axl:3:"), failed.getOutput());
    }

    @Test
    void incrementalTranslationGivesWhatTranslatingEverythingGives(@TempDir Path other) throws IOException {
        Path slugs = project.resolve("core/src/main/java/core/Slugs.java");
        Path titles = project.resolve("core/src/main/axl/core/Titles.axl");
        Path fixtures = project.resolve("core/src/test/axl/core/Fixtures.axl");
        Files.writeString(project.resolve("core/src/test/axl/core/Slugged.axl"), "package core\n\nfn slugged() -> String = Slugs.slug(\"A B\")\n");
        Files.writeString(project.resolve("core/src/main/axl/core/Option.axl"), OPTIONS);
        Files.writeString(project.resolve("core/src/test/axl/core/Checks.axl"), CHECKS);
        Files.writeString(project.resolve("core/src/test/axl/core/Taker.axl"), "package core\n\nfn take(s: String) -> Int = Slugs.firstWord(s).length()\n");
        gradle(":app:generateAxl", ":core:generateTestAxl").build();

        // A change of the code of the main classes, of main code and of a test file.
        Files.writeString(slugs, Files.readString(slugs).replace("replace(' ', '-')", "replace(' ', '_')"));
        gradle(":app:generateAxl", ":core:generateTestAxl").build();
        Files.writeString(titles, Files.readString(titles).replace("blank title", "empty title"));
        gradle(":app:generateAxl", ":core:generateTestAxl").build();
        Files.writeString(fixtures, Files.readString(fixtures).replace("Hello Axolotl World", "Hello Axolotl"));
        gradle(":app:generateAxl", ":core:generateTestAxl").build();

        other = other.toRealPath();
        try (Stream<Path> files = Files.walk(project)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String relative = project.relativize(file).toString().replace('\\', '/');
                if (!relative.contains("/build/") && !relative.startsWith(".gradle/") && !relative.startsWith("build/")) {
                    Files.createDirectories(other.resolve(relative).getParent());
                    Files.copy(file, other.resolve(relative));
                }
            }
        }
        GradleRunner.create().withProjectDir(other.toFile())
                .withArguments("--init-script", "init.gradle", "--stacktrace", ":app:generateAxl", ":core:generateTestAxl")
                .forwardOutput().build();

        for (String module : List.of("app/build/generated/axl/main", "core/build/generated/axl/main", "core/build/generated/axl/test")) {
            try (Stream<Path> files = Files.walk(project.resolve(module))) {
                List<Path> generated = files.filter(f -> Files.isRegularFile(f) && !f.getFileName().toString().equals(".axl-classpath-api")).toList();
                assertFalse(generated.isEmpty(), module);
                for (Path file : generated) {
                    Path counterpart = other.resolve(project.relativize(file));
                    assertEquals(Files.readString(counterpart), Files.readString(file), file.toString());
                }
            }
        }
    }

    private static final String OPTIONS = """
            package core

            sealed interface Option<T> {
                val present: Boolean
            }

            data class Some<T>(val present: Boolean, val value: T) : Option<T>
            data class None<T>(val present: Boolean) : Option<T>

            fn parse(s: String) -> Option<Int> = if (s.isEmpty()) None<Int>(false) else Some<Int>(true, s.length())
            """;

    private static final String OPTIONS_OF_INT = """
            package core

            sealed interface Option {
                val present: Boolean
            }

            data class Some(val present: Boolean, val value: Int) : Option
            data class None(val present: Boolean) : Option

            fn parse(s: String) -> Option = if (s.isEmpty()) None(false) else Some(true, s.length())
            """;

    private static final String CHECKS = """
            package core

            import core.Options.Some

            fn check(s: String) -> Int {
                val parsed = Options.parse(s)
                if (parsed is Some) {
                    return parsed.value() + 1
                }
                return 0
            }
            """;

    @Test
    void testSourcesReadTheDeclarationsOfTheMainSources() throws IOException {
        Path options = Files.writeString(project.resolve("core/src/main/axl/core/Options.axl"), OPTIONS);
        Files.writeString(project.resolve("core/src/test/axl/core/Checks.axl"), CHECKS);
        gradle(":core:compileTestJava").build();
        Path checks = project.resolve("core/build/generated/axl/test/core/Checks.java");
        assertTrue(Files.readString(checks).contains("Some<Integer>"), Files.readString(checks));

        // The test file is translated again when a main declaration it reads changes.
        Files.writeString(options, OPTIONS_OF_INT);
        gradle(":core:compileTestJava").build();
        assertFalse(Files.readString(checks).contains("Some<Integer>"), Files.readString(checks));
    }

    @Test
    void testSourcesReadOnlyTheAxlFilesOfTheMainSources() throws IOException {
        Files.writeString(project.resolve("core/src/main/axl/core/Options.axl"), OPTIONS);
        // A backup copy, as an editor or a merge leaves it.
        Files.writeString(project.resolve("core/src/main/axl/core/Options.axl.orig"), OPTIONS);
        Files.writeString(project.resolve("core/src/test/axl/core/Checks.axl"), CHECKS);
        gradle(":core:compileTestJava").build();
        assertTrue(Files.exists(project.resolve("core/build/generated/axl/test/core/Checks.java")));
    }

    @Test
    void namesTheImportOfATypeOfTheMainSourcesInTests() throws IOException {
        Path shapes = project.resolve("core/src/main/axl/core/Shapes.axl");
        Files.writeString(shapes, "package core\n\ndata class Circle(val radius: Double)\n");
        Path test = Files.writeString(project.resolve("core/src/test/axl/core/ShapeChecks.axl"),
                "package core\n\nfn make() -> Circle = Circle(2.0)\n");
        // The tests of the package name it without an import, those of another package import it.
        gradle(":core:compileTestJava").build();
        Files.delete(shapes);
        Files.writeString(Files.createDirectories(project.resolve("core/src/main/axl/geometry")).resolve("Shapes.axl"),
                "package geometry\n\ndata class Circle(val radius: Double)\n");
        BuildResult result = gradle(":core:compileTestJava").buildAndFail();
        assertTrue(result.getOutput().contains(test.toAbsolutePath() + ":3:14: error: unknown type `Circle`; it is declared in "
                + "geometry/Shapes.axl: `import geometry.Shapes.Circle` [AXL100]"), result.getOutput());
    }

    @Test
    void namesTheClassOfTheClasspathThatAnUnknownNameMayMean() throws IOException {
        Path main = project.resolve("app/src/main/axl/app/Main.axl");
        Files.writeString(main, Files.readString(main).replace("println(title(\" Hello Axolotl \"))", "println(Slugs.slug(\"A b\"))"));
        BuildResult result = gradle(":app:compileJava").buildAndFail();
        assertTrue(result.getOutput().contains(main.toAbsolutePath() + ":7:13: error: unknown name `Slugs`; `core.Slugs` is on the "
                + "classpath: `import core.Slugs` [AXL100]"), result.getOutput());
    }

    @Test
    void reportsTranslationErrorsWithAxlPath() throws IOException {
        Path main = project.resolve("app/src/main/axl/app/Main.axl");
        Files.writeString(main, Files.readString(main).replace("fn main() {", "fn main() {\n    return try title(\"x\")"));
        BuildResult result = gradle(":app:compileJava").buildAndFail();
        assertTrue(result.getOutput().contains(main.toAbsolutePath() + ":7:12: error: `try` can only be used in a function that returns `Result` [AXL007]"), result.getOutput());
    }

    @Test
    void namesAFileThatIsNotUtf8() throws IOException {
        Path file = project.resolve("core/src/main/axl/core/Latin.axl");
        Files.write(file, new byte[] {'f', 'n', ' ', (byte) 0xff});
        BuildResult result = gradle(":core:generateAxl").buildAndFail();
        assertTrue(result.getOutput().contains(file.toAbsolutePath() + " is not UTF-8 text"), result.getOutput());
    }

    @Test
    void reportsJavacErrorsWithAxlPath() throws IOException {
        Path main = project.resolve("app/src/main/axl/app/Main.axl");
        Files.writeString(main, Files.readString(main).replace("println(title(\" Hello Axolotl \"))",
                "val missing: String? = null\n    println(missing.length())"));
        BuildResult result = gradle(":app:compileJava").buildAndFail();
        assertTrue(result.getOutput().contains(main.toAbsolutePath() + ":8:21: error: value `missing` may be null: use `?.`, `?:` or check `if (missing != null)` [AXL102]"),
                result.getOutput());
    }

    @Test
    void compilingAgainInTheSameCompilerDaemonReportsTheSameErrors() throws IOException {
        // The daemon keeps Error Prone and NullAway loaded from the first compilation (see SharedPlugins).
        Path main = project.resolve("app/src/main/axl/app/Main.axl");
        Files.writeString(main, Files.readString(main).replace("println(title(\" Hello Axolotl \"))",
                "val missing: String? = null\n    println(missing.length())"));
        List<String> first = errors(gradle(":app:compileJava").buildAndFail());
        List<String> again = errors(gradle(":app:compileJava", "--rerun-tasks").buildAndFail());
        assertTrue(first.stream().anyMatch(e -> e.contains("value `missing` may be null")), first.toString());
        assertEquals(first, again);
    }

    private static List<String> errors(BuildResult result) {
        return result.getOutput().lines().filter(line -> line.contains(": error: ")).toList();
    }

    @Test
    void reportsJavacErrorsWithAxlPathWhenThePathHasAnEqualsSign() throws IOException {
        Path moved = project.resolve("eq=1");
        List<Path> sampleFiles;
        try (Stream<Path> files = Files.walk(project)) {
            sampleFiles = files.filter(Files::isRegularFile).toList();
        }
        for (Path file : sampleFiles) {
            Path target = moved.resolve(project.relativize(file).toString());
            Files.createDirectories(target.getParent());
            Files.copy(file, target);
        }
        project = moved;
        reportsJavacErrorsWithAxlPath();
    }

    @Test
    void errorProneChecksTheHandWrittenJavaOnlyWithCheckJava() throws IOException {
        Path java = project.resolve("core/src/main/java/core/Labels.java");
        Files.writeString(java, """
                package core;

                import org.jspecify.annotations.NullMarked;
                import org.jspecify.annotations.Nullable;

                @NullMarked
                public final class Labels {
                    public static @Nullable String label(String key) {
                        int unread = 5;
                        return key.isEmpty() ? null : key;
                    }
                }
                """);
        Path titles = project.resolve("core/src/main/axl/core/Titles.axl");
        String sources = Files.readString(titles);
        Files.writeString(titles, sources + "\nfn labelLength() -> Int = Labels.label(\"x\").length()\n");
        BuildResult result = gradle(":core:compileJava").buildAndFail();
        assertTrue(result.getOutput().contains(titles.toAbsolutePath() + ":18:"), result.getOutput());
        assertTrue(result.getOutput().contains("may be null"), result.getOutput());
        assertFalse(result.getOutput().contains("Labels.java"), result.getOutput());

        Files.writeString(titles, sources + "\nfn labelLength() -> Int = Labels.label(\"x\")?.length() ?: 0\n");
        result = gradle(":core:compileJava").build();
        assertFalse(result.getOutput().contains("Labels.java"), result.getOutput());

        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + "\naxl {\n    checkJava = true\n}\n");
        result = gradle(":core:compileJava").build();
        assertTrue(result.getOutput().contains(java.toAbsolutePath() + ":9:13: warning: [UnusedVariable]"), result.getOutput());
    }

    @Test
    void strictNullFlagsUncheckedJavaValuesUnlessTurnedOff() throws IOException {
        Path build = project.resolve("app/build.gradle.kts");
        String original = Files.readString(build);
        Path main = project.resolve("app/src/main/axl/app/Main.axl");
        Files.writeString(main, Files.readString(main).replace("println(title(\" Hello Axolotl \"))",
                "val name = Character.getName(65)\n    println(name.length())"));
        BuildResult result = gradle(":app:compileJava").buildAndFail();
        assertTrue(result.getOutput().contains(main.toAbsolutePath() + ":8:18: error: `name` may be null"), result.getOutput());

        Files.writeString(build, original + "\naxl {\n    trustedPackages = listOf(\"java.lang.Character\")\n}\n");
        gradle(":app:compileJava").build();

        Files.writeString(build, original + "\naxl {\n    strictNull = false\n}\n");
        gradle(":app:compileJava").build();
    }

    @Test
    void strictNullCanDifferBetweenSourceSets() throws IOException {
        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build)
                + "\naxl {\n    trustedPackages = listOf(\"core.Slugs\")\n}\n");
        Path fixtures = project.resolve("core/src/test/axl/core/Fixtures.axl");
        Files.writeString(fixtures, Files.readString(fixtures) + "\nfn letter() -> Int = Character.getName(65).length()\n");
        BuildResult result = gradle(":core:compileTestJava").buildAndFail();
        assertTrue(result.getOutput().contains(fixtures.toAbsolutePath() + ":"), result.getOutput());

        Files.writeString(build, Files.readString(build)
                + "\ntasks.named<org.axl.gradle.GenerateAxlTask>(\"generateTestAxl\") {\n    strictNull = false\n}\n");
        gradle(":core:compileTestJava").build();
        gradle(":core:axlLspConfig").build();
        String[] modules = Files.readString(project.resolve("core/build/axl/axl.json")).split("\"sourceRoots\"");
        assertTrue(modules[1].contains("\"strictNull\": true") && modules[2].contains("\"strictNull\": false"), modules[2]);
    }

    @Test
    void paramChecksCanBeLeftOut() throws IOException {
        Files.writeString(project.resolve("core/src/main/axl/core/Numbers.axl"),
                "package core\n\nfn number(text: String) -> Int = Integer.parseInt(text)\n");
        Path generated = project.resolve("core/build/generated/axl/main/core/Numbers.java");
        gradle(":core:generateAxl").build();
        assertTrue(Files.readString(generated).contains("Nulls.param(text, \"text\");"), Files.readString(generated));

        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + "\naxl {\n    paramChecks = false\n}\n");
        BuildResult result = gradle(":core:generateAxl").build();
        assertEquals(TaskOutcome.SUCCESS, result.task(":core:generateAxl").getOutcome());
        assertFalse(Files.readString(generated).contains("Nulls.param"), Files.readString(generated));
    }

    @Test
    void allOpenLeavesClassesOpen() throws IOException {
        Files.writeString(project.resolve("core/src/main/axl/core/Service.axl"),
                "package core\n\n@Proxied\nclass Service {\n    fn name() -> String = \"s\"\n}\n");
        Files.createDirectories(project.resolve("core/src/main/java/core"));
        Files.writeString(project.resolve("core/src/main/java/core/Proxied.java"), "package core;\n\n"
                + "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\npublic @interface Proxied {}\n");
        Path generated = project.resolve("core/build/generated/axl/main/core/Service.java");
        gradle(":core:generateAxl").build();
        assertTrue(Files.readString(generated).contains("@Proxied public final class Service"), Files.readString(generated));

        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + "\naxl {\n    allOpen = listOf(\"core.Proxied\")\n}\n");
        BuildResult result = gradle(":core:compileJava").build();
        assertEquals(TaskOutcome.SUCCESS, result.task(":core:generateAxl").getOutcome());
        assertTrue(Files.readString(generated).contains("@Proxied public class Service"), Files.readString(generated));
    }

    @Test
    void changedJavaAnnotationsAreReadAgain() throws IOException {
        // The daemon keeps what the translation read of the classes while they stay the same.
        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + "\naxl {\n    allOpen = listOf(\"core.Proxied\")\n}\n");
        Path appBuild = project.resolve("app/build.gradle.kts");
        Files.writeString(appBuild, Files.readString(appBuild) + "\naxl {\n    allOpen = listOf(\"core.Proxied\")\n}\n");
        Path java = Files.createDirectories(project.resolve("core/src/main/java/core"));
        Files.writeString(java.resolve("Proxied.java"), "package core;\n\n"
                + "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\npublic @interface Proxied {}\n");
        Path audited = java.resolve("Audited.java");
        String annotation = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\npublic @interface Audited {}\n";
        Files.writeString(audited, "package core;\n\n" + annotation);
        String service = "@Audited\nclass Service {\n    fn name() -> String = \"s\"\n}\n";
        Files.writeString(project.resolve("core/src/main/axl/core/Service.axl"), "package core\n\n" + service);
        Files.writeString(project.resolve("app/src/main/axl/app/Service.axl"), "package app\n\nimport core.Audited\n\n" + service);
        Path inCore = project.resolve("core/build/generated/axl/main/core/Service.java");
        Path inApp = project.resolve("app/build/generated/axl/main/app/Service.java");
        gradle(":app:generateAxl").build();
        assertTrue(Files.readString(inCore).contains("public final class Service"), Files.readString(inCore));
        assertTrue(Files.readString(inApp).contains("public final class Service"), Files.readString(inApp));

        // A Java source of the module, and the classes of another project.
        Files.writeString(audited, "package core;\n\n@Proxied\n" + annotation);
        gradle(":app:generateAxl").build();
        assertTrue(Files.readString(inCore).contains("@Audited public class Service"), Files.readString(inCore));
        assertTrue(Files.readString(inApp).contains("@Audited public class Service"), Files.readString(inApp));
    }

    @Test
    void theProxiedFieldMessageNamesWhatAllOpenLists() throws IOException {
        Files.writeString(project.resolve("core/src/main/axl/core/Service.axl"),
                "package core\n\n@Audited\nclass Service {\n    var calls: Int = 0\n}\n\nfn calls(s: Service) -> Int = s.calls\n");
        Files.createDirectories(project.resolve("core/src/main/java/core"));
        Files.writeString(project.resolve("core/src/main/java/core/Proxied.java"), "package core;\n\n"
                + "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\npublic @interface Proxied {}\n");
        Files.writeString(project.resolve("core/src/main/java/core/Audited.java"), "package core;\n\n"
                + "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\n@Proxied\npublic @interface Audited {}\n");
        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + "\naxl {\n    allOpen = listOf(\"core.Proxied\")\n}\n");
        BuildResult result = gradle(":core:compileJava").buildAndFail();
        assertTrue(result.getOutput().contains("(`Service` is open because `@Audited` carries `@Proxied`, which `allOpen` lists)"),
                result.getOutput());
    }

    @Test
    void addsSmapAndShowsAxlLinesInFailedTests() throws IOException {
        Files.writeString(project.resolve("core/src/main/axl/core/Numbers.axl"),
                "package core\n\nfn number(text: String) -> Int {\n    return Integer.parseInt(text)\n}\n"
                        + "\nclass Digits(val text: String) {\n    fn count() -> Int = text.length()\n}\n");
        Files.writeString(project.resolve("core/src/test/java/core/NumbersTest.java"), """
                package core;

                import org.junit.jupiter.api.Test;

                class NumbersTest {
                    @Test
                    void fails() {
                        Numbers.number("not a number");
                    }
                }
                """);
        BuildResult result = gradle(":core:test").buildAndFail();
        assertTrue(result.getOutput().contains("NumbersTest > fails() FAILED"), result.getOutput());
        String report = Files.readString(project.resolve("core/build/test-results/test/TEST-core.NumbersTest.xml"));
        assertTrue(report.contains("at core.Numbers.number(Numbers.axl:4)"), report);
        for (String name : List.of("Numbers.class", "Numbers$Digits.class")) {
            byte[] classFile = Files.readAllBytes(project.resolve("core/build/classes/java/main/core/" + name));
            assertTrue(new String(classFile, java.nio.charset.StandardCharsets.ISO_8859_1).contains("*S Axolotl"), name);
        }
    }

    @Test
    void classesKeepTheirParameterNames() throws IOException {
        // Jackson's ParameterNamesModule and others read them, as from classes that `axl build` compiles.
        Files.writeString(project.resolve("core/src/main/axl/core/Box.axl"), "package core\n\nclass Box(val width: Int)\n");
        gradle(":core:compileJava").build();
        byte[] classFile = Files.readAllBytes(project.resolve("core/build/classes/java/main/core/Box.class"));
        assertTrue(new String(classFile, java.nio.charset.StandardCharsets.ISO_8859_1).contains("MethodParameters"));
    }

    @Test
    void exceptionsOfABuiltProgramNameAxlFilesAndLines() throws IOException {
        Path main = project.resolve("app/src/main/axl/app/Main.axl");
        Files.writeString(main, "package app\n\nfn parse(text: String) -> Int = Integer.parseInt(text)\n\n"
                + "fn main() {\n    println(\"start\")\n    println(parse(\"x\"))\n}\n");
        BuildResult result = gradle(":app:run").buildAndFail();
        assertTrue(result.getOutput().contains("at app.Main.parse(Main.axl:3)"), result.getOutput());
        assertTrue(result.getOutput().contains("at app.Main.main(Main.axl:7)"), result.getOutput());
        assertTrue(!result.getOutput().contains("Main.java:"), result.getOutput());
    }

    @Test
    void movingTheCodeToOtherLinesMovesTheLinesOfItsClasses() throws IOException {
        Path main = project.resolve("app/src/main/axl/app/Main.axl");
        Files.writeString(main, "package app\n\nfn main() {\n    println(Integer.parseInt(\"x\"))\n}\n");
        assertTrue(gradle(":app:run").buildAndFail().getOutput().contains("at app.Main.main(Main.axl:4)"));

        // The Java stays the same; only the line map changes.
        Files.writeString(main, "package app\n\n// Reads a number.\nfn main() {\n    println(Integer.parseInt(\"x\"))\n}\n");
        BuildResult result = gradle(":app:run").buildAndFail();
        assertTrue(result.getOutput().contains("at app.Main.main(Main.axl:5)"), result.getOutput());
    }

    @Test
    void withoutSmapExceptionsKeepGeneratedJavaLines() throws IOException {
        Path build = project.resolve("app/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + "\naxl {\n    smap = false\n}\n");
        Files.writeString(project.resolve("app/src/main/axl/app/Main.axl"),
                "package app\n\nfn main() {\n    println(Integer.parseInt(\"x\"))\n}\n");
        BuildResult result = gradle(":app:run").buildAndFail();
        assertTrue(result.getOutput().contains("at app.Main.main(Main.java:"), result.getOutput());
        assertTrue(!result.getOutput().contains("Main.axl:"), result.getOutput());
    }

    @Test
    void writesLanguageServerConfig() throws IOException {
        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + "\naxl {\n    allOpen = listOf(\"core.Proxied\")\n    checkJava = true\n    inlineElvis = true\n}\n"
                + "tasks.named<JavaCompile>(\"compileTestJava\") {\n    options.release = 22\n}\n");
        gradle(":core:axlLspConfig").build();
        String json = Files.readString(project.resolve("core/build/axl/axl.json"));
        assertTrue(json.contains(jsonString(project.resolve("core/src/main/axl"))), json);
        assertTrue(json.contains("\"strictNull\": true"), json);
        assertTrue(json.contains("\"trustedPackages\": []"), json);
        assertTrue(json.contains("\"allOpen\": [\"core.Proxied\"]"), json);
        assertTrue(json.contains(jsonString(project.resolve("core/src/main/java"))), json);
        assertTrue(json.contains("axl-runtime"), json);
        assertTrue(!json.contains("generated"), json);
        String[] modules = json.split("\"sourceRoots\"");
        assertEquals(3, modules.length, json);
        assertTrue(!modules[1].contains("junit-jupiter") && !modules[1].contains(jsonPath(project.resolve("core/src/test"))), modules[1]);
        assertTrue(modules[2].contains("junit-jupiter") && modules[2].contains(jsonPath(project.resolve("core/build/classes"))),
                modules[2]);
        assertTrue(modules[2].contains("[" + jsonString(project.resolve("core/src/test/axl")) + ", "
                + jsonString(project.resolve("core/src/main/axl")) + "]"), modules[2]);
        assertTrue(modules[2].contains("\"javaSourcepath\": [" + jsonString(project.resolve("core/src/main/java")) + "]"), modules[2]);
        assertTrue(modules[1].contains("\"nullAway\": true,\n      \"checkJava\": true,\n      \"testCode\": false,\n      \"javaRelease\": 21,\n      \"inlineElvis\": true"), modules[1]);
        assertTrue(modules[2].contains("\"nullAway\": true,\n      \"checkJava\": true,\n      \"testCode\": true,\n      \"javaRelease\": 22,\n      \"inlineElvis\": true"), modules[2]);
    }

    @Test
    void writesLanguageServerConfigWithTheSourcesOfProjectDependencies() throws IOException {
        gradle(":app:axlLspConfig").build();
        String json = Files.readString(project.resolve("app/build/axl/axl.json"));
        assertTrue(json.contains("[" + jsonString(project.resolve("app/src/main/axl")) + ", "
                + jsonString(project.resolve("core/src/main/axl")) + "]"), json);
        assertTrue(json.contains("\"javaSourcepath\": [" + jsonString(project.resolve("core/src/main/java")) + "]"), json);
        assertTrue(json.contains(jsonPath(project.resolve("core/build"))), json);
    }

    @Test
    void writesLanguageServerConfigWithoutTheImplementationLibrariesOfProjectDependencies() throws IOException {
        Path build = project.resolve("core/build.gradle.kts");
        Files.writeString(build, Files.readString(build) + """
                dependencies {
                    api(files("libs/shared.jar"))
                    implementation(files("libs/internal.jar"))
                }
                """);
        gradle(":core:axlLspConfig", ":app:axlLspConfig").build();
        String core = Files.readString(project.resolve("core/build/axl/axl.json"));
        assertTrue(core.contains("shared.jar") && core.contains("internal.jar"), core);
        String app = Files.readString(project.resolve("app/build/axl/axl.json"));
        assertTrue(app.contains("shared.jar") && !app.contains("internal.jar"), app);
    }

    @Test
    void writesLanguageServerConfigWithoutCompiling() throws IOException {
        Path titles = project.resolve("core/src/main/axl/core/Titles.axl");
        Files.writeString(titles, Files.readString(titles) + "\nfn broken() -> Int = \"x\"\n");
        BuildResult result = gradle(":core:axlLspConfig", ":app:axlLspConfig", "--configuration-cache").build();
        assertEquals(null, result.task(":core:generateAxl"));
        assertEquals(null, result.task(":core:compileJava"));
        assertTrue(Files.exists(project.resolve("app/build/axl/axl.json")));
    }

    @Test
    void reusesConfigurationCache() {
        gradle("build", "--configuration-cache").build();
        BuildResult again = gradle("build", "--configuration-cache").build();
        assertTrue(again.getOutput().contains("Reusing configuration cache."), again.getOutput());
    }

    @Test
    void worksWithGradle85() {
        BuildResult result = gradle("build").withGradleVersion("8.5").build();
        assertEquals(TaskOutcome.SUCCESS, result.task(":core:test").getOutcome());
    }
}
