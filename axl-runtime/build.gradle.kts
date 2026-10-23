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

// The documentation is the API of every library written in Axolotl; a malformed comment fails the check.
tasks.check {
    dependsOn(tasks.javadoc)
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "axl-runtime"
            from(components["java"])
        }
    }
}
