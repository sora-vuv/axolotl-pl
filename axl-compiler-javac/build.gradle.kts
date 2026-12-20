plugins {
    `java-library`
    `maven-publish`
}

dependencies {
    api(project(":axl-compiler"))
    implementation(project(":axl-runtime"))
    testRuntimeOnly(libs.errorprone.core)
    testRuntimeOnly(libs.nullaway)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

// The diagnostics plugin uses javac internals, which cannot be exported together with --release.
tasks.compileJava {
    options.release = null as Int?
    options.compilerArgs.addAll(listOf("api", "code", "processing", "util").map { "--add-exports=jdk.compiler/com.sun.tools.javac.$it=ALL-UNNAMED" })
}

// Structural metadata tests inspect the same javac views as the diagnostics plugin.
tasks.compileTestJava {
    options.release = null as Int?
    options.compilerArgs.addAll(listOf("api", "code", "util").map { "--add-exports=jdk.compiler/com.sun.tools.javac.$it=ALL-UNNAMED" })
}

tasks.javadoc {
    (options as StandardJavadocDocletOptions).addMultilineStringsOption("-add-exports").value =
        listOf("api", "code", "processing", "util").map { "jdk.compiler/com.sun.tools.javac.$it=ALL-UNNAMED" }
}

val conformanceDir = rootProject.layout.projectDirectory.dir("tests/conformance")
val docsDir = rootProject.layout.projectDirectory.dir("docs")

tasks.test {
    @Suppress("UNCHECKED_CAST")
    jvmArgs(rootProject.extra["errorProneJvmArgs"] as List<String>)
    inputs.dir(conformanceDir).withPropertyName("conformance").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(docsDir).withPropertyName("docs").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("axl.conformance", conformanceDir.asFile.absolutePath)
    systemProperty("axl.docs", docsDir.asFile.absolutePath)
    systemProperty("axl.updateGolden", providers.gradleProperty("updateGolden").getOrElse("false"))
}

tasks.jar {
    manifest.attributes("Automatic-Module-Name" to "org.axl.javac")
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
}
