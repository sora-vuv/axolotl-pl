plugins {
    base
}

// The corpus builds against the artifacts that the functional tests of the plugin use.
val publishToTestRepo = listOf(
    ":axl-runtime",
    ":axl-compiler",
    ":axl-compiler-javac",
    ":axl-smap",
    ":axl-gradle-plugin",
).map { "$it:publishAllPublicationsToTestRepoRepository" }

val axlVersion = project.version.toString()

// The ports need only the JDK and test libraries, so they run in this build, as part of `check`.
val ports = tasks.register<GradleBuild>("ports") {
    description = "Builds the ports of Java libraries in corpus/ports and runs their tests."
    group = "verification"
    dependsOn(publishToTestRepo)
    dir = file("ports")
    tasks = listOf("check")
    startParameter.projectProperties = mapOf("axlVersion" to axlVersion)
}

tasks.check {
    dependsOn(ports)
}

// Each application is a separate build in its own Gradle process: they apply framework plugins (Spring Boot,
// Quarkus, Micronaut, protobuf) of different versions, and download far more than `check` should.
val apps = listOf(
    "spring-boot3-bookshelf",
    "spring-boot4-bookshelf",
    "picocli-ledger",
    "micronaut-inventory",
    "javalin-tasks",
    "quarkus-shop",
    "grpc-library",
    "newcomer",
    "kotlin-dev",
)
val windows = System.getProperty("os.name").startsWith("Windows")
val wrapper = rootDir.resolve(if (windows) "gradlew.bat" else "gradlew").absolutePath
val start = gradle.startParameter
val appBuilds = apps.map { app ->
    tasks.register<Exec>("app-$app") {
        description = "Builds corpus/apps/$app and runs its tests."
        group = "verification"
        dependsOn(publishToTestRepo)
        executable = wrapper
        args("-p", file("apps/$app").absolutePath, "--no-daemon", "-PaxlVersion=$axlVersion")
        args("--gradle-user-home", start.gradleUserHomeDir.absolutePath)
        if (start.isOffline) {
            args("--offline")
        }
        args("build")
    }
}
// One build at a time: each application build starts its own Gradle daemon and test JVMs.
appBuilds.first().configure { mustRunAfter(ports) }
appBuilds.zipWithNext { a, b -> b.configure { mustRunAfter(a) } }

tasks.register("corpus") {
    description = "Builds every project of the corpus (corpus/README.md) and runs its tests."
    group = "verification"
    dependsOn(ports, appBuilds)
}

tasks.clean {
    delete(fileTree("ports") { include("build/**", "*/build/**") })
    delete(fileTree("apps") { include("*/build/**", "*/*/build/**") })
}
