plugins {
    java
    id("org.springframework.boot") version "4.1.2"
    id("io.spring.dependency-management") version "1.1.7"
    id("org.axl.lang")
}

group = "example"
version = "0.0.1"

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    runtimeOnly("com.h2database:h2")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")
    developmentOnly("org.springframework.boot:spring-boot-devtools")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jdbc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-jackson-test")
    testImplementation("org.springframework.boot:spring-boot-resttestclient")
    testImplementation("org.springframework.boot:spring-boot-restclient")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Null mode, chosen on the command line:
//   -PstrictMain=true    strict null mode for the main sources
//   -PstrictTests=true   strict null mode for the test sources
//   -Ptrust=a,b          trustedPackages
val strictMain = findProperty("strictMain") == "true"
val strictTests = findProperty("strictTests") == "true"
val trust = ((findProperty("trust") as String?) ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
axl {
    strictNull = strictMain
    trustedPackages = trust
}
tasks.named<org.axl.gradle.GenerateAxlTask>("generateTestAxl") { strictNull = strictTests }
tasks.withType<JavaCompile>().configureEach { options.compilerArgs.addAll(listOf("-Xmaxerrs", "10000")) }

tasks.test {
    useJUnitPlatform()
    jvmArgs("-Xmx512m")
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    jvmArgs("-Xmx512m")
}

