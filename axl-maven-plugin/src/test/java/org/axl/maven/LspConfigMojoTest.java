package org.axl.maven;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.maven.model.Build;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LspConfigMojoTest {

    private JsonObject write(Path base, int javaRelease, String projectRelease, boolean inlineElvis) throws Exception {
        LspConfigMojo mojo = new LspConfigMojo();
        mojo.project = new MavenProject();
        mojo.project.getModel().setBuild(new Build());
        mojo.project.getBuild().setDirectory(base.resolve("target").toString());
        mojo.project.getBuild().setOutputDirectory(base.resolve("target/classes").toString());
        mojo.project.getBuild().setTestOutputDirectory(base.resolve("target/test-classes").toString());
        if (projectRelease != null) {
            mojo.project.getProperties().setProperty("maven.compiler.release", projectRelease);
        }
        mojo.sourceDirectory = base.resolve("src/main/axl").toFile();
        mojo.testSourceDirectory = base.resolve("src/test/axl").toFile();
        mojo.outputFile = base.resolve("target/axl/axl.json").toFile();
        mojo.javaRelease = javaRelease;
        mojo.inlineElvis = inlineElvis;
        mojo.execute();
        return JsonParser.parseString(Files.readString(mojo.outputFile.toPath())).getAsJsonObject();
    }

    @Test
    void writesTheReleaseAndTheElvisOptionOfEveryModule(@TempDir Path base) throws Exception {
        for (var module : write(base, 17, null, true).getAsJsonArray("modules")) {
            assertEquals(17, module.getAsJsonObject().get("javaRelease").getAsInt());
            assertEquals(true, module.getAsJsonObject().get("inlineElvis").getAsBoolean());
        }
    }

    @Test
    void writesTheReleaseTheProjectSetsInPlaceOfTheDefault(@TempDir Path base) throws Exception {
        for (var module : write(base, 21, "11", false).getAsJsonArray("modules")) {
            assertEquals(11, module.getAsJsonObject().get("javaRelease").getAsInt());
            assertEquals(false, module.getAsJsonObject().get("inlineElvis").getAsBoolean());
        }
    }
}
