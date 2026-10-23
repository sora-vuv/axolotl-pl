package org.axl.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Quarkus dev mode with the axl-quarkus extension: an edited .axl file is compiled on the next request. */
class QuarkusDevModeFunctionalTest {

    private static final String QUARKUS = "3.40.1.1";
    private static final String AXL = System.getProperty("axl.version");
    private static final Path TEST_REPO = Path.of(System.getProperty("axl.testRepo"));

    @TempDir
    Path project;

    @Test
    void anEditedAxlFileIsCompiledWithTheBuildOptionsAndReportsItsLines() throws Exception {
        project = project.toRealPath();
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        String repo = TEST_REPO.toUri().toString();
        write("settings.gradle.kts", """
                pluginManagement {
                    repositories {
                        maven { url = uri("%s") }
                        gradlePluginPortal()
                        mavenCentral()
                    }
                }
                dependencyResolutionManagement {
                    repositories {
                        maven { url = uri("%s") }
                        mavenCentral()
                    }
                }
                rootProject.name = "greeter"
                """.formatted(repo, repo));
        write("build.gradle.kts", """
                plugins {
                    java
                    id("io.quarkus") version "%s"
                    id("org.axl.lang") version "%s"
                }

                dependencies {
                    implementation(enforcedPlatform("io.quarkus:quarkus-bom:%s"))
                    implementation("io.quarkus:quarkus-rest")
                    implementation("org.axl:axl-quarkus:%s")
                }

                axl {
                    strictNull = false
                }

                tasks.named<io.quarkus.gradle.tasks.QuarkusDev>("quarkusDev") {
                    jvmArguments.add("-Xmx384m")
                }
                """.formatted(QUARKUS, AXL, QUARKUS, AXL));
        write("gradle.properties", "org.gradle.jvmargs=-Xmx768m -Daxl.quarkusDevTest=true\n");
        write("src/main/resources/application.properties", """
                quarkus.http.port=%d
                quarkus.analytics.disabled=true
                """.formatted(port));
        // Without nullness annotations: strict null mode, which the build turns off, rejects its value.
        write("src/main/java/app/Legacy.java", """
                package app;

                public class Legacy {
                    public static String name() {
                        return "legacy";
                    }
                }
                """);
        String hello = """
                package app

                import jakarta.ws.rs.GET
                import jakarta.ws.rs.Path
                import java.util.List

                @Path("/hello")
                class Hello {
                    @GET
                    fn hello() -> String = "plain at " + List.of(Exception().getStackTrace()).get(0).toString()

                    private fn shout(name: String) -> String = name.toUpperCase()
                }
                """;
        write("src/main/axl/app/Hello.axl", hello);

        GradleRunner runner = GradleRunner.create().withProjectDir(project.toFile()).forwardOutput()
                .withArguments("quarkusDev", "--stacktrace", "-Dquarkus.console.enabled=false");
        CompletableFuture<BuildResult> build = CompletableFuture.supplyAsync(runner::run);
        try {
            assertEquals("plain at app.Hello.hello(Hello.axl:10)", answer(port, "plain", Duration.ofMinutes(6)));
            write("src/main/axl/app/Hello.axl", hello.replace("@Path", "// Two more lines\n\n@Path")
                    .replace("\"plain at \"", "shout(Legacy.name()) + \" at \""));
            assertEquals("LEGACY at app.Hello.hello(Hello.axl:12)", answer(port, "LEGACY", Duration.ofMinutes(1)));
        } finally {
            // Ends quarkusDev, whose dev mode JVM is the one process with the project in its command line.
            ProcessHandle.allProcesses().filter(p -> p.info().commandLine().orElse("").contains(project.toString()))
                    .forEach(ProcessHandle::destroy);
            build.get(2, TimeUnit.MINUTES);
        }
    }

    private void write(String path, String text) throws IOException {
        Path file = project.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    /** Asks until the answer contains the text, since each request lets dev mode look for changes. */
    private static String answer(int port, String text, Duration timeout) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/hello")).build();
        long end = System.nanoTime() + timeout.toNanos();
        String last = "";
        while (System.nanoTime() < end) {
            try {
                last = client.send(request, HttpResponse.BodyHandlers.ofString()).body();
                if (last.contains(text)) {
                    return last;
                }
            } catch (IOException e) {
                last = e.toString();
            }
            Thread.sleep(500);
        }
        return last;
    }
}
