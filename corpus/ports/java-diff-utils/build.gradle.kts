plugins {
    java
    id("org.axl.lang")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// The tests read their files from target/test-classes, relative to the working directory (Maven's layout).
val mavenLayout = layout.buildDirectory.dir("maven-layout")
val testClassesForMaven = tasks.register<Sync>("testClassesForMaven") {
    from(tasks.processTestResources)
    into(mavenLayout.map { it.dir("target/test-classes") })
}

tasks.test {
    useJUnitPlatform()
    dependsOn(testClassesForMaven)
    workingDir(mavenLayout)
    systemProperty("java.util.logging.config.file", "target/test-classes/logging.properties")
    filter {
        // Its 2 MB input is not kept in the corpus.
        excludeTestsMatching("com.github.difflib.unifieddiff.UnifiedDiffReaderTest.testParseIssue107BazelDiff")
    }
}
