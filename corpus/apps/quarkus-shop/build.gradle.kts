plugins {
    java
    id("io.quarkus") version "3.40.1.1"
    id("org.axl.lang")
}

group = "example"
version = "0.0.1"

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

val quarkusVersion: String by project

dependencies {
    implementation(enforcedPlatform("io.quarkus:quarkus-bom:$quarkusVersion"))
    implementation("io.quarkus:quarkus-arc")
    implementation("io.quarkus:quarkus-rest")
    implementation("io.quarkus:quarkus-rest-jackson")
    implementation("io.quarkus:quarkus-hibernate-validator")
    implementation("io.quarkus:quarkus-hibernate-orm-panache")
    implementation("io.quarkus:quarkus-jdbc-h2")
    implementation("io.quarkus:quarkus-scheduler")
    testImplementation("io.quarkus:quarkus-junit5")
    testImplementation("io.quarkus:quarkus-junit5-mockito")
    testImplementation("io.rest-assured:rest-assured")
}

// Strict null mode is the plugin's default; -PstrictNull=false turns it off, -Ptrust=a,b trusts packages.
axl {
    findProperty("strictNull")?.let { strictNull = it == "true" }
    trustedPackages = (findProperty("trust")?.toString() ?: "").split(",").filter { it.isNotBlank() }
}
if (findProperty("strictTests") != "true") {
    tasks.named<org.axl.gradle.GenerateAxlTask>("generateTestAxl") { strictNull = false }
}

tasks.withType<Test> {
    systemProperty("java.util.logging.manager", "org.jboss.logmanager.LogManager")
    maxHeapSize = "512m"
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}


tasks.named<io.quarkus.gradle.tasks.QuarkusDev>("quarkusDev") {
    jvmArguments.add("-Xmx512m")
}
