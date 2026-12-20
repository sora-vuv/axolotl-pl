plugins {
    application
    id("org.axl.lang")
}

group = "example"
version = "0.0.1"

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

application {
    mainClass = "tasks.App"
    applicationDefaultJvmArgs = listOf("-Xmx512m")
}

val javalin = "6.7.0"
val jdbi = "3.55.0"
val jackson = "2.22.4"

dependencies {
    implementation("io.javalin:javalin:$javalin")
    implementation("com.fasterxml.jackson.core:jackson-databind:$jackson")
    implementation("com.fasterxml.jackson.module:jackson-module-parameter-names:$jackson")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:$jackson")
    implementation("org.jdbi:jdbi3-core:$jdbi")
    implementation("org.jdbi:jdbi3-sqlobject:$jdbi")
    implementation("com.h2database:h2:2.3.232")
    runtimeOnly("org.slf4j:slf4j-simple:2.0.17")

    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.javalin:javalin-testtools:$javalin")
    testImplementation("org.assertj:assertj-core:3.27.7")
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "512m"
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

axl {
    strictNull = findProperty("strictNull") == "true"
    trustedPackages = (findProperty("trust")?.toString() ?: "").split(",").filter { it.isNotBlank() }
}
if (findProperty("strictTests") != "true") {
    tasks.named<org.axl.gradle.GenerateAxlTask>("generateTestAxl") { strictNull = false }
}

// Report every error (javac stops at 100), for counting strict-mode errors.
tasks.withType<JavaCompile>().configureEach { options.compilerArgs.addAll(listOf("-Xmaxerrs", "1000")) }
