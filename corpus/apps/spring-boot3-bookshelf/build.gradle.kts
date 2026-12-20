plugins {
    java
    id("org.springframework.boot") version "3.5.16"
    id("io.spring.dependency-management") version "1.1.7"
    id("org.axl.lang")
}

group = "example"
version = "0.0.1"

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    runtimeOnly("com.h2database:h2")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")
    developmentOnly("org.springframework.boot:spring-boot-devtools")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Strict null mode (values from unannotated Java are nullable) for the main sources. The tests keep the default mode,
// since AssertJ, Mockito and Jackson have no nullness annotations; the plugin has one setting for all source sets.
axl {
    strictNull = true
}
tasks.named<org.axl.gradle.GenerateAxlTask>("generateTestAxl") { strictNull = false }
tasks.named<JavaCompile>("compileTestJava") {
    options.compilerArgumentProviders.filterIsInstance<org.axl.gradle.DiagnosticsArguments>().forEach { it.strictNull = false }
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    jvmArgs("-Xmx512m")
}

