plugins {
    id("io.micronaut.application") version "4.6.2"
    id("org.axl.lang")
}

group = "example"
version = "0.0.1"

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

micronaut {
    version("4.10.22")
    runtime("netty")
    testRuntime("junit5")
    processing {
        incremental(true)
        annotations("inventory.*")
    }
}

application { mainClass = "inventory.Application" }

dependencies {
    annotationProcessor("io.micronaut.serde:micronaut-serde-processor")
    annotationProcessor("io.micronaut.validation:micronaut-validation-processor")
    annotationProcessor("io.micronaut.data:micronaut-data-processor")
    implementation("io.micronaut.serde:micronaut-serde-jackson")
    implementation("io.micronaut.cache:micronaut-cache-caffeine")
    implementation("io.micronaut:micronaut-retry")
    implementation("io.micronaut.validation:micronaut-validation")
    implementation("io.micronaut.data:micronaut-data-jdbc")
    implementation("io.micronaut.sql:micronaut-jdbc-hikari")
    implementation("jakarta.validation:jakarta.validation-api")
    runtimeOnly("com.h2database:h2")
    runtimeOnly("ch.qos.logback:logback-classic")
    runtimeOnly("org.yaml:snakeyaml")
    testImplementation("io.micronaut:micronaut-http-client")
    testImplementation("org.mockito:mockito-core")
}

tasks.test {
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    maxHeapSize = "512m"
}
tasks.named<JavaExec>("run") { jvmArgs("-Xmx512m") }

axl {
    // Micronaut's advice (@Around and every annotation that carries it, such as @Retryable, @Cacheable, @Validated,
    // @Transactional and @Refreshable) works on a generated subclass, so those classes must not be final.
    allOpen = listOf("io.micronaut.aop.Around")
    // Strict null mode (values from unannotated Java may be null), trusting Micronaut, whose return types carry no
    // nullness annotations. -PstrictNull=false and -Ptrust=a,b change this.
    strictNull = findProperty("strictNull") != "false"
    trustedPackages = (findProperty("trust")?.toString() ?: "io.micronaut").split(",").filter { it.isNotBlank() }
}
// The tests keep the default null mode (Mockito's argument matchers return null), unless -PstrictTests=true.
if (findProperty("strictTests") != "true") {
    tasks.named<org.axl.gradle.GenerateAxlTask>("generateTestAxl") { strictNull = false }
}

