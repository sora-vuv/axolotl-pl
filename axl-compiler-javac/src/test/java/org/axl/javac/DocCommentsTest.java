package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DocCommentsTest {
    @Test
    void javadocPreservesLiteralUnicodeExamplesAndBackslashRuns(@TempDir Path work) throws Exception {
        Path source = Path.of(System.getProperty("axl.conformance", "../tests/conformance"))
                .resolve("doc_unicode/src");
        Path generated = work.resolve("generated");
        AxlBuild.Result built = new AxlBuild(source, generated, work.resolve("classes")).run();
        assertTrue(built.success(), built.diagnostics().toString());
        var tool = ToolProvider.getSystemDocumentationTool();
        assertNotNull(tool, "Javadoc requires the full JDK");
        var output = new ByteArrayOutputStream();
        int status = tool.run(null, output, output, "-quiet", "-Xdoclint:html,syntax", "-encoding", "UTF-8",
                "-d", work.resolve("html").toString(), "-classpath", RuntimeClasspath.entries().stream()
                        .map(Path::toString).collect(Collectors.joining(File.pathSeparator)),
                generated.resolve("app/Main.java").toString());
        assertEquals(0, status, output.toString(StandardCharsets.UTF_8));
        String slash = String.valueOf((char) 92);
        String main = Files.readString(work.resolve("html/app/Main.html"));
        for (String text : new String[] {slash + "u000a", slash + "u002a" + slash + "u002f",
                slash + "uuuu0041", "C:" + slash + "users"}) {
            assertTrue(main.contains("<code>" + text + "</code>"), text);
        }
        String enumeration = Files.readString(work.resolve("html/app/Main.Mark.html"));
        for (int count = 1; count <= 4; count++) {
            assertTrue(enumeration.contains("<code>" + slash.repeat(count) + "u0041</code>"), "run " + count);
        }
        String record = Files.readString(work.resolve("html/app/Main.Note.html"));
        assertTrue(record.contains("<code>" + slash + "u0041</code>"), record);
        assertTrue(record.contains("<code>" + slash.repeat(2) + "u0041</code>"), record);
        assertTrue(record.contains("<code>&amp;#92;u0041</code>"), record);
    }
}
