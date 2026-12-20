package org.axl.intellij.annotate;

import com.intellij.codeInsight.daemon.impl.AnnotationHolderImpl;
import com.intellij.lang.annotation.Annotation;
import com.intellij.lang.annotation.AnnotationSession;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.testFramework.PsiTestUtil;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;
import org.axl.intellij.psi.AxlFile;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

public class AxlExternalAnnotatorTest extends LightJavaCodeInsightFixtureTestCase {

    public void testRunsTheCheckOnceForTheFilesOfAModuleUntilAFileChanges() {
        AtomicInteger runs = new AtomicInteger();
        Function<List<String>, List<String>> runner = command -> List.of("run " + runs.incrementAndGet());
        List<String> command = List.of("axl", "check", getTestName(false));
        var first = new AxlExternalAnnotator.Request(getModule(), "/src/A.axl", command, 1);
        var second = new AxlExternalAnnotator.Request(getModule(), "/src/B.axl", command, 1);
        var changed = new AxlExternalAnnotator.Request(getModule(), "/src/A.axl", command, 2);

        assertEquals(List.of("run 1"), AxlExternalAnnotator.output(first, runner));
        assertEquals(List.of("run 1"), AxlExternalAnnotator.output(second, runner));
        assertEquals(List.of("run 2"), AxlExternalAnnotator.output(changed, runner));
    }

    public void testLeavesOutWhatTheTranslatorShowsAlready() {
        AxlFile file = (AxlFile) myFixture.configureByText("Main.axl", """
                package app

                fn f(n: Int, name: String) {
                    for (i in n downTo 0) {
                        println("Hello $name")
                    }
                }
                """);
        // `axl check` prints the warnings of the translator with the code of the message, and javac's errors.
        String downTo = "`downTo` is deprecated and will be removed; read both bounds once in order and count up with a "
                + "`for` loop. Check that the count fits before subtracting the bounds [AXL001]";
        String template = "Axolotl has no string templates, so `$` stays in the text; join the parts with `+`: `\"value is \" + x` [AXL001]";
        assertTrue(AxlExternalAnnotator.translatorProblems(file).contains("4:17:" + downTo.replace(" [AXL001]", "")));
        var holder = new AnnotationHolderImpl(new AnnotationSession(file), false);
        List<AxlExternalAnnotator.Problem> problems = List.of(
                new AxlExternalAnnotator.Problem(4, 17, false, downTo),
                new AxlExternalAnnotator.Problem(5, 17, false, template),
                new AxlExternalAnnotator.Problem(5, 9, true, "incompatible types: String cannot be converted to int [AXL100]"),
                new AxlExternalAnnotator.Problem(4, 9, false, downTo));
        holder.runAnnotatorWithContext(file, (element, h) -> new AxlExternalAnnotator().apply(file, problems, h));
        // A message at another place is another problem.
        assertEquals(List.of("incompatible types: String cannot be converted to int [AXL100]", downTo),
                holder.stream().map(Annotation::getMessage).toList());
    }

    public void testLeavesTheErrorsToTheLanguageServerOnlyWhileItRuns() {
        myFixture.configureByText("Main.axl", "package app\n");
        assertFalse(AxlServer.languageServerRuns(getProject()));
        try {
            AxlServer.useLanguageServer(getProject(), () -> false);
            assertFalse(AxlServer.languageServerRuns(getProject()));
            AxlServer.useLanguageServer(getProject(), () -> true);
            assertTrue(AxlServer.languageServerRuns(getProject()));
        } finally {
            AxlServer.useLanguageServer(getProject(), null);
        }
    }

    public void testChecksWithTheOptionsOfTheBuild() throws IOException {
        VirtualFile main = myFixture.addFileToProject("app/Main.axl", "package app\n").getVirtualFile();
        assertEquals(List.of(), AxlExternalAnnotator.optionsOf(main));
        VirtualFile description = myFixture.addFileToProject("target/axl/axl.json", "{\"sourceRoots\": [\"app\"], "
                + "\"trustedPackages\": [\"picocli\", \"lib.Legacy\"], \"allOpen\": [\"app.Proxied\"]}").getVirtualFile();
        assertEquals(List.of("--trust", "picocli,lib.Legacy", "--all-open", "app.Proxied"), AxlExternalAnnotator.optionsOf(main));
        WriteAction.run(() -> VfsUtil.saveText(description, "{\"sourceRoots\": [\"app\"], \"strictNull\": false}"));
        assertEquals(List.of("--no-strict-null"), AxlExternalAnnotator.optionsOf(main));
    }

    public void testChecksATestWithTheTestAndProductionRoots() throws IOException {
        VirtualFile main = myFixture.addFileToProject("app/Main.axl", "package app\n").getVirtualFile();
        VirtualFile tests = myFixture.getTempDirFixture().findOrCreateDir("tests");
        PsiTestUtil.addSourceRoot(getModule(), tests, true);
        try {
            VirtualFile test = myFixture.addFileToProject("tests/app/MainTest.axl", "package app\n").getVirtualFile();
            String production = main.getParent().getParent().getPath();

            assertEquals(List.of(production), AxlExternalAnnotator.sourceRoots(getModule(), main));
            List<String> roots = AxlExternalAnnotator.sourceRoots(getModule(), test);
            assertTrue(roots.toString(), roots.containsAll(List.of(production, tests.getPath())));
        } finally {
            PsiTestUtil.removeSourceRoot(getModule(), tests);
        }
    }
}
