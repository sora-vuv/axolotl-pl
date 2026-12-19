plugins {
    java
}

val jmh = sourceSets.create("jmh")

val axl: Configuration = configurations.create("axl") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    "jmhImplementation"(project(":axl-runtime"))
    "jmhImplementation"(libs.jmh.core)
    "jmhAnnotationProcessor"(libs.jmh.generator)
    axl(project(":axl-cli"))
}

// translateBenchmarks needs the runtime jar task even with --configure-on-demand.
val runtimeProject = evaluationDependsOn(":axl-runtime")

// The benchmarks written in Axolotl (src/jmh/axl) are translated and compiled by this build of the compiler, as
// `axl build` does it, and their classes go on the class path of the Java benchmarks that call them. The generated
// Java is kept in build/benchmarks-axl/java to read.
val translateBenchmarks = tasks.register<JavaExec>("translateBenchmarks") {
    description = "Translates and compiles the Axolotl sources of the benchmarks."
    val sources = layout.projectDirectory.dir("src/jmh/axl")
    val output = layout.buildDirectory.dir("benchmarks-axl")
    val runtime = runtimeProject.tasks.named<Jar>("jar").flatMap { it.archiveFile }
    inputs.dir(sources)
    inputs.files(axl)
    outputs.dir(output)
    classpath = axl
    mainClass = "org.axl.cli.Main"
    @Suppress("UNCHECKED_CAST")
    jvmArgs(rootProject.extra["errorProneJvmArgs"] as List<String>)
    argumentProviders.add(CommandLineArgumentProvider {
        val root = output.get().asFile
        root.deleteRecursively()
        listOf(
            "build", sources.asFile.path,
            "-s", root.resolve("java").path,
            "-d", root.resolve("classes").path,
            "--no-smap",
            // A daemon would outlive the build, with the classes of this build loaded.
            "--no-daemon",
            "-cp", runtime.get().asFile.path,
        )
    })
}

dependencies {
    "jmhImplementation"(files(translateBenchmarks.map { layout.buildDirectory.dir("benchmarks-axl/classes").get() }).builtBy(translateBenchmarks))
}

// Not part of `check`: run with `./gradlew :benchmarks:jmh`. `-PjmhInclude=Programs` runs the benchmarks whose name
// matches that regular expression; `-PjmhArgs="-f 1 -wi 3 -i 3"` passes other options of JMH.
tasks.register<JavaExec>("jmh") {
    description = "Runs the JMH benchmarks."
    classpath = jmh.runtimeClasspath
    mainClass = "org.openjdk.jmh.Main"
    args("-rf", "text", "-rff", layout.buildDirectory.file("jmh-result.txt").get().asFile.path)
    providers.gradleProperty("jmhArgs").orNull?.split(" ")?.filter { it.isNotEmpty() }?.let { args(it) }
    providers.gradleProperty("jmhInclude").orNull?.let { args(it) }
}
