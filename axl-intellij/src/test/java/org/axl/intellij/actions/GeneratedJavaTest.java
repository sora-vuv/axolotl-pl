package org.axl.intellij.actions;

import com.intellij.testFramework.LightProjectDescriptor;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.axl.compiler.Translator;
import org.axl.intellij.java.TranslationOptions;
import org.axl.intellij.psi.AxlFile;
import org.jetbrains.annotations.NotNull;

/** Show Generated Java gives the Java the build generates, read with the IDE's Java model instead of javac. */
public class GeneratedJavaTest extends LightJavaCodeInsightFixtureTestCase {

    @Override
    protected @NotNull LightProjectDescriptor getProjectDescriptor() {
        return JAVA_21;
    }

    public void testWritesDocCommentsAsJavadoc() throws IOException {
        assertGeneratesAsTheBuild("doc_comments");
    }

    public void testWritesNamesInBackticksWithoutThem() throws IOException {
        assertGeneratesAsTheBuild("keyword_names");
    }

    public void testWritesLateProperties() throws IOException {
        assertGeneratesAsTheBuild("late_properties");
    }

    public void testWritesTypeTokens() throws IOException {
        assertGeneratesAsTheBuild("type_tokens");
    }

    public void testWritesVarargParameters() throws IOException {
        assertGeneratesAsTheBuild("vararg_parameters");
    }

    /** Adds the sources of a conformance case to the project and compares each translation with the case's golden Java. */
    private void assertGeneratesAsTheBuild(String name) throws IOException {
        Path dir = Path.of("..", "tests", "conformance", name);
        List<Path> sources;
        try (Stream<Path> files = Files.list(dir.resolve("src/app"))) {
            sources = files.sorted().toList();
        }
        List<AxlFile> files = new ArrayList<>();
        for (Path source : sources) {
            if (myFixture.addFileToProject("app/" + source.getFileName(), Files.readString(source)) instanceof AxlFile file) {
                files.add(file);
            }
        }
        for (AxlFile file : files) {
            String fileName = file.getName();
            Translator.Result result = Translator.translate(file.sourcePath(), file.getName(), file.getText(), TranslationOptions.of(file));
            assertNotNull(name + "/" + fileName + ": " + result.diagnostics(), result.unit());
            Path golden = dir.resolve("expected/app/" + fileName.replace(".axl", ".java"));
            assertEquals(name + "/" + fileName, Files.readString(golden).replace("\r\n", "\n"), result.unit().javaSource());
        }
    }
}
