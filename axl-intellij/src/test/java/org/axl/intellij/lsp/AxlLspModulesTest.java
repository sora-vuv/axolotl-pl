package org.axl.intellij.lsp;

import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.testFramework.PsiTestUtil;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;
import java.io.IOException;
import java.util.List;
import java.util.Map;

public class AxlLspModulesTest extends LightJavaCodeInsightFixtureTestCase {

    public void testDescribesTheProductionAndTestSourcesOfAModule() throws IOException {
        VirtualFile main = myFixture.addFileToProject("app/Main.axl", "package app\n").getVirtualFile();
        String production = main.getParent().getParent().getPath();
        VirtualFile tests = myFixture.getTempDirFixture().findOrCreateDir("tests");
        PsiTestUtil.addSourceRoot(getModule(), tests, true);
        try {
            List<Map<String, Object>> modules = AxlLspModules.of(getProject());

            assertEquals(2, modules.size());
            assertEquals(List.of(production), modules.get(0).get("sourceRoots"));
            assertEquals(List.of(tests.getPath(), production), modules.get(1).get("sourceRoots"));
            assertEquals(List.of(tests.getPath()), modules.get(1).get("javaSourceRoots"));
            assertEquals(List.of(production), modules.get(1).get("javaSourcepath"));
            assertNotNull(modules.get(0).get("root"));
            // Without a description of the build: Error Prone and NullAway on the code of .axl files, and a test source set is test code.
            assertEquals(true, modules.get(0).get("nullAway"));
            assertEquals(false, modules.get(0).get("checkJava"));
            assertEquals(false, modules.get(0).get("testCode"));
            assertEquals(true, modules.get(1).get("testCode"));
            assertEquals(false, modules.get(0).get("inlineElvis"));
            assertFalse(modules.get(0).containsKey("javaRelease"));
        } finally {
            PsiTestUtil.removeSourceRoot(getModule(), tests);
        }
    }

    public void testPassesTheOptionsOfTheBuild() {
        VirtualFile main = myFixture.addFileToProject("app/Main.axl", "package app\n").getVirtualFile();
        assertEquals(true, AxlLspModules.of(getProject()).getFirst().get("strictNull"));
        myFixture.addFileToProject("build/axl/axl.json", "{\"sourceRoots\": [\"" + main.getParent().getParent().getPath()
                + "\"], \"strictNull\": false, \"trustedPackages\": [\"picocli\"], \"allOpen\": [\"app.Proxied\"]}");
        Map<String, Object> module = AxlLspModules.of(getProject()).getFirst();
        assertEquals(false, module.get("strictNull"));
        assertEquals(List.of("picocli"), module.get("trustedPackages"));
        assertEquals(List.of("app.Proxied"), module.get("allOpen"));
    }

    public void testPassesWhatTheBuildSaysOfErrorProneTheReleaseAndTheElvis() {
        VirtualFile main = myFixture.addFileToProject("app/Main.axl", "package app\n").getVirtualFile();
        myFixture.addFileToProject("build/axl/axl.json", "{\"sourceRoots\": [\"" + main.getParent().getParent().getPath()
                + "\"], \"nullAway\": false, \"checkJava\": true, \"testCode\": true, \"javaRelease\": 17, \"inlineElvis\": true}");
        Map<String, Object> module = AxlLspModules.of(getProject()).getFirst();
        assertEquals(false, module.get("nullAway"));
        assertEquals(true, module.get("checkJava"));
        assertEquals(true, module.get("testCode"));
        assertEquals(17, module.get("javaRelease"));
        assertEquals(true, module.get("inlineElvis"));
    }

    public void testTellsWhetherTheModulesChangedSinceTheServerStarted() throws IOException {
        myFixture.addFileToProject("app/Main.axl", "package app\n");
        AxlLspModules.forServer(getProject());
        assertFalse(AxlLspModules.changed(getProject()));
        VirtualFile tests = myFixture.getTempDirFixture().findOrCreateDir("tests");
        PsiTestUtil.addSourceRoot(getModule(), tests, true);
        try {
            assertTrue(AxlLspModules.changed(getProject()));
        } finally {
            PsiTestUtil.removeSourceRoot(getModule(), tests);
        }
    }
}
