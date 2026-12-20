plugins {
    application
    id("org.axl.lang")
}

group = "example"
version = "1.2.0"

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    implementation("info.picocli:picocli:4.7.7")
    annotationProcessor("info.picocli:picocli-codegen:4.7.7")
    implementation(platform("com.fasterxml.jackson:jackson-bom:2.22.4"))
    implementation("com.fasterxml.jackson.core:jackson-databind")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-csv")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310")
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass = "ledger.Ledger"
    applicationDefaultJvmArgs = listOf("-Xmx256m")
}

// picocli-codegen checks the annotations at compile time and writes the GraalVM configuration.
tasks.compileJava {
    options.compilerArgs.add("-Aproject=${project.group}/${project.name}")
}

tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("ledger/version.properties") { expand("version" to version) }
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "512m"
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

// -PstrictNull compiles with strict null mode (values from unannotated Java are nullable).
axl {
    strictNull = providers.gradleProperty("strictNull").isPresent
}
