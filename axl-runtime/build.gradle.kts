plugins {
    `java-library`
    `maven-publish`
}

dependencies {
    api(libs.jspecify)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

java {
    withSourcesJar()
    withJavadocJar()
}

tasks.javadoc {
    // Nulls and Attempts are for generated code and their methods stay undocumented; malformed comments are errors.
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:all,-missing", "-quiet")
}

// Every library written in Axolotl depends on the runtime, so it depends on JSpecify and nothing else.
val verifyDependencies = tasks.register("verifyDependencies") {
    description = "Checks that the runtime depends on JSpecify only."
    group = "verification"
    val dependencies = configurations.runtimeClasspath.flatMap { classpath ->
        classpath.incoming.artifacts.resolvedArtifacts.map { artifacts -> artifacts.map { it.id.componentIdentifier.displayName }.sorted() }
    }
    inputs.property("dependencies", dependencies)
    doLast {
        val found = dependencies.get()
        if (found.size != 1 || !found.single().startsWith("org.jspecify:jspecify:")) {
            throw GradleException("axl-runtime may depend on JSpecify only, but its runtime classpath is $found")
        }
    }
}

tasks.check {
    dependsOn(verifyDependencies)
}

// The documentation is the API of every library written in Axolotl; a malformed comment fails the check.
tasks.check {
    dependsOn(tasks.javadoc)
}

// The module name of the jar for modular callers; it stays the name earlier versions derived from the file, not the package axl.lang.
tasks.jar {
    manifest.attributes("Automatic-Module-Name" to "axl.runtime")
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "axl-runtime"
            from(components["java"])
        }
    }
}
