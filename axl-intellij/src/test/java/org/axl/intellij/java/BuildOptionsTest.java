package org.axl.intellij.java;

import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.testFramework.LightProjectDescriptor;
import com.intellij.testFramework.PsiTestUtil;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;
import java.nio.file.Path;
import java.util.List;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.Translator;
import org.axl.intellij.psi.AxlFile;
import org.jetbrains.annotations.NotNull;

public class BuildOptionsTest extends LightJavaCodeInsightFixtureTestCase {

    @Override
    protected @NotNull LightProjectDescriptor getProjectDescriptor() {
        return JAVA_21;
    }

    public void testReadsTheOptionsOfTheEntryThatListsTheFile() throws Exception {
        VirtualFile main = myFixture.addFileToProject("main/app/A.axl", "package app\n").getVirtualFile();
        VirtualFile test = myFixture.addFileToProject("test/app/ATest.axl", "package app\n").getVirtualFile();
        VirtualFile other = myFixture.addFileToProject("other/app/B.axl", "package app\n").getVirtualFile();
        VirtualFile description = myFixture.addFileToProject("build/axl/axl.json", """
                {
                  "modules": [
                    {"sourceRoots": ["main"], "strictNull": false, "trustedPackages": [], "allOpen": ["app.Proxied"]},
                    {"sourceRoots": ["test", "main"], "strictNull": true, "trustedPackages": ["picocli"], "allOpen": ["app.Proxied"]}
                  ]
                }
                """).getVirtualFile();
        assertEquals(new BuildOptions(false, List.of(), List.of("app.Proxied")), BuildOptions.of(main));
        assertEquals(new BuildOptions(true, List.of("picocli"), List.of("app.Proxied")), BuildOptions.of(test));
        assertEquals(BuildOptions.DEFAULT, BuildOptions.of(other));
        assertNull(BuildOptions.find(other));

        WriteAction.run(() -> VfsUtil.saveText(description, "{\"sourceRoots\": [\"main\"], \"nullAway\": false, \"checkJava\": true, "
                + "\"testCode\": true, \"javaRelease\": 17, \"inlineElvis\": true}"));
        assertEquals(new BuildOptions(true, List.of(), List.of(), false, true, true, 17, true), BuildOptions.of(main));

        // Strict null mode is on unless the build turns it off.
        WriteAction.run(() -> VfsUtil.saveText(description, "{\"sourceRoots\": [\"main\"]}"));
        assertEquals(new BuildOptions(true, List.of(), List.of()), BuildOptions.of(main));
        WriteAction.run(() -> VfsUtil.saveText(description, "not json"));
        assertEquals(BuildOptions.DEFAULT, BuildOptions.of(main));
    }

    public void testTranslatesWithTheOptionsOfTheBuild() throws Exception {
        addLibrary();
        // The project's own Java is trusted in strict mode; lib.Texts comes from a jar.
        myFixture.addClass("package app; public class Own { public static String name() { return \"x\"; } }");
        myFixture.addClass("package app; public @interface Proxied {}");
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Names.axl", """
                package app

                import java.util.List
                import java.util.Map
                import lib.Texts

                val name = Texts.join(List.of("a"))

                val key = Map.entry("k", 1).getKey()

                val own = Own.name()

                val trimmed = "a".trim()

                @Proxied
                class Service {
                    fn run() -> String = name
                }
                """);
        // Without a description of the build, in strict null mode, where a JDK entry gives the key its type argument says.
        List<String> errors = translation(file).diagnostics().stream().filter(AxlDiagnostic::isError).map(AxlDiagnostic::message).toList();
        assertEquals(List.of("`name` would be nullable because `join` comes from Java code without nullness annotations; write "
                + "its type: `val name: String = ...!!`, or `String?` if it may be null, or trust the package"), errors);

        VirtualFile description = myFixture.addFileToProject("build/axl/axl.json",
                "{\"sourceRoots\": [\"app\"], \"strictNull\": false}").getVirtualFile();
        Translator.Result lenient = translation(file);
        assertTrue(lenient.unit().javaSource(), lenient.unit().javaSource().contains("@Proxied public static final class Service"));

        WriteAction.run(() -> VfsUtil.saveText(description,
                "{\"sourceRoots\": [\"app\"], \"trustedPackages\": [\"lib\"], \"allOpen\": [\"app.Proxied\"]}"));
        Translator.Result trusted = translation(file);
        assertNotNull(trusted.diagnostics().toString(), trusted.unit());
        assertTrue(trusted.unit().javaSource(), trusted.unit().javaSource().contains("@Proxied public static class Service"));
    }

    /** Puts the jar of src/testLibrary on the module's classpath for the test. */
    private void addLibrary() {
        Path jar = TestLibrary.jar();
        PsiTestUtil.addLibrary(getTestRootDisposable(), getModule(), "lib", jar.getParent() + "/", jar.getFileName().toString());
    }

    private static Translator.Result translation(AxlFile file) {
        return Translator.translate(file.sourcePath(), file.getName(), file.getText(), TranslationOptions.of(file));
    }
}
