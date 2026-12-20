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
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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
        String marker = "-Daxl.devTestId=" + UUID.randomUUID();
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
                    jvmArguments.add("%s")
                    jvmArguments.add("-Xmx384m")
                }
                """.formatted(QUARKUS, AXL, QUARKUS, AXL, marker));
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
            assertEquals("plain at app.Hello.hello(Hello.axl:10)", answer(build, port, "plain", Duration.ofMinutes(6)));
            write("src/main/axl/app/Hello.axl", hello.replace("@Path", "// Two more lines\n\n@Path")
                    .replace("\"plain at \"", "shout(Legacy.name()) + \" at \""));
            assertEquals("LEGACY at app.Hello.hello(Hello.axl:12)", answer(build, port, "LEGACY", Duration.ofMinutes(1)));
        } finally {
            boolean stopped = !build.isDone() && stopDevMode(marker);
            try {
                build.get(2, TimeUnit.MINUTES);
            } catch (TimeoutException timeout) {
                throw new AssertionError("quarkusDev did not finish, JVM termination requested: " + stopped, timeout);
            }
        }
    }

    private static boolean stopDevMode(String marker) throws IOException, InterruptedException {
        // Windows ProcessHandle.Info has no command line. jps can read the dev JVM's unique
        // property even when TestKit launched it through a separate Gradle daemon.
        String tool = java.io.File.separatorChar == '\\' ? "jps.exe" : "jps";
        Path jps = Path.of(System.getProperty("java.home"), "bin", tool);
        Process probe = new ProcessBuilder(jps.toString(), "-v").start();
        // Read the pipe while jps runs. Keep unrelated JVM arguments out of files and logs.
        probe.onExit().orTimeout(30, TimeUnit.SECONDS).exceptionally(error -> probe.destroyForcibly());
        try (var lines = probe.inputReader()) {
            boolean stopped = false;
            for (String line; (line = lines.readLine()) != null;) {
                String[] fields = line.split("\\s+");
                if (Arrays.asList(fields).contains(marker)) {
                    stopped |= ProcessHandle.of(Long.parseLong(fields[0])).map(ProcessHandle::destroy).orElse(false);
                }
            }
            assertEquals(0, probe.waitFor(), "jps failed");
            return stopped;
        }
    }

    private void write(String path, String text) throws IOException {
        Path file = project.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    /** Asks until the answer contains the text, since each request lets dev mode look for changes. */
    private static String answer(CompletableFuture<BuildResult> build, int port, String text, Duration timeout)
            throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/hello"))
                .timeout(timeout).build();
        long end = System.nanoTime() + timeout.toNanos();
        String last = "";
        while (System.nanoTime() < end) {
            if (build.isDone()) {
                build.get();
                throw new AssertionError("quarkusDev exited before answering " + text + ", last reply: " + last);
            }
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
